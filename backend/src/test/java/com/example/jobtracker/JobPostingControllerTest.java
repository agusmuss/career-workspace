package com.example.jobtracker;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(JobPostingController.class)
class JobPostingControllerTest {
    @Autowired private MockMvc mvc;
    @MockitoBean private JobSearchService service;

    @Test
    void searchUsesEuropeanDefaultsAndReturnsPagination() throws Exception {
        given(service.search(any())).willReturn(new JobSearchResult(List.of(), 1, 20, true,
                Instant.parse("2026-12-28T12:00:00Z")));
        mvc.perform(get("/api/jobs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.jobs").isArray())
                .andExpect(jsonPath("$.scannedCount").value(20))
                .andExpect(jsonPath("$.lastPage").value(1))
                .andExpect(jsonPath("$.nextPage").value(2))
                .andExpect(jsonPath("$.pageReady").value(true))
                .andExpect(jsonPath("$.hasNextPage").value(true));
        verify(service).search(new JobSearchCriteria("", "EUROPE", "", "", 1, 0));
    }

    @Test
    void acceptsBothSearchOptions() throws Exception {
        given(service.search(any())).willReturn(new JobSearchResult(List.of(), 1, 0, false, Instant.now()));
        mvc.perform(get("/api/jobs").param("keywords", "Java")
                        .param("titleOnly", "true").param("excludeAiTraining", "true"))
                .andExpect(status().isOk());
        verify(service).search(new JobSearchCriteria("Java", "EUROPE", "", "", 1, 0, true, true));
    }

    @Test
    void acceptsGlobalRegionsAndWorkArrangements() throws Exception {
        given(service.search(any())).willReturn(new JobSearchResult(List.of(), 1, 0, false, Instant.now()));
        mvc.perform(get("/api/jobs").param("region", "ASIA").param("country", "JP")
                        .param("workArrangement", "NON_REMOTE"))
                .andExpect(status().isOk());
        verify(service).search(new JobSearchCriteria("", "ASIA", "JP", "", 1, 0, false, false, "NON_REMOTE"));
    }

    @Test
    void invalidWorkArrangementReturnsSharedValidationError() throws Exception {
        mvc.perform(get("/api/jobs").param("workArrangement", "pretend"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.workArrangement").isString());
        verifyNoInteractions(service);
    }

    @Test
    void malformedBooleanOptionsUseShared400Format() throws Exception {
        for (String option : List.of("titleOnly", "excludeAiTraining")) {
            mvc.perform(get("/api/jobs").param(option, "invalid"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.path").value("/api/jobs"))
                    .andExpect(jsonPath("$.fieldErrors." + option).isString());
        }
        verifyNoInteractions(service);
    }

    @Test
    void continuationUsesTheSearchSessionAndLogicalResultsPage() throws Exception {
        String searchId = "11111111-1111-1111-1111-111111111111";
        JobSearchCriteria criteria = new JobSearchCriteria("Java", "EUROPE", "", "", 2, 0);
        given(service.search(criteria, searchId)).willReturn(new JobSearchResult(
                List.of(), 2, 100, true, Instant.now(), 5, 3, searchId, true));
        mvc.perform(get("/api/jobs").param("keywords", "Java").param("page", "2").param("searchId", searchId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.nextPage").value(3)).andExpect(jsonPath("$.searchId").value(searchId));
        verify(service).search(criteria, searchId);
    }

    @Test
    void expiredSearchReturnsReadableConflictInsteadOfChangingTheResultOrder() throws Exception {
        given(service.search(any(), any(String.class))).willThrow(new JobSearchExpiredException());
        mvc.perform(get("/api/jobs").param("searchId", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("This search has expired. Run the search again to refresh the results."))
                .andExpect(jsonPath("$.path").value("/api/jobs"));
    }

    @Test
    void invalidFiltersUseShared400FormatWithoutCallingProvider() throws Exception {
        mvc.perform(get("/api/jobs").param("country", "US").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/jobs"))
                .andExpect(jsonPath("$.fieldErrors.country").isString())
                .andExpect(jsonPath("$.fieldErrors.page").isString());
        verifyNoInteractions(service);
    }

    @Test
    void malformedNumericParameterUsesShared400Format() throws Exception {
        mvc.perform(get("/api/jobs").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.path").value("/api/jobs"))
                .andExpect(jsonPath("$.fieldErrors.page").isString());
        verifyNoInteractions(service);
    }

    @Test
    void rateLimitReturnsCommonJsonAndRetryHeader() throws Exception {
        given(service.search(any())).willThrow(new JobSourceException(HttpStatus.SERVICE_UNAVAILABLE, "Try later", 60));
        mvc.perform(get("/api/jobs")).andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.message").value("Try later"))
                .andExpect(jsonPath("$.fieldErrors").isMap());
    }

    @Test
    void countryOptionsDoNotContactExternalProvider() throws Exception {
        mvc.perform(get("/api/jobs/countries")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'HU')].european").value(contains(true)))
                .andExpect(jsonPath("$[?(@.code == 'US')].european").value(contains(false)))
                .andExpect(jsonPath("$[?(@.code == 'JP')].regions[0]").value("ASIA"))
                .andExpect(jsonPath("$[?(@.code == 'BR')].regions[0]").value("SOUTH_AMERICA"));
        verifyNoInteractions(service);
    }
}
