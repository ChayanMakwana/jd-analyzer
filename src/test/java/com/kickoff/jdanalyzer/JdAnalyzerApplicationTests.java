package com.kickoff.jdanalyzer;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/*
 * @SpringBootTest boots the full application context (same as production startup).
 * @TestPropertySource overrides application.yml properties for this test.
 * We supply a fake API key so Spring doesn't fail on the missing env variable —
 * the test only verifies wiring, not real Claude API calls.
 */
@SpringBootTest
@TestPropertySource(properties = "anthropic.api-key=test-key")
class JdAnalyzerApplicationTests {

    @Test
    void contextLoads() {
        // If the Spring context fails to start, this test fails with the root cause.
        // No assertions needed — a successful start is the assertion.
    }
}
