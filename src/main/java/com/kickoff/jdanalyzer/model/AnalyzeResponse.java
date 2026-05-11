package com.kickoff.jdanalyzer.model;

public record AnalyzeResponse(
        String analysis,
        String model,
        long inputTokens,
        long outputTokens,
        long cachedTokens
) {}
