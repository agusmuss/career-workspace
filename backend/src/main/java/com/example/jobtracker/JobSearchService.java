package com.example.jobtracker;

import java.net.URI;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
public class JobSearchService {
    private static final Duration CACHE_TTL = Duration.ofHours(1);
    private static final int MAX_CACHE_ENTRIES = 16;
    private static final int RESULT_PAGE_SIZE = 10;
    private static final int MAX_PAGES_PER_SEARCH = 5;
    private static final long SEARCH_BUDGET_NANOS = Duration.ofSeconds(10).toNanos();
    private final HimalayasClient client;
    private final ArbeitnowClient arbeitnow;
    private final Clock clock;
    private final Map<JobSearchCriteria, SearchSession> cache = new ConcurrentHashMap<>();

    private static final class SearchSession {
        final JobSearchCriteria criteria;
        final String id = UUID.randomUUID().toString();
        final Instant createdAt;
        final Instant expiresAt;
        final ArrayDeque<JobPosting> pending = new ArrayDeque<>();
        final Set<String> seen = new HashSet<>();
        final Map<Integer, List<JobPosting>> pages = new LinkedHashMap<>();
        int nextSourcePage = 1;
        int nextHimalayasPage = 1;
        int nextArbeitnowPage = 1;
        boolean himalayasEnded;
        boolean arbeitnowEnded;
        boolean chooseArbeitnow;
        int lastSourcePage;
        int scannedCount;
        boolean sourceEnded;
        boolean finished;
        Instant fetchedAt;

        SearchSession(JobSearchCriteria criteria, Instant now) {
            this.criteria = criteria;
            this.createdAt = now;
            this.expiresAt = now.plus(CACHE_TTL);
            this.himalayasEnded = criteria.workArrangement().equals("NON_REMOTE");
            this.arbeitnowEnded = criteria.workArrangement().equals("REMOTE");
        }
    }

    public JobSearchService(HimalayasClient client, ArbeitnowClient arbeitnow, Clock clock) {
        this.client = client;
        this.arbeitnow = arbeitnow;
        this.clock = clock;
    }

    public JobSearchResult search(JobSearchCriteria criteria) {
        return search(criteria, null);
    }

    public JobSearchResult search(JobSearchCriteria criteria, String searchId) {
        SearchSession session = session(criteria.withPage(1), searchId);
        synchronized (session) {
            long started = System.nanoTime();
            int calls = 0;
            while (!session.pages.containsKey(criteria.page()) && !session.finished) {
                session.pending.removeIf(job -> !eligible(job, criteria));
                // One extra match establishes that a next results page really exists.
                if (session.pending.size() > RESULT_PAGE_SIZE || session.sourceEnded) {
                    if (session.pending.isEmpty() && !session.pages.isEmpty()) {
                        session.finished = true;
                        break;
                    }
                    List<JobPosting> page = new ArrayList<>();
                    while (page.size() < RESULT_PAGE_SIZE && !session.pending.isEmpty()) {
                        page.add(session.pending.removeFirst());
                    }
                    session.pages.put(session.pages.size() + 1, List.copyOf(page));
                    session.finished = session.sourceEnded && session.pending.isEmpty();
                    continue;
                }
                if (calls >= MAX_PAGES_PER_SEARCH
                        || (calls > 0 && System.nanoTime() - started >= SEARCH_BUDGET_NANOS)) break;
                fetchNextPage(session);
                calls++;
            }

            boolean ready = session.pages.containsKey(criteria.page()) || session.finished;
            List<JobPosting> jobs = ready
                    ? session.pages.getOrDefault(criteria.page(), List.of()).stream()
                            .filter(job -> eligible(job, criteria)).toList()
                    : List.of();
            boolean hasNext = ready && criteria.page() < 500
                    && (session.pages.containsKey(criteria.page() + 1) || !session.finished);
            return new JobSearchResult(jobs, criteria.page(), session.scannedCount, hasNext,
                    session.fetchedAt != null ? session.fetchedAt : session.createdAt,
                    session.lastSourcePage, hasNext ? criteria.page() + 1 : null, session.id, ready);
        }
    }

