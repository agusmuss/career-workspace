package com.example.jobtracker;

import java.time.Clock;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.*;

/** Opt-in smoke test: contacts the real public API, without requiring PostgreSQL. */
@EnabledIfEnvironmentVariable(named = "HIMALAYAS_LIVE_TEST", matches = "true")
class HimalayasLiveTest {
    @Test
    void paginatesRealMatchingJobsIntoTenItemPagesWithoutDuplicates() {
        HimalayasConfiguration configuration = new HimalayasConfiguration();
        JobSearchService service = service(new HimalayasClient(
                configuration.himalayasRestClient("https://himalayas.app", "")));
        JobSearchCriteria criteria = new JobSearchCriteria("TypeScript", "EUROPE", "", "Entry-level", 1, 0, false, true);
        Set<String> ids = new HashSet<>();
        String searchId = null;
        JobSearchResult first = null;
        for (int page = 1; page <= 3; page++) {
            JobSearchResult result = completedPage(service, criteria.withPage(page), searchId);
            searchId = result.searchId();
            assertTrue(result.jobs().size() <= 10);
            if (result.hasNextPage()) assertEquals(10, result.jobs().size());
            for (JobPosting job : result.jobs()) assertTrue(ids.add(job.id()), "Repeated job: " + job.id());
            System.out.println("LIVE results page " + page + ": jobs=" + result.jobs().size()
                    + ", checked=" + result.scannedCount() + ", source-page=" + result.lastPage()
                    + ", next=" + result.nextPage());
            if (first == null) first = result;
            if (!result.hasNextPage()) break;
        }
        assertNotNull(first);
        assertEquals(first.jobs().stream().map(JobPosting::id).toList(),
                completedPage(service, criteria, searchId).jobs().stream().map(JobPosting::id).toList());
        System.out.println("LIVE pagination unique jobs across checked pages=" + ids.size());
    }

    @Test
    void appliesLocalChecksToTheReportedTypescriptSearch() {
        HimalayasConfiguration configuration = new HimalayasConfiguration();
        HimalayasClient client = new HimalayasClient(configuration.himalayasRestClient("https://himalayas.app", ""));
        JobSearchService service = service(client);
        JobSearchResult result = completedPage(service,
                new JobSearchCriteria("TypeScript", "EUROPE", "", "Entry-level", 1, 0, false, true), null);
        assertFalse(result.jobs().stream().anyMatch(job -> job.title().equalsIgnoreCase("Coding Expert, AI Trainer")));
        assertFalse(result.jobs().stream().anyMatch(job -> job.title().equalsIgnoreCase("Chief Technology Officer (CTO)")));
        System.out.println("Filtered live TypeScript search: scanned=" + result.scannedCount() + ", kept=" + result.jobs().size());
        result.jobs().forEach(job -> System.out.println("Kept listing: " + job.title()));
        JobSearchResult titles = completedPage(service,
                new JobSearchCriteria("TypeScript", "EUROPE", "", "Entry-level", 1, 0, true, true), null);
        if (titles.hasNextPage()) assertEquals(titles.page() + 1, titles.nextPage());
        else assertNull(titles.nextPage());
        System.out.println("Strict title scan: pages=" + titles.page() + "-" + titles.lastPage()
                + ", checked=" + titles.scannedCount() + ", matches=" + titles.jobs().size()
                + ", next=" + titles.nextPage());
    }

    @Test
    void retrievesRealJobsWithTheProductionAdapter() {
        HimalayasConfiguration configuration = new HimalayasConfiguration();
        HimalayasClient client = new HimalayasClient(configuration.himalayasRestClient("https://himalayas.app", ""));
        JobSearchService service = service(client);
        JobSearchResult result = completedPage(service, new JobSearchCriteria("Java", "EUROPE", "HU", "Entry-level", 1, 0), null);
        assertNotNull(result.fetchedAt());
        assertTrue(result.scannedCount() >= result.jobs().size());
        result.jobs().forEach(job -> {
            assertTrue(job.expiresAt().isAfter(result.fetchedAt()));
            assertTrue(job.url().startsWith("https://himalayas.app/"));
            assertTrue(JobLocations.matches(job.countries(), "EUROPE", "HU"));
        });
        System.out.println("Himalayas live search: scanned=" + result.scannedCount() + ", matched=" + result.jobs().size());
        result.jobs().stream().limit(3).forEach(job -> System.out.println("Real listing: " + job.title() + " | " + job.url()));
        JobSearchResult europe = completedPage(service, new JobSearchCriteria("Java", "EUROPE", "", "Entry-level", 1, 0), null);
        System.out.println("Himalayas Europe search: scanned=" + europe.scannedCount() + ", matched=" + europe.jobs().size());
        assertTrue(europe.jobs().stream().allMatch(job -> JobLocations.matches(job.countries(), "EUROPE", "")));
    }

    private JobSearchService service(HimalayasClient client) {
        Clock clock = Clock.systemUTC();
        ArbeitnowClient arbeitnow = new ArbeitnowClient(
                new ArbeitnowConfiguration().arbeitnowRestClient("https://www.arbeitnow.com"), clock);
        return new JobSearchService(client, arbeitnow, clock);
    }

    private JobSearchResult completedPage(JobSearchService service, JobSearchCriteria criteria, String searchId) {
        JobSearchResult result = service.search(criteria, searchId);
        for (int i = 0; !result.pageReady() && i < 110; i++) result = service.search(criteria, result.searchId());
        assertTrue(result.pageReady());
        return result;
    }
}
