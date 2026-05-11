package com.kickoff.jdanalyzer.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.TextBlockParam;
import com.kickoff.jdanalyzer.model.AnalyzeResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ClaudeService {

    private static final Logger log = LoggerFactory.getLogger(ClaudeService.class);

    /*
     * PROMPT CACHING CONCEPT:
     * This system prompt is identical on every request — same bytes, same position.
     * Anthropic caches it server-side after the first call.
     * First request: pays 1.25x normal token price (cache write cost).
     * All subsequent requests: pays 0.1x (cache read) — ~90% savings.
     * Breakeven: 2 requests. After that, every call is cheaper.
     *
     * Rule: stable content goes first, variable content (the user's JD) goes after.
     * Any change to the cached prefix invalidates everything after it.
     */
    private static final String SYSTEM_PROMPT = """
            You are an expert job description analyzer. Given a job posting, extract and structure:

            1. **Role Summary** — 2-3 sentence overview of the position
            2. **Required Skills** — must-have technical and soft skills
            3. **Nice-to-Have Qualifications** — preferred but not required
            4. **Tech Stack** — languages, frameworks, tools mentioned
            5. **Compensation & Benefits** — salary range, equity, perks (if mentioned)
            6. **Culture Signals** — team size, work style, company stage indicators
            7. **Red Flags** — vague requirements, excessive scope, unrealistic expectations
            8. **Fit Score Indicators** — what profile would be a strong match

            Be concise and structured. Use markdown for readability.
            """;

    /*
     * MODEL CHOICE:
     * Model.of("claude-haiku-4-5") uses the model alias — Anthropic routes it to
     * the latest stable Haiku release. Haiku costs $1/$5 per 1M in/out tokens.
     * For $5 in credits, that's ~5,000 JD analyses. Sufficient for this task.
     * Use Model.of("id") when no SDK constant exists for a model string.
     */
    private static final Model MODEL = Model.of("claude-haiku-4-5");

    /*
     * AnthropicClient is the main SDK entry point.
     * It's thread-safe and expensive to create (sets up an OkHttp connection pool),
     * so we create it once here as a field — not inside the analyze() method.
     * Spring's @Service is a singleton by default, so this client is shared across requests.
     */
    private final AnthropicClient client;

    /*
     * @Value("${anthropic.api-key}") tells Spring to inject the value from
     * application.yml's anthropic.api-key property, which itself reads from the
     * ANTHROPIC_API_KEY environment variable. The key never appears in source code.
     */
    public ClaudeService(@Value("${anthropic.api-key}") String apiKey) {
        this.client = AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .build();
    }

    public AnalyzeResponse analyze(String jobDescriptionText) {
        log.debug("Sending JD to Claude ({} chars)", jobDescriptionText.length());

        /*
         * MessageCreateParams is the request object — built with a fluent builder.
         * Every field maps directly to the Claude API JSON body.
         *
         * systemOfTextBlockParams() vs addSystemMessage():
         * The TextBlockParam form lets us attach CacheControlEphemeral to the system
         * prompt — that's the prompt caching marker. The simpler addSystemMessage()
         * doesn't support cache_control, so we must use the TextBlockParam form here.
         */
        MessageCreateParams params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(2048L)
                .systemOfTextBlockParams(List.of(
                        TextBlockParam.builder()
                                .text(SYSTEM_PROMPT)
                                .cacheControl(CacheControlEphemeral.builder().build())
                                .build()
                ))
                .addUserMessage(jobDescriptionText)
                .build();

        StringBuilder analysis = new StringBuilder();

        /*
         * WHY ARRAYS INSTEAD OF PLAIN LONGS?
         * Java lambdas can only capture "effectively final" variables — variables
         * that are never reassigned after capture. A plain `long inputTokens = 0`
         * can't be reassigned inside the lambda. But a `long[]` array IS effectively
         * final (the reference doesn't change), while its contents can be mutated.
         * This is the standard Java workaround for mutable lambda captures.
         */
        String[] modelName = {MODEL.toString()};
        long[] inputTokens = {0L};
        long[] outputTokens = {0L};
        long[] cachedTokens = {0L};

        /*
         * STREAMING CONCEPT:
         * createStreaming() opens a Server-Sent Events (SSE) connection to Claude.
         * Instead of waiting for the full response (which could take 30+ seconds),
         * tokens arrive incrementally as Claude generates them.
         *
         * WHY: Prevents HTTP read timeouts on long responses.
         * HOW: StreamResponse implements AutoCloseable, so try-with-resources
         *      closes the connection automatically when we're done.
         *
         * The stream produces RawMessageStreamEvent — a sealed type with multiple
         * subtypes. Each .ifPresent() call safely unpacks the one we care about.
         *
         * Event sequence for a complete response:
         *   message_start      → model name, initial usage (input tokens)
         *   content_block_start → signals a new text block is beginning
         *   content_block_delta (many) → individual text chunks to accumulate
         *   content_block_stop → block is complete
         *   message_delta      → final usage (output tokens)
         *   message_stop       → stream is done
         */
        try (StreamResponse<RawMessageStreamEvent> stream =
                     client.messages().createStreaming(params)) {

            stream.stream().forEach(event -> {

                // message_start: fired once at the beginning — gives us model + input usage
                event.messageStart().ifPresent(ms -> {
                    modelName[0] = ms.message().model().toString();
                    inputTokens[0] = ms.message().usage().inputTokens();
                    // cacheReadInputTokens is Optional — only present when cache was hit
                    ms.message().usage().cacheReadInputTokens()
                            .ifPresent(c -> cachedTokens[0] = c);
                });

                // content_block_delta: fired many times — each carries a text chunk
                event.contentBlockDelta()
                        .flatMap(delta -> delta.delta().text())
                        .ifPresent(t -> analysis.append(t.text()));

                // message_delta: fired once at the end — gives us output token count
                event.messageDelta()
                        .ifPresent(md -> outputTokens[0] = md.usage().outputTokens());
            });
        }

        log.debug("Done — in:{} cached:{} out:{}", inputTokens[0], cachedTokens[0], outputTokens[0]);

        return new AnalyzeResponse(
                analysis.toString(),
                modelName[0],
                inputTokens[0],
                outputTokens[0],
                cachedTokens[0]
        );
    }
}
