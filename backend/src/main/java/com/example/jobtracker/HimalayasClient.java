package com.example.jobtracker;

import java.util.List;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class HimalayasClient {
    private final RestClient restClient;

    public HimalayasClient(@Qualifier("himalayasRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Page(Long updatedAt, Integer limit, Long totalCount, List<Job> jobs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Job(
            String title, String excerpt, String companyName, String companySlug,
            String employmentType, List<String> seniority, List<String> locationRestrictions,
            List<Double> timezoneRestrictions, List<String> categories, String description,
            Long pubDate, Long expiryDate, String applicationLink, String guid) {}

    public Page search(JobSearchCriteria criteria) {
        try {
            Page page = restClient.get().uri(builder -> {
                builder.path("/jobs/api/search")
                        .queryParam("sort", "recent")
                        .queryParam("page", criteria.page());
                Map<String, Object> values = new HashMap<>();
                if (!criteria.keywords().isBlank()) {
                    builder.queryParam("q", "{keywords}");
                    values.put("keywords", criteria.keywords());
                }
                if (!criteria.country().isBlank()) builder.queryParam("country", criteria.country());
                if (!criteria.seniority().isBlank()) builder.queryParam("seniority", criteria.seniority());
                if (criteria.excludeAiTraining()) builder.queryParam("ai_training", "hide");
                return builder.build(values);
            }).retrieve().body(Page.class);

            if (page == null || page.jobs() == null) {
                throw new JobSourceException(HttpStatus.BAD_GATEWAY,
                        "Himalayas returned an unexpected response. Please try again.");
            }
            return page;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 429) {
                int delay = 60;
                if (exception.getResponseHeaders() != null) {
                    try {
                        delay = Math.max(1, Math.min(3600, Integer.parseInt(
                                exception.getResponseHeaders().getFirst("Retry-After"))));
                    } catch (NumberFormatException ignored) {
                        // A safe default also covers an absent Retry-After header.
                    }
                }
                throw new JobSourceException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Himalayas is receiving too many requests. Please try again later.", delay);
            }
            throw new JobSourceException(HttpStatus.BAD_GATEWAY,
                    "Himalayas could not complete this search. Please try again later.");
        } catch (ResourceAccessException exception) {
            throw new JobSourceException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Himalayas could not be reached. Please try again.");
        } catch (RestClientException exception) {
            throw new JobSourceException(HttpStatus.BAD_GATEWAY,
                    "Himalayas returned an unreadable response. Please try again.");
        }
    }
}
