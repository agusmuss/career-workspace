package com.example.jobtracker;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Public mixed-workplace feed. Its remote flag does not distinguish hybrid from on-site. */
@Component
public class ArbeitnowClient {
    private final RestClient restClient;
    private final Clock clock;
    private final Map<Integer, CachedPage> cache = new HashMap<>();
    private record CachedPage(Page page, Instant expiresAt) {}

    public ArbeitnowClient(@Qualifier("arbeitnowRestClient") RestClient restClient, Clock clock) {
        this.restClient = restClient;
        this.clock = clock;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Job(String slug, @JsonProperty("company_name") String companyName,
            String title, String description, Boolean remote, String url, List<String> tags,
            @JsonProperty("job_types") List<String> jobTypes, String location,
            @JsonProperty("created_at") Long createdAt) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Links(String next) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Page(List<Job> data, Links links) {}

    // This feed has no keyword search. Share raw pages across filter queries to avoid re-fetching them.
    public synchronized Page search(int pageNumber) {
        Instant now = clock.instant();
        cache.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
        CachedPage existing = cache.get(pageNumber);
        if (existing != null) return existing.page();
        try {
            Page page = restClient.get().uri(builder -> builder.path("/api/job-board-api")
                    .queryParam("page", pageNumber).build()).retrieve().body(Page.class);
            if (page == null || page.data() == null || page.links() == null) {
                throw new JobSourceException(HttpStatus.BAD_GATEWAY,
                        "Arbeitnow returned an unexpected response. Please try again.");
            }
            if (cache.size() >= 8) cache.entrySet().stream()
                    .min(Comparator.comparing(entry -> entry.getValue().expiresAt()))
                    .ifPresent(entry -> cache.remove(entry.getKey()));
            cache.put(pageNumber, new CachedPage(page, now.plus(Duration.ofMinutes(15))));
            return page;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 429) {
                throw new JobSourceException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Arbeitnow is receiving too many requests. Please try again later.", 60);
            }
            throw new JobSourceException(HttpStatus.BAD_GATEWAY,
                    "Arbeitnow could not complete this search. Please try again later.");
        } catch (ResourceAccessException exception) {
            throw new JobSourceException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Arbeitnow could not be reached. Please try again.");
        } catch (RestClientException exception) {
            throw new JobSourceException(HttpStatus.BAD_GATEWAY,
                    "Arbeitnow returned an unreadable response. Please try again.");
        }
    }
}