    private synchronized SearchSession session(JobSearchCriteria criteria, String searchId) {
        Instant now = clock.instant();
        cache.entrySet().removeIf(entry -> !entry.getValue().expiresAt.isAfter(now));
        SearchSession existing = cache.get(criteria);
        if (searchId != null && !searchId.isBlank()) {
            if (!searchId.matches("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
                throw new InvalidJobSearchException(Map.of("searchId", "Start a new search with valid filters."));
            }
            if (existing == null || !existing.id.equals(searchId)) throw new JobSearchExpiredException();
        }
        if (existing != null) return existing;
        if (cache.size() >= MAX_CACHE_ENTRIES && !cache.containsKey(criteria)) {
            cache.entrySet().stream()
                    .min(Comparator.comparing(entry -> entry.getValue().createdAt))
                    .ifPresent(entry -> cache.remove(entry.getKey(), entry.getValue()));
        }
        SearchSession created = new SearchSession(criteria, now);
        cache.put(criteria, created);
        return created;
    }

    private void fetchNextPage(SearchSession session) {
        if (!session.arbeitnowEnded && (session.himalayasEnded || session.chooseArbeitnow)) {
            fetchArbeitnowPage(session);
        } else {
            fetchHimalayasPage(session);
        }
        session.lastSourcePage = session.nextSourcePage++;
        session.sourceEnded = (session.himalayasEnded && session.arbeitnowEnded) || session.lastSourcePage >= 500;
    }

    private void fetchHimalayasPage(SearchSession session) {
        JobSearchCriteria criteria = session.criteria.withPage(session.nextHimalayasPage);
        HimalayasClient.Page source = client.search(criteria);
        if (session.fetchedAt == null) session.fetchedAt = clock.instant();
        for (HimalayasClient.Job job : source.jobs()) {
            if (job == null || !matchesKeywords(job, criteria)
                    || !JobRelevanceFilter.allows(job, criteria)) continue;
            JobPosting posting = posting(job);
            if (posting == null || !eligible(posting, criteria)) continue;
            if (!JobLocations.matches(posting.countries(), criteria.region(), criteria.country())) continue;
            if (session.seen.add(posting.id())) session.pending.addLast(posting);
        }

        int pageSize = source.limit() != null && source.limit() > 0 ? source.limit() : 20;
        boolean hasNext = criteria.page() < 500 && !source.jobs().isEmpty() && (source.totalCount() == null
                || (long) criteria.page() * pageSize < source.totalCount());
        session.scannedCount += source.jobs().size();
        session.nextHimalayasPage++;
        session.himalayasEnded = !hasNext;
        session.chooseArbeitnow = true;
    }

    private void fetchArbeitnowPage(SearchSession session) {
        JobSearchCriteria criteria = session.criteria;
        ArbeitnowClient.Page page = arbeitnow.search(session.nextArbeitnowPage);
        if (session.fetchedAt == null) session.fetchedAt = clock.instant();
        for (ArbeitnowClient.Job job : page.data()) {
            // Use this feed only for non-remote jobs: its city field is not a remote hiring-eligibility list.
            if (job == null || !Boolean.FALSE.equals(job.remote())) continue;
            List<String> levels = JobRelevanceFilter.arbeitnowSeniority(job.title(), job.jobTypes());
            if (!matchesKeywords(job.title(), "", job.description(), strings(job.tags()), criteria)
                    || !JobRelevanceFilter.allows(job.title(), job.tags(), levels, criteria)) continue;
            // An office with an unknown location is not a worldwide opening.
            if (!JobLocations.matchesOffice(job.location(), criteria.region(), criteria.country())) continue;
            if (job.title() == null || job.title().isBlank() || job.companyName() == null || job.companyName().isBlank()
                    || !safeUrl(job.url(), List.of("arbeitnow.com", "www.arbeitnow.com"))) continue;
            String excerpt = plainText(job.description());
            int end = excerpt.offsetByCodePoints(0, Math.min(500, excerpt.codePointCount(0, excerpt.length())));
            JobPosting posting = new JobPosting(job.url(), plainText(job.title()), plainText(job.companyName()),
                    excerpt.substring(0, end), String.join(" · ", strings(job.jobTypes())), levels,
                    JobLocations.countriesForOffice(job.location()), List.of(), instant(job.createdAt()), null, job.url(),
                    "Arbeitnow", "https://www.arbeitnow.com", "NON_REMOTE", plainText(job.location()));
            if (eligible(posting, criteria) && session.seen.add(posting.id())) session.pending.addLast(posting);
        }
        session.scannedCount += page.data().size();
        session.nextArbeitnowPage++;
        session.arbeitnowEnded = page.data().isEmpty() || page.links().next() == null || page.links().next().isBlank();
        session.chooseArbeitnow = false;
    }

    private boolean eligible(JobPosting job, JobSearchCriteria criteria) {
        Instant now = clock.instant();
        return (job.expiresAt() == null || job.expiresAt().isAfter(now)) && (criteria.updatedWithinDays() == 0
                || (job.sourceUpdatedAt() != null
                        && !job.sourceUpdatedAt().isBefore(now.minus(Duration.ofDays(criteria.updatedWithinDays())))));
    }

    private JobPosting posting(HimalayasClient.Job source) {
        Instant expiresAt = instant(source.expiryDate());
        if (expiresAt == null || !expiresAt.isAfter(clock.instant())
                || source.title() == null || source.title().isBlank()
                || source.companyName() == null || source.companyName().isBlank()
                || !safeUrl(source.guid()) || !safeUrl(source.applicationLink())) return null;

        String excerpt = plainText(source.excerpt());
        int end = excerpt.offsetByCodePoints(0, Math.min(500, excerpt.codePointCount(0, excerpt.length())));
        List<Double> timezones = source.timezoneRestrictions() == null ? List.of()
                : source.timezoneRestrictions().stream().filter(Objects::nonNull)
                        .filter(value -> Double.isFinite(value) && value >= -12 && value <= 14).toList();
        return new JobPosting(
                source.guid(), plainText(source.title()), plainText(source.companyName()),
                excerpt.substring(0, end),
                source.employmentType() == null ? "" : source.employmentType(),
                strings(source.seniority()), strings(source.locationRestrictions()), timezones,
                instant(source.pubDate()), expiresAt, source.applicationLink());
    }

    private boolean matchesKeywords(HimalayasClient.Job job, JobSearchCriteria criteria) {
        return matchesKeywords(job.title(), job.excerpt(), job.description(), strings(job.categories()), criteria);
    }

    private boolean matchesKeywords(String title, String excerpt, String description, List<String> categories, JobSearchCriteria criteria) {
        String keywords = criteria.keywords();
        if (keywords.isBlank()) return true;
        String text = criteria.titleOnly() ? plainText(title) : plainText(
                Objects.toString(title, "") + " " + Objects.toString(excerpt, "")
                        + " " + Objects.toString(description, "") + " " + String.join(" ", categories));
        for (String word : keywords.split("\\s+")) {
            Pattern pattern = Pattern.compile(
                    "(?<![\\p{L}\\p{N}])" + Pattern.quote(word) + "(?![\\p{L}\\p{N}])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            if (!pattern.matcher(text).find()) return false;
        }
        return true;
    }

    private String plainText(String value) {
        if (value == null) return "";
        return HtmlUtils.htmlUnescape(value
                .replaceAll("(?is)<(script|style)\\b[^>]*>.*?</\\1>", " ")
                .replaceAll("<[^>]*>", " "))
                .replaceAll("\\s+", " ").trim();
    }

    private List<String> strings(List<String> values) {
        if (values == null) return List.of();
        return values.stream().filter(Objects::nonNull).map(String::trim)
                .filter(value -> !value.isEmpty()).toList();
    }

    private Instant instant(Long seconds) {
        if (seconds == null || seconds <= 0) return null;
        try {
            return Instant.ofEpochSecond(seconds);
        } catch (DateTimeException exception) {
            return null;
        }
    }

    private boolean safeUrl(String value) {
        return safeUrl(value, List.of("himalayas.app", "www.himalayas.app"));
    }

    private boolean safeUrl(String value, List<String> allowedHosts) {
        if (value == null) return false;
        try {
            URI uri = URI.create(value);
            return uri.getScheme() != null && uri.getScheme().equalsIgnoreCase("https")
                    && uri.getHost() != null
                    && allowedHosts.contains(uri.getHost().toLowerCase(Locale.ROOT))
                    && uri.getUserInfo() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
