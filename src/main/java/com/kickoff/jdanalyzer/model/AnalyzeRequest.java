package com.kickoff.jdanalyzer.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnalyzeRequest(
        @NotBlank(message = "Job description text is required")
        @Size(max = 50_000, message = "Job description must not exceed 50,000 characters")
        String text
) {}
