package com.example.jobtracker;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(JobApplicationController.class)
class JobApplicationControllerTest {

    private static final UpdateJobApplicationRequest VALID_UPDATE =
            new UpdateJobApplicationRequest(
                    "Updated Company", "Backend Developer", ApplicationStatus.INTERVIEW,
                    LocalDate.of(2026, 12, 20), "Interview scheduled."
            );

    private static final String VALID_UPDATE_JSON = """
            {
              "company": "Updated Company",
              "position": "Backend Developer",
              "status": "INTERVIEW",
              "appliedDate": "2026-12-20",
              "notes": "Interview scheduled."
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JobApplicationService jobApplicationService;

    @Test
    void createReturnsCreatedWithSavedApplication() throws Exception {
        CreateJobApplicationRequest request = new CreateJobApplicationRequest(
                "Test Company", "Junior Java Developer", ApplicationStatus.APPLIED,
                LocalDate.of(2026, 12, 19), "Test application."
        );

        JobApplication saved = new JobApplication(
                request.company(), request.position(), request.status(),
                request.appliedDate(), request.notes()
        );
        // Supply the generated ID for this response fixture without using a database.
        ReflectionTestUtils.setField(saved, "id", 42L);
        given(jobApplicationService.create(request)).willReturn(saved);

        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "company": "Test Company",
                                  "position": "Junior Java Developer",
                                  "status": "APPLIED",
                                  "appliedDate": "2026-12-19",
                                  "notes": "Test application."
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.company").value("Test Company"))
                .andExpect(jsonPath("$.position").value("Junior Java Developer"))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.appliedDate").value("2026-12-19"))
                .andExpect(jsonPath("$.notes").value("Test application."));

        verify(jobApplicationService).create(request);
    }

    @Test
    void createRejectsBlankCompanyBeforeCallingService() throws Exception {
        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "company": "   ",
                                  "position": "Junior Java Developer",
                                  "status": "APPLIED",
                                  "appliedDate": "2026-12-19"
                                }
                                """))
                .andExpect(apiError(400, "Please check the application details.", "/api/applications"))
                .andExpect(jsonPath("$.fieldErrors.company").value("Company is required."));

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void createRejectsUnknownStatusBeforeCallingService() throws Exception {
        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "company": "Test Company",
                                  "position": "Junior Java Developer",
                                  "status": "UNKNOWN",
                                  "appliedDate": "2026-12-19"
                                }
                                """))
                .andExpect(apiError(
                        400, "Request body contains invalid JSON or invalid field values.",
                        "/api/applications"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void listReturnsApplicationsAsJsonArray() throws Exception {
        given(jobApplicationService.findAll()).willReturn(List.of(savedApplication()));

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(42))
                .andExpect(jsonPath("$[0].company").value("Test Company"))
                .andExpect(jsonPath("$[0].status").value("APPLIED"))
                .andExpect(jsonPath("$[0].appliedDate").value("2026-12-19"));

        verify(jobApplicationService).findAll();
    }

    @Test
    void listReturnsEmptyJsonArrayWhenThereAreNoApplications() throws Exception {
        given(jobApplicationService.findAll()).willReturn(List.of());

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());

        verify(jobApplicationService).findAll();
    }

    @Test
    void getByIdReturnsExistingApplication() throws Exception {
        given(jobApplicationService.findById(42L))
                .willReturn(Optional.of(savedApplication()));

        mockMvc.perform(get("/api/applications/42"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.company").value("Test Company"))
                .andExpect(jsonPath("$.position").value("Junior Java Developer"))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.appliedDate").value("2026-12-19"))
                .andExpect(jsonPath("$.notes").value("Test application."));

        verify(jobApplicationService).findById(42L);
    }

    @Test
    void getByIdReturnsNotFoundWhenApplicationDoesNotExist() throws Exception {
        given(jobApplicationService.findById(999999L)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/applications/999999"))
                .andExpect(apiError(404, "Application not found.", "/api/applications/999999"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        verify(jobApplicationService).findById(999999L);
    }

    @Test
    void updateReturnsUpdatedApplicationWithTheSameId() throws Exception {
        JobApplication updated = new JobApplication(
                VALID_UPDATE.company(), VALID_UPDATE.position(), VALID_UPDATE.status(),
                VALID_UPDATE.appliedDate(), VALID_UPDATE.notes()
        );
        ReflectionTestUtils.setField(updated, "id", 42L);
        given(jobApplicationService.update(42L, VALID_UPDATE))
                .willReturn(Optional.of(updated));

        mockMvc.perform(put("/api/applications/42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_UPDATE_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.company").value("Updated Company"))
                .andExpect(jsonPath("$.position").value("Backend Developer"))
                .andExpect(jsonPath("$.status").value("INTERVIEW"))
                .andExpect(jsonPath("$.appliedDate").value("2026-12-20"))
                .andExpect(jsonPath("$.notes").value("Interview scheduled."));

        verify(jobApplicationService).update(42L, VALID_UPDATE);
    }

    @Test
    void updateReturnsNotFoundWhenApplicationDoesNotExist() throws Exception {
        given(jobApplicationService.update(999999L, VALID_UPDATE))
                .willReturn(Optional.empty());

        mockMvc.perform(put("/api/applications/999999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_UPDATE_JSON))
                .andExpect(apiError(404, "Application not found.", "/api/applications/999999"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        verify(jobApplicationService).update(999999L, VALID_UPDATE);
    }

    @Test
    void updateRejectsBlankCompanyBeforeCallingService() throws Exception {
        mockMvc.perform(put("/api/applications/42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "company": "   ",
                                  "position": "Backend Developer",
                                  "status": "INTERVIEW",
                                  "appliedDate": "2026-12-20"
                                }
                                """))
                .andExpect(apiError(400, "Please check the application details.", "/api/applications/42"))
                .andExpect(jsonPath("$.fieldErrors.company").value("Company is required."));

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void deleteReturnsNoContentWhenApplicationExists() throws Exception {
        given(jobApplicationService.delete(42L)).willReturn(true);

        mockMvc.perform(delete("/api/applications/42"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(jobApplicationService).delete(42L);
    }

    @Test
    void deleteReturnsNotFoundWhenApplicationDoesNotExist() throws Exception {
        given(jobApplicationService.delete(999999L)).willReturn(false);

        mockMvc.perform(delete("/api/applications/999999"))
                .andExpect(apiError(404, "Application not found.", "/api/applications/999999"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        verify(jobApplicationService).delete(999999L);
    }

    @Test
    void createReturnsCommonErrorForMalformedJson() throws Exception {
        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(apiError(
                        400, "Request body contains invalid JSON or invalid field values.",
                        "/api/applications"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void createReturnsCommonErrorForInvalidDate() throws Exception {
        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "company": "Test Company",
                                  "position": "Junior Java Developer",
                                  "status": "APPLIED",
                                  "appliedDate": "not-a-date"
                                }
                                """))
                .andExpect(apiError(
                        400, "Request body contains invalid JSON or invalid field values.",
                        "/api/applications"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void createReturnsAllMissingFieldErrors() throws Exception {
        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(apiError(400, "Please check the application details.", "/api/applications"))
                .andExpect(jsonPath("$.fieldErrors.company").value("Company is required."))
                .andExpect(jsonPath("$.fieldErrors.position").value("Position is required."))
                .andExpect(jsonPath("$.fieldErrors.status").value("Status is required."))
                .andExpect(jsonPath("$.fieldErrors.appliedDate").value("Applied date is required."));

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void getByIdReturnsCommonErrorForNonNumericId() throws Exception {
        mockMvc.perform(get("/api/applications/not-a-number"))
                .andExpect(apiError(
                        400, "Application ID must be a whole number.",
                        "/api/applications/not-a-number"))
                .andExpect(jsonPath("$.fieldErrors.id").value("Must be a whole number."));

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void unknownEndpointReturnsCommonNotFoundError() throws Exception {
        mockMvc.perform(get("/api/no-such-endpoint"))
                .andExpect(apiError(404, "Endpoint not found.", "/api/no-such-endpoint"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void updateReturnsErrorForMissingAppliedDate() throws Exception {
        mockMvc.perform(put("/api/applications/42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "company": "Test Company",
                                  "position": "Backend Developer",
                                  "status": "INTERVIEW"
                                }
                                """))
                .andExpect(apiError(400, "Please check the application details.", "/api/applications/42"))
                .andExpect(jsonPath("$.fieldErrors.appliedDate").value("Applied date is required."));

        verifyNoInteractions(jobApplicationService);
    }

    @Test
    void updateReturnsErrorForNotesExceedingTheLimit() throws Exception {
        String requestBody = VALID_UPDATE_JSON.replace("Interview scheduled.", "x".repeat(2001));

        mockMvc.perform(put("/api/applications/42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(apiError(400, "Please check the application details.", "/api/applications/42"))
                .andExpect(jsonPath("$.fieldErrors.notes").value("Notes must be 2000 characters or fewer."));

        verifyNoInteractions(jobApplicationService);
    }

    private ResultMatcher apiError(int expectedStatus, String message, String path) {
        return result -> {
            status().is(expectedStatus).match(result);
            content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON).match(result);
            jsonPath("$.status").value(expectedStatus).match(result);
            jsonPath("$.message").value(message).match(result);
            jsonPath("$.path").value(path).match(result);
            jsonPath("$.fieldErrors").isMap().match(result);
        };
    }

    private JobApplication savedApplication() {
        JobApplication application = new JobApplication(
                "Test Company", "Junior Java Developer", ApplicationStatus.APPLIED,
                LocalDate.of(2026, 12, 19), "Test application."
        );
        ReflectionTestUtils.setField(application, "id", 42L);
        return application;
    }
}
