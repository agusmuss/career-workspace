package com.example.jobtracker;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GlobalJobSearchTest {
    private final Instant now = Instant.parse("2026-12-30T12:00:00Z");
    private final HimalayasClient himalayas = mock(HimalayasClient.class);
    private final ArbeitnowClient arbeitnow = mock(ArbeitnowClient.class);
    private final JobSearchService service = new JobSearchService(himalayas, arbeitnow, Clock.fixed(now, ZoneOffset.UTC));

    @Test
    void eachContinentHasCountryOptionsAndUsesItsOwnLocationRestrictions() {
        for (List<String> pair : List.of(List.of("ASIA", "JP"), List.of("AFRICA", "ZA"),
                List.of("NORTH_AMERICA", "US"), List.of("SOUTH_AMERICA", "BR"),
                List.of("OCEANIA", "AU"), List.of("ANTARCTICA", "AQ"), List.of("EUROPE", "HU"))) {
            String region = pair.get(0), country = pair.get(1);
            assertTrue(JobLocations.inRegion(country, region));
            assertTrue(JobLocations.countries().stream().anyMatch(option -> option.code().equals(country) && option.regions().contains(region)));
            assertTrue(JobLocations.matches(List.of(country), region, ""));
            assertTrue(JobLocations.matches(List.of(), region, ""));
        }
        assertFalse(JobLocations.matches(List.of("United States"), "AFRICA", ""));
        assertTrue(JobLocations.matches(List.of("APAC"), "OCEANIA", "AU"));
        assertFalse(JobLocations.matches(List.of("EMEA"), "ASIA", "JP"));
        assertFalse(JobLocations.matches(List.of("EU"), "EUROPE", "GB"));
    }

    @Test
    void everySupportedCountryIsAvailableInAtLeastOneRegion() {
        assertTrue(JobLocations.countries().stream().allMatch(option -> !option.regions().isEmpty()),
                () -> JobLocations.countries().stream().filter(option -> option.regions().isEmpty()).toList().toString());
    }

    @Test
    void rejectsContradictoryRegionCountryAndUnknownWorkplaceFilters() {
        assertThrows(InvalidJobSearchException.class, () -> criteria("ASIA", "US", "REMOTE"));
        assertThrows(InvalidJobSearchException.class, () -> criteria("EUROPE", "", "hybrid-only"));
        assertEquals("NON_REMOTE", criteria("ASIA", "JP", "non_remote").workArrangement());
    }

    @Test
    void officeLocationsNeverDefaultToWorldwideAndRecognizeExplicitCountries() {
        assertFalse(JobLocations.matchesOffice("Unspecified", "EUROPE", ""));
        assertFalse(JobLocations.matchesOffice("", "ANYWHERE", "US"));
        assertTrue(JobLocations.matchesOffice("", "ANYWHERE", ""));
        assertTrue(JobLocations.matchesOffice("Amsterdam, Noord-Holland, Nederland", "EUROPE", "NL"));
        assertFalse(JobLocations.matchesOffice("Berlin", "EUROPE", "HU"));
        assertTrue(JobLocations.matchesOffice("Berlin", "EUROPE", "DE"));
        assertTrue(JobLocations.matchesOffice("Tokyo, Japan", "ASIA", "JP"));
    }

    @Test
    void nonRemoteUsesRealFalseFlagsAndPreservesSourceLocationAndUnknownClosingDate() {
        when(arbeitnow.search(1)).thenReturn(page(List.of(
                job(1, false, "Junior Java Developer", "Berlin"),
                job(2, true, "Junior Java Developer", "Berlin"),
                job(3, null, "Junior Java Developer", "Berlin"))));
        JobSearchResult result = service.search(criteria("EUROPE", "DE", "NON_REMOTE"));
        assertEquals(1, result.jobs().size());
        JobPosting job = result.jobs().getFirst();
        assertEquals("NON_REMOTE", job.workArrangement());
        assertEquals("Arbeitnow", job.source());
        assertEquals("Berlin", job.location());
        assertNull(job.expiresAt());
        assertEquals("https://www.arbeitnow.com/jobs/example-1", job.url());
        verifyNoInteractions(himalayas);
    }

    @Test
    void globalOnsiteCountryFilterDoesNotLetOtherCountriesThrough() {
        when(arbeitnow.search(1)).thenReturn(page(List.of(job(1, false, "Junior Java Developer", "Tokyo, Japan"),
                job(2, false, "Junior Java Developer", "Berlin"), job(3, false, "Junior Java Developer", ""))));
        assertEquals(List.of("Tokyo, Japan"), service.search(criteria("ASIA", "JP", "NON_REMOTE"))
                .jobs().stream().map(JobPosting::location).toList());
    }

    @Test
    void mixedSearchCombinesProvidersAndKeepsTenItemPagesWithoutDuplicates() {
        when(himalayas.search(any())).thenReturn(new HimalayasClient.Page(0L, 20, 1L, List.of(
                new HimalayasClient.Job("Junior Java Developer", "", "Example", "example", "Full Time",
                        List.of("Entry-level"), List.of(), List.of(), List.of(), "Java", now.getEpochSecond(),
                        now.plusSeconds(3600).getEpochSecond(), "https://himalayas.app/jobs/example", "https://himalayas.app/jobs/example"))));
        List<ArbeitnowClient.Job> officeJobs = new ArrayList<>(IntStream.range(0, 14)
                .mapToObj(i -> job(i, false, "Junior Java Developer", "Berlin")).toList());
        officeJobs.add(job(999, true, "Junior Java Developer", "Berlin"));
        when(arbeitnow.search(1)).thenReturn(page(officeJobs));
        JobSearchCriteria criteria = criteria("EUROPE", "", "ANY");
        JobSearchResult first = service.search(criteria);
        JobSearchResult second = service.search(criteria.withPage(2), first.searchId());
        assertEquals(10, first.jobs().size());
        assertEquals(5, second.jobs().size());
        assertEquals(List.of("Himalayas", "Arbeitnow"), first.jobs().stream().map(JobPosting::source).distinct().toList());
        HashSet<String> ids = new HashSet<>();
        first.jobs().forEach(job -> assertTrue(ids.add(job.id())));
        second.jobs().forEach(job -> assertTrue(ids.add(job.id())));
        assertFalse(second.hasNextPage());
        assertEquals(first.jobs(), service.search(criteria, first.searchId()).jobs());
    }

    @Test
    void workplaceChangesCannotReuseAnotherSearchSession() {
        when(arbeitnow.search(1)).thenReturn(page(List.of()));
        JobSearchResult result = service.search(criteria("ANYWHERE", "", "NON_REMOTE"));
        assertThrows(JobSearchExpiredException.class,
                () -> service.search(criteria("ANYWHERE", "", "REMOTE"), result.searchId()));
    }

    @Test
    void localExperienceAndAiFiltersAlsoApplyToTheSecondProvider() {
        when(arbeitnow.search(1)).thenReturn(page(List.of(
                job(1, false, "Junior Java Developer", "Berlin"),
                job(2, false, "Senior Java Developer", "Berlin"),
                job(3, false, "Junior Java AI Trainer", "Berlin"))));
        assertEquals(List.of("Junior Java Developer"), service.search(criteria("EUROPE", "", "NON_REMOTE"))
                .jobs().stream().map(JobPosting::title).toList());
    }

    @Test
    void higherExperienceLabelsOverrideContradictoryJuniorTitles() {
        assertEquals(List.of("Senior"), JobRelevanceFilter.arbeitnowSeniority("Junior Java Developer", List.of("mid-senior")));
        assertEquals(List.of("Mid-level"), JobRelevanceFilter.arbeitnowSeniority("Junior Java Developer", List.of("berufserfahren")));
        assertEquals(List.of("Executive"), JobRelevanceFilter.arbeitnowSeniority("Java Engineer", List.of("Senior executive")));
        assertEquals(List.of("Entry-level"), JobRelevanceFilter.arbeitnowSeniority("Java Engineer", List.of("berufseinstieg")));
    }

    @Test
    void secondProviderDeduplicatesAcrossSourcePagesAndBuffersSurplusResults() {
        when(arbeitnow.search(1)).thenReturn(new ArbeitnowClient.Page(IntStream.range(0, 8)
                .mapToObj(i -> job(i, false, "Junior Java Developer", "Berlin")).toList(),
                new ArbeitnowClient.Links("https://www.arbeitnow.com/api/job-board-api?page=2")));
        when(arbeitnow.search(2)).thenReturn(page(IntStream.range(5, 23)
                .mapToObj(i -> job(i, false, "Junior Java Developer", "Berlin")).toList()));
        JobSearchCriteria criteria = criteria("EUROPE", "", "NON_REMOTE");
        JobSearchResult first = service.search(criteria);
        JobSearchResult second = service.search(criteria.withPage(2), first.searchId());
        JobSearchResult third = service.search(criteria.withPage(3), first.searchId());
        assertEquals(10, first.jobs().size());
        assertEquals(10, second.jobs().size());
        assertEquals(3, third.jobs().size());
        HashSet<String> ids = new HashSet<>();
        for (JobSearchResult result : List.of(first, second, third)) {
            result.jobs().forEach(job -> assertTrue(ids.add(job.id())));
        }
        assertEquals(23, ids.size());
        assertFalse(third.hasNextPage());
        verify(arbeitnow, times(2)).search(anyInt());
        verifyNoInteractions(himalayas);
    }

    @Test
    void rejectsUnsafeApplicationLinksAndPlainTextNeverContainsMarkup() {
        ArbeitnowClient.Job unsafe = new ArbeitnowClient.Job("x", "Example", "Junior Java Developer", "Java", false,
                "https://www.arbeitnow.com.attacker.test/job", List.of(), List.of(), "Berlin", now.getEpochSecond());
        when(arbeitnow.search(1)).thenReturn(page(List.of(unsafe, job(2, false, "Junior <b>Java</b> Developer", "Berlin"))));
        assertEquals(List.of("Junior Java Developer"), service.search(criteria("EUROPE", "", "NON_REMOTE"))
                .jobs().stream().map(JobPosting::title).toList());
    }

    private JobSearchCriteria criteria(String region, String country, String workplace) {
        return new JobSearchCriteria("Java", region, country, "Entry-level", 1, 0, false, true, workplace);
    }

    private ArbeitnowClient.Page page(List<ArbeitnowClient.Job> jobs) {
        return new ArbeitnowClient.Page(jobs, new ArbeitnowClient.Links(null));
    }

    private ArbeitnowClient.Job job(int id, Boolean remote, String title, String location) {
        return new ArbeitnowClient.Job("example-" + id, "Example", title, "<p>Build Java services.</p>", remote,
                "https://www.arbeitnow.com/jobs/example-" + id, List.of("Java"), List.of("Full Time"), location, now.getEpochSecond());
    }
}
