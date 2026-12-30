package com.example.jobtracker;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class HimalayasClientTest {
    private MockRestServiceServer server;
    private HimalayasClient client;

    @BeforeEach
    void setup() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://himalayas.app");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HimalayasClient(builder.build());
    }

    @Test
    void forwardsFiltersAndReadsTheProviderFormat() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://himalayas.app/jobs/api/search?")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("q", "Java%20Backend"))
                .andExpect(queryParam("country", "HU"))
                .andExpect(queryParam("seniority", "Entry-level"))
                .andExpect(queryParam("page", "2"))
                .andExpect(queryParam("sort", "recent"))
                .andExpect(request -> assertFalse(UriComponentsBuilder.fromUri(request.getURI())
                        .build().getQueryParams().containsKey("ai_training")))
                .andRespond(withSuccess("""
                        {"comments":"Attribution","updatedAt":1800000000,"limit":20,"totalCount":21,
                         "offset":20,"jobs":[{"title":"Junior Java Backend Developer",
                         "companyName":"Example","seniority":["Entry-level"],
                         "locationRestrictions":["Hungary"],"timezoneRestrictions":[1,5.5],
                         "categories":["Java"],"pubDate":1800000000,"expiryDate":1900000000,
                         "applicationLink":"https://himalayas.app/companies/example/jobs/java?utm_source=api",
                         "guid":"https://himalayas.app/companies/example/jobs/java","extraField":"ignored"}]}
                        """, MediaType.APPLICATION_JSON));

        HimalayasClient.Page page = client.search(
                new JobSearchCriteria("Java Backend", "EUROPE", "hu", "Entry-level", 2, 0));

        assertEquals(21L, page.totalCount());
        assertEquals("Hungary", page.jobs().getFirst().locationRestrictions().getFirst());
        assertEquals(5.5, page.jobs().getFirst().timezoneRestrictions().get(1));
        assertTrue(page.jobs().getFirst().applicationLink().endsWith("?utm_source=api"));
        server.verify();
    }

    @Test
    void hideAiTrainingUsesTheProviderClassificationFilter() {
        server.expect(queryParam("ai_training", "hide"))
                .andExpect(request -> assertFalse(UriComponentsBuilder.fromUri(request.getURI())
                        .build().getQueryParams().containsKey("titleOnly")))
                .andRespond(withSuccess("{\"jobs\":[],\"totalCount\":0}", MediaType.APPLICATION_JSON));
        client.search(new JobSearchCriteria("Java", "EUROPE", "", "", 1, 0, true, true));
        server.verify();
    }

    @Test
    void serviceRejectsMisclassifiedTrainingAndExecutiveJobsFromARealShapedResponse() {
        server.expect(queryParam("ai_training", "hide"))
                .andExpect(queryParam("seniority", "Entry-level"))
                .andRespond(withSuccess("""
                        {"limit":20,"totalCount":3,"jobs":[
                          {"title":"Coding Expert, AI Trainer","companyName":"Example",
                           "seniority":["Entry-level"],"locationRestrictions":["Poland"],
                           "categories":["AI-Coding-Agent-Trainer"],"description":"TypeScript",
                           "expiryDate":1900000000,"guid":"https://himalayas.app/companies/example/jobs/trainer",
                           "applicationLink":"https://himalayas.app/companies/example/jobs/trainer?utm_source=api"},
                          {"title":"Chief Technology Officer (CTO)","companyName":"Example",
                           "seniority":["Mid-level","Entry-level","Executive"],"locationRestrictions":[],
                           "categories":["CTO"],"description":"TypeScript",
                           "expiryDate":1900000000,"guid":"https://himalayas.app/companies/example/jobs/cto",
                           "applicationLink":"https://himalayas.app/companies/example/jobs/cto?utm_source=api"},
                          {"title":"Junior Product Engineer TS, React, Next.js & AI","companyName":"Example",
                           "seniority":["Entry-level"],"locationRestrictions":["Germany"],
                           "categories":["Software-Engineer"],"description":"TypeScript",
                           "expiryDate":1900000000,"guid":"https://himalayas.app/companies/example/jobs/junior",
                           "applicationLink":"https://himalayas.app/companies/example/jobs/junior?utm_source=api"}]}
                        """, MediaType.APPLICATION_JSON));
        JobSearchService service = new JobSearchService(client, org.mockito.Mockito.mock(ArbeitnowClient.class),
                Clock.fixed(Instant.parse("2026-12-28T12:00:00Z"), ZoneOffset.UTC));
        JobSearchResult result = service.search(
                new JobSearchCriteria("TypeScript", "EUROPE", "", "Entry-level", 1, 0, false, true));
        assertEquals(List.of("Junior Product Engineer TS, React, Next.js & AI"),
                result.jobs().stream().map(JobPosting::title).toList());
        assertEquals(3, result.scannedCount());
        assertTrue(result.pageReady());
        assertFalse(result.hasNextPage());
        server.verify();
    }

    @Test
    void encodesLiteralPlusCharactersInKeywords() {
        server.expect(queryParam("q", "C%2B%2B"))
                .andRespond(withSuccess("{\"jobs\":[],\"totalCount\":0}", MediaType.APPLICATION_JSON));
        client.search(new JobSearchCriteria("C++", "EUROPE", "", "", 1, 0));
        server.verify();
    }

    @Test
    void rateLimitBecomesRetryableServiceError() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", "120").body("upstream details"));
        JobSourceException error = assertThrows(JobSourceException.class, () -> client.search(criteria()));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertEquals(120, error.retryAfterSeconds());
        assertFalse(error.getMessage().contains("upstream details"));
    }

    @Test
    void missingRateLimitHeaderUsesSafeDefault() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertEquals(60, assertThrows(JobSourceException.class,
                () -> client.search(criteria())).retryAfterSeconds());
    }

    @Test
    void malformedBodyIsNotPresentedAsAnEmptyJobList() {
        server.expect(anything()).andRespond(withSuccess("{", MediaType.APPLICATION_JSON));
        assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(JobSourceException.class,
                () -> client.search(criteria())).status());
    }

    @Test
    void missingJobsIsNotPresentedAsAnEmptyJobList() {
        server.expect(anything()).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(JobSourceException.class,
                () -> client.search(criteria())).status());
    }

    @Test
    void connectionFailureBecomesReadableServiceError() {
        server.expect(anything()).andRespond(withException(new IOException("internal network details")));
        JobSourceException error = assertThrows(JobSourceException.class, () -> client.search(criteria()));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertFalse(error.getMessage().contains("internal network details"));
    }

    @Test
    void upstreamFailureDoesNotExposeItsResponseBody() {
        server.expect(anything()).andRespond(withServerError().body("internal provider details"));
        JobSourceException error = assertThrows(JobSourceException.class, () -> client.search(criteria()));
        assertEquals(HttpStatus.BAD_GATEWAY, error.status());
        assertFalse(error.getMessage().contains("internal provider details"));
    }

    private JobSearchCriteria criteria() {
        return new JobSearchCriteria("Java", "EUROPE", "", "", 1, 0);
    }
}
