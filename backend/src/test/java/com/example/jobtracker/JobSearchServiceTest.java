package com.example.jobtracker;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class JobSearchServiceTest {
    private final Instant now = Instant.parse("2026-12-28T12:00:00Z");
    private HimalayasClient client;
    private Clock clock;
    private JobSearchService service;

    @BeforeEach
    void setup() {
        client = mock(HimalayasClient.class);
        clock = mock(Clock.class);
        when(clock.instant()).thenReturn(now);
        service = new JobSearchService(client, mock(ArbeitnowClient.class), clock);
    }

    @Test
    void europeKeepsWorldwideAndEuropeanRolesButExcludesUsOnlyRoles() {
        givenJobs(
                job("global", "Java Developer", List.of(), now.plusSeconds(3600)),
                job("hungary", "Java Developer", List.of("Hungary"), now.plusSeconds(3600)),
                job("us", "Java Developer", List.of("United States"), now.plusSeconds(3600)));
        JobSearchResult result = service.search(criteria("Java", "", 0));
        assertEquals(List.of("global", "hungary"), slugs(result));
        assertEquals(3, result.scannedCount());
    }

    @Test
    void countryAndExperienceAreEnforcedLocallyToo() {
        givenJobs(
                job("hungary", "Java Developer", List.of("Hungary"), now.plusSeconds(3600)),
                job("germany", "Java Developer", List.of("Germany"), now.plusSeconds(3600)),
                job("global", "Java Developer", List.of(), now.plusSeconds(3600)));
        assertEquals(List.of("hungary", "global"), slugs(service.search(criteria("Java", "HU", 0))));
        assertTrue(service.search(new JobSearchCriteria("Java", "EUROPE", "", "Senior", 1, 0)).jobs().isEmpty());
    }

    @Test
    void javaDoesNotMatchJavascriptAndAllWordsMustMatch() {
        givenJobs(
                job("javascript", "JavaScript Backend Developer", List.of(), now.plusSeconds(3600)),
                job("frontend", "Java Frontend Developer", List.of(), now.plusSeconds(3600)),
                job("backend", "Java Backend Developer", List.of(), now.plusSeconds(3600)));
        assertEquals(List.of("backend"), slugs(service.search(criteria("Java Backend", "", 0))));
    }

    @Test
    void titleOnlyExcludesDescriptionAndCategoryMatchesAndUsesADifferentCacheEntry() {
        Instant expiry = now.plusSeconds(3600);
        givenJobs(
                job("title", "Junior <b>jAvA</b> Developer", List.of(), expiry),
                job("description", "Software Developer", List.of(), expiry, "Build Java services", List.of()),
                job("category", "Backend Developer", List.of(), expiry, "", List.of("Java")),
                job("javascript", "JavaScript Developer", List.of(), expiry, "We also use Java", List.of()));
        JobSearchCriteria broad = criteria("Java", "", 0);
        JobSearchCriteria titleOnly = new JobSearchCriteria("Java", "EUROPE", "", "Entry-level", 1, 0, true, false);

        assertEquals(4, service.search(broad).jobs().size());
        assertEquals(List.of("title"), slugs(service.search(titleOnly)));
        assertEquals(4, service.search(titleOnly).scannedCount());
        assertEquals(4, service.search(broad).jobs().size());
        verify(client, times(1)).search(broad);
        verify(client, times(1)).search(titleOnly);
    }

    @Test
    void titleOnlyRequiresEveryKeywordInTheTitle() {
        Instant expiry = now.plusSeconds(3600);
        givenJobs(
                job("split", "Java Developer", List.of(), expiry, "Backend services", List.of()),
                job("both", "Junior Java Backend Developer", List.of(), expiry));
        assertEquals(2, service.search(criteria("Java Backend", "", 0)).jobs().size());
        assertEquals(List.of("both"), slugs(service.search(
                new JobSearchCriteria("Java Backend", "EUROPE", "", "Entry-level", 1, 0, true, false))));
    }

    @Test
    void titleOnlyWithNoKeywordsStillAllowsBrowsing() {
        givenJobs(job("browse", "Software Developer", List.of(), now.plusSeconds(3600)));
        assertEquals(1, service.search(
                new JobSearchCriteria("", "EUROPE", "", "", 1, 0, true, false)).jobs().size());
    }

    @Test
    void changingAiTrainingOptionFetchesSeparateProviderResults() {
        JobSearchCriteria allJobs = new JobSearchCriteria("Java", "EUROPE", "", "Entry-level", 1, 0, false, false);
        JobSearchCriteria hideTraining = new JobSearchCriteria("Java", "EUROPE", "", "Entry-level", 1, 0, false, true);
        HimalayasClient.Job developer = job("developer", "Java Developer", List.of(), now.plusSeconds(3600));
        HimalayasClient.Job trainer = job("trainer", "Java AI Trainer", List.of(), now.plusSeconds(3600));
        when(client.search(allJobs)).thenReturn(new HimalayasClient.Page(0L, 20, 2L, List.of(developer, trainer)));
        when(client.search(hideTraining)).thenReturn(new HimalayasClient.Page(0L, 20, 1L, List.of(developer)));

        assertEquals(List.of("developer", "trainer"), slugs(service.search(allJobs)));
        assertEquals(List.of("developer"), slugs(service.search(hideTraining)));
        assertEquals(2, service.search(allJobs).jobs().size());
        verify(client, times(1)).search(allJobs);
        verify(client, times(1)).search(hideTraining);
    }

    @Test
    void stripsMarkupAndPreservesApplyLinkWithoutRedirectingIt() {
        givenJobs(job("markup", "Java <b>Developer</b>", List.of(), now.plusSeconds(3600)));
        JobPosting job = service.search(criteria("Java", "", 0)).jobs().getFirst();
        assertEquals("Java Developer", job.title());
        assertEquals("Work & learn", job.excerpt());
        assertEquals(job.id() + "?utm_source=api", job.url());
    }

    @Test
    void expiredJobsAreExcludedAndDuplicatesAreCollapsed() {
        HimalayasClient.Job duplicate = job("same", "Java Developer", List.of(), now.plusSeconds(3600));
        givenJobs(duplicate, duplicate, job("expired", "Java Developer", List.of(), now.minusSeconds(1)));
        assertEquals(List.of("same"), slugs(service.search(criteria("Java", "", 0))));
    }

    @Test
    void cachedResultsStillRemoveJobsThatHaveExpiredSinceTheFetch() {
        givenJobs(job("expires", "Java Developer", List.of(), now.plusSeconds(5)));
        JobSearchCriteria criteria = criteria("Java", "", 0);
        assertEquals(1, service.search(criteria).jobs().size());
        when(clock.instant()).thenReturn(now.plusSeconds(6));
        assertTrue(service.search(criteria).jobs().isEmpty());
        verify(client, times(1)).search(criteria);
    }

    @Test
    void successfulResultsAreCachedForOneHourThenRefetched() {
        givenJobs(job("cached", "Java Developer", List.of(), now.plusSeconds(10000)));
        JobSearchCriteria criteria = criteria("Java", "", 0);
        service.search(criteria);
        service.search(criteria);
        verify(client, times(1)).search(criteria);
        when(clock.instant()).thenReturn(now.plusSeconds(3601));
        service.search(criteria);
        verify(client, times(2)).search(criteria);
    }

    @Test
    void failedSearchIsNotCachedAsAnEmptyResult() {
        JobSearchCriteria criteria = criteria("Java", "", 0);
        when(client.search(criteria)).thenThrow(new JobSourceException(HttpStatus.SERVICE_UNAVAILABLE, "Try later"))
                .thenReturn(new HimalayasClient.Page(0L, 20, 0L, List.of()));
        assertThrows(JobSourceException.class, () -> service.search(criteria));
        assertTrue(service.search(criteria).jobs().isEmpty());
        verify(client, times(2)).search(criteria);
    }

    @Test
    void updateWindowUsesSourceTimestampAndDoesNotTreatItAsPublicationDate() {
        givenJobs(job("older", "Java Developer", List.of(), now.plusSeconds(3600)));
        assertEquals(1, service.search(criteria("Java", "", 0)).jobs().size());
        assertTrue(service.search(criteria("Java", "", 7)).jobs().isEmpty());
    }

    @Test
    void emptyPagesAreScannedUntilTheSourceEnds() {
        when(client.search(any())).thenReturn(new HimalayasClient.Page(
                0L, 20, 40L, List.of(job("us", "Java Developer", List.of("United States"), now.plusSeconds(3600)))));
        JobSearchResult first = service.search(criteria("Java", "", 0));
        assertTrue(first.jobs().isEmpty());
        assertEquals(2, first.lastPage());
        assertEquals(2, first.scannedCount());
        assertFalse(first.hasNextPage());
        assertNull(first.nextPage());
        assertFalse(service.search(new JobSearchCriteria("Java", "EUROPE", "", "", 2, 0)).hasNextPage());
    }

    @Test
    void countryGroupsAndWorldwideAreRecognized() {
        assertTrue(JobLocations.matches(List.of("Worldwide"), "EUROPE", "HU"));
        assertTrue(JobLocations.matches(List.of("Europe"), "EUROPE", "HU"));
        assertTrue(JobLocations.matches(List.of("United Kingdom"), "EUROPE", "GB"));
        assertFalse(JobLocations.matches(List.of("United States"), "EUROPE", "HU"));
        assertTrue(JobLocations.matches(List.of("United States"), "ANYWHERE", ""));
    }

    private JobSearchCriteria criteria(String keywords, String country, int days) {
        return new JobSearchCriteria(keywords, "EUROPE", country, "Entry-level", 1, days);
    }

    private void givenJobs(HimalayasClient.Job... jobs) {
        when(client.search(any())).thenReturn(new HimalayasClient.Page(0L, 20, (long) jobs.length, List.of(jobs)));
    }

    private HimalayasClient.Job job(String slug, String title, List<String> countries, Instant expiry) {
        return job(slug, title, countries, expiry, "", List.of());
    }

    private HimalayasClient.Job job(String slug, String title, List<String> countries, Instant expiry,
            String description, List<String> categories) {
        String guid = "https://himalayas.app/companies/example/jobs/" + slug;
        return new HimalayasClient.Job(title, "<p>Work &amp; learn</p><script>ignore()</script>",
                "Example", "example", "Full Time", List.of("Entry-level"), countries,
                List.of(1.0), categories, description, now.minus(10, ChronoUnit.DAYS).getEpochSecond(),
                expiry.getEpochSecond(), guid + "?utm_source=api", guid);
    }

    private List<String> slugs(JobSearchResult result) {
        return result.jobs().stream().map(job -> job.id().substring(job.id().lastIndexOf('/') + 1)).toList();
    }
}
