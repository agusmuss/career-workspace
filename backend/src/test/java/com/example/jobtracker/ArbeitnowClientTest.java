package com.example.jobtracker;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ArbeitnowClientTest {
    private MockRestServiceServer server;
    private ArbeitnowClient client;

    @BeforeEach
    void setup() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://www.arbeitnow.com");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ArbeitnowClient(builder.build(), Clock.fixed(Instant.parse("2026-12-30T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void decodesDocumentedFieldsAndSharesRawPagesBetweenQueries() {
        server.expect(requestTo("https://www.arbeitnow.com/api/job-board-api?page=1"))
                .andRespond(withSuccess("""
                    {"data":[{"slug":"java","company_name":"Example","title":"Junior Java Developer",
                    "description":"<p>Java</p>","remote":false,"url":"https://www.arbeitnow.com/jobs/java",
                    "tags":["Java"],"job_types":["berufseinstieg"],"location":"Berlin","created_at":1798632000}],
                    "links":{"next":"https://www.arbeitnow.com/api/job-board-api?page=2"}}
                    """, MediaType.APPLICATION_JSON));
        ArbeitnowClient.Page first = client.search(1);
        assertEquals("Example", first.data().getFirst().companyName());
        assertEquals(false, first.data().getFirst().remote());
        assertEquals("berufseinstieg", first.data().getFirst().jobTypes().getFirst());
        assertSame(first, client.search(1));
        server.verify();
    }

    @Test
    void missingDataOrLinksIsAnErrorRatherThanAnEmptySuccessfulSearch() {
        server.expect(anything()).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(JobSourceException.class, () -> client.search(1)).status());
    }

    @Test
    void failedRequestsAreNotCached() {
        server.expect(anything()).andRespond(withServerError());
        server.expect(anything()).andRespond(withSuccess("{\"data\":[],\"links\":{\"next\":null}}", MediaType.APPLICATION_JSON));
        assertThrows(JobSourceException.class, () -> client.search(1));
        assertTrue(client.search(1).data().isEmpty());
        server.verify();
    }

    @Test
    void neverFollowsAProviderSuppliedPaginationUrl() {
        server.expect(requestTo("https://www.arbeitnow.com/api/job-board-api?page=1"))
                .andRespond(withSuccess("{\"data\":[],\"links\":{\"next\":\"http://internal.invalid/secret\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://www.arbeitnow.com/api/job-board-api?page=2"))
                .andRespond(withSuccess("{\"data\":[],\"links\":{\"next\":null}}", MediaType.APPLICATION_JSON));
        client.search(1);
        client.search(2);
        server.verify();
    }

    @Test
    void rateLimitUsesTheSharedRetryableError() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("private upstream details"));
        JobSourceException error = assertThrows(JobSourceException.class, () -> client.search(1));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertEquals(60, error.retryAfterSeconds());
        assertFalse(error.getMessage().contains("private upstream"));
    }

    @Test
    void connectionFailureIsReadable() {
        server.expect(anything()).andRespond(withException(new IOException("internal details")));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(JobSourceException.class, () -> client.search(1)).status());
    }
}
