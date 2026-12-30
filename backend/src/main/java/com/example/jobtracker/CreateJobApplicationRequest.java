package com.example.jobtracker;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateJobApplicationRequest(
        @NotBlank(message = "Company is required.")
        @Size(max = 120, message = "Company must be 120 characters or fewer.")
        String company,

        @NotBlank(message = "Position is required.")
        @Size(max = 160, message = "Position must be 160 characters or fewer.")
        String position,

        @NotNull(message = "Status is required.")
        ApplicationStatus status,

        @NotNull(message = "Applied date is required.")
        LocalDate appliedDate,

        @Size(max = 2000, message = "Notes must be 2000 characters or fewer.")
        String notes
) {
}
