package com.example.jobtracker;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class JobResultPaginationTest {
    private final Instant now = Instant.parse("2026-12-30T12:00:00Z");
    private final JobSearchCriteria criteria = new JobSearchCriteria("Java", "EUROPE", "", "Entry-level", 1, 0);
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
    void combinesTwoSixAndThreeMatchesIntoTenAndOneWithoutLosingTheExtraJob() {
        when(client.search(criteria)).thenReturn(batch(1, 2, 3));
        when(client.search(criteria.withPage(2))).thenReturn(batch(2, 6, 3));
        when(client.search(criteria.withPage(3))).thenReturn(batch(3, 3, 3));
        JobSearchResult first = service.search(criteria);
        assertTrue(first.pageReady());
        assertEquals(10, first.jobs().size());
        assertEquals(3, first.lastPage());
        assertEquals(2, first.nextPage());
        assertEquals(60, first.scannedCount());
        JobSearchResult second = service.search(criteria.withPage(2), first.searchId());
        assertEquals(List.of("job-42"), ids(second));
        assertFalse(second.hasNextPage());
        assertNull(second.nextPage());
        assertEquals(ids(first), ids(service.search(criteria, first.searchId())));
        assertEquals(11, new HashSet<>(joinIds(first, second)).size());
        verify(client, times(3)).search(any());
    }

    @Test
    void aDenseSourcePageBecomesTwoResultPagesAndBackNavigationUsesTheSameSnapshot() {
        when(client.search(criteria)).thenReturn(batch(1, 20, 1));
        JobSearchResult first = service.search(criteria);
        JobSearchResult second = service.search(criteria.withPage(2), first.searchId());
        assertEquals(10, first.jobs().size());
        assertEquals(10, second.jobs().size());
        assertEquals("job-10", ids(second).getFirst());
        assertEquals(20, new HashSet<>(joinIds(first, second)).size());
        assertFalse(second.hasNextPage());
        assertEquals(ids(first), ids(service.search(criteria, first.searchId())));
        verify(client, times(1)).search(any());
    }

    @Test
    void deduplicatesJobsAcrossSourcePagesWithoutSkippingNewMatches() {
        when(client.search(criteria)).thenReturn(batch(1, 20, 2));
        List<HimalayasClient.Job> overlap = IntStream.range(10, 30).mapToObj(i -> job(i, true)).toList();
        when(client.search(criteria.withPage(2))).thenReturn(new HimalayasClient.Page(0L, 20, 40L, overlap));
        JobSearchResult first = service.search(criteria);
        JobSearchResult second = service.search(criteria.withPage(2), first.searchId());
        JobSearchResult third = service.search(criteria.withPage(3), first.searchId());
        List<String> all = new ArrayList<>(joinIds(first, second));
        all.addAll(ids(third));
        assertEquals(30, all.size());
        assertEquals(30, new HashSet<>(all).size());
        assertEquals(IntStream.range(0, 30).mapToObj(i -> "job-" + i).toList(), all);
        assertFalse(third.hasNextPage());
    }

    @Test
    void looksAheadSoExactlyTenMatchesDoNotCreateAnEmptyNextPage() {
        when(client.search(criteria)).thenReturn(batch(1, 10, 2));
        when(client.search(criteria.withPage(2))).thenReturn(batch(2, 0, 2));
        JobSearchResult first = service.search(criteria);
        assertEquals(10, first.jobs().size());
        assertTrue(first.pageReady());
        assertFalse(first.hasNextPage());
        assertNull(first.nextPage());
    }

    @Test
    void sparseSearchProgressContinuesAutomaticallyOnTheSameLogicalPage() {
        when(client.search(any())).thenAnswer(invocation -> {
            JobSearchCriteria requested = invocation.getArgument(0);
            return batch(requested.page(), 1, 11);
        });
        JobSearchResult firstScan = service.search(criteria);
        assertFalse(firstScan.pageReady());
        assertTrue(firstScan.jobs().isEmpty());
        assertEquals(100, firstScan.scannedCount());
        assertEquals(5, firstScan.lastPage());
        JobSearchResult secondScan = service.search(criteria, firstScan.searchId());
        assertFalse(secondScan.pageReady());
        assertEquals(200, secondScan.scannedCount());
        JobSearchResult completed = service.search(criteria, firstScan.searchId());
        assertTrue(completed.pageReady());
        assertEquals(10, completed.jobs().size());
        assertEquals(1, completed.page());
        assertEquals(2, completed.nextPage());
        JobSearchResult last = service.search(criteria.withPage(2), firstScan.searchId());
        assertEquals(1, last.jobs().size());
        assertFalse(last.hasNextPage());
        verify(client, times(11)).search(any());
    }

    @Test
    void laterSourceFailureRetainsAlreadyCollectedMatchesForRetry() {
        when(client.search(criteria)).thenReturn(batch(1, 2, 2));
        when(client.search(criteria.withPage(2)))
                .thenThrow(new JobSourceException(HttpStatus.SERVICE_UNAVAILABLE, "Try later"))
                .thenReturn(batch(2, 8, 2));
        assertThrows(JobSourceException.class, () -> service.search(criteria));
        JobSearchResult retry = service.search(criteria);
        assertEquals(10, retry.jobs().size());
        assertEquals("job-0", ids(retry).getFirst());
        verify(client, times(1)).search(criteria);
        verify(client, times(2)).search(criteria.withPage(2));
    }

    @Test
    void changingFiltersCannotConsumeAnotherSearchesBuffer() {
        when(client.search(criteria)).thenReturn(batch(1, 20, 1));
        JobSearchResult first = service.search(criteria);
        JobSearchCriteria other = new JobSearchCriteria("TypeScript", "EUROPE", "", "Entry-level", 2, 0);
        assertThrows(JobSearchExpiredException.class, () -> service.search(other, first.searchId()));
    }

    @Test
    void anExpiredCursorRequiresANewSearchRatherThanSilentlyMixingResults() {
        when(client.search(criteria)).thenReturn(batch(1, 20, 1));
        JobSearchResult first = service.search(criteria);
        when(clock.instant()).thenReturn(now.plusSeconds(3601));
        assertThrows(JobSearchExpiredException.class,
                () -> service.search(criteria.withPage(2), first.searchId()));
        assertNotEquals(first.searchId(), service.search(criteria).searchId());
    }

    @Test
    void malformedSearchIdIsRejected() {
        assertThrows(InvalidJobSearchException.class, () -> service.search(criteria, "not-a-search-id"));
        verifyNoInteractions(client);
    }

    @Test
    void expiredBufferedJobsAreRemovedWithoutReusingEarlierPageJobs() {
        List<HimalayasClient.Job> jobs = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            HimalayasClient.Job job = job(i, true);
            jobs.add(i == 10 ? new HimalayasClient.Job(job.title(), job.excerpt(), job.companyName(), job.companySlug(),
                    job.employmentType(), job.seniority(), job.locationRestrictions(), job.timezoneRestrictions(),
                    job.categories(), job.description(), job.pubDate(), now.plusSeconds(1).getEpochSecond(),
                    job.applicationLink(), job.guid()) : job);
        }
        when(client.search(criteria)).thenReturn(new HimalayasClient.Page(0L, 20, 20L, jobs));
        JobSearchResult first = service.search(criteria);
        when(clock.instant()).thenReturn(now.plusSeconds(2));
        JobSearchResult second = service.search(criteria.withPage(2), first.searchId());
        assertEquals(9, second.jobs().size());
        assertFalse(ids(second).contains("job-10"));
        assertEquals(19, new HashSet<>(joinIds(first, second)).size());
    }

    @Test
    void duplicateConcurrentInitialRequestsShareOneSearchAndOneSourceFetch() throws Exception {
        when(client.search(criteria)).thenReturn(batch(1, 20, 1));
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> service.search(criteria));
            var second = executor.submit(() -> service.search(criteria));
            JobSearchResult a = first.get(5, TimeUnit.SECONDS);
            JobSearchResult b = second.get(5, TimeUnit.SECONDS);
            assertEquals(a.searchId(), b.searchId());
            assertEquals(ids(a), ids(b));
            verify(client, times(1)).search(criteria);
        }
    }

    @Test
    void emptySearchEndsAndNeverRequestsSourcePage501() {
        when(client.search(any())).thenReturn(new HimalayasClient.Page(0L, 1, 1000L, List.of(job(0, false))));
        JobSearchResult result = service.search(criteria);
        for (int i = 0; !result.pageReady() && i < 110; i++) result = service.search(criteria, result.searchId());
        assertTrue(result.pageReady());
        assertTrue(result.jobs().isEmpty());
        assertEquals(500, result.lastPage());
        assertFalse(result.hasNextPage());
        verify(client, times(500)).search(any());
    }

    private HimalayasClient.Page batch(int sourcePage, int matches, int totalPages) {
        List<HimalayasClient.Job> jobs = IntStream.range(0, 20)
                .mapToObj(i -> job((sourcePage - 1) * 20 + i, i < matches)).toList();
        return new HimalayasClient.Page(0L, 20, totalPages * 20L, jobs);
    }

    private HimalayasClient.Job job(int id, boolean match) {
        String url = "https://himalayas.app/companies/example/jobs/job-" + id;
        return new HimalayasClient.Job("Junior Java Developer " + id, "", "Example", "example", "Full Time",
                List.of("Entry-level"), List.of(match ? "Hungary" : "United States"), List.of(), List.of(),
                "", now.getEpochSecond(), now.plusSeconds(10000).getEpochSecond(), url + "?utm_source=api", url);
    }

    private List<String> ids(JobSearchResult result) {
        return result.jobs().stream().map(job -> job.id().substring(job.id().lastIndexOf('/') + 1)).toList();
    }

    private List<String> joinIds(JobSearchResult a, JobSearchResult b) {
        List<String> result = new ArrayList<>(ids(a));
        result.addAll(ids(b));
        return result;
    }
}
