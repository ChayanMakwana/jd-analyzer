# JD Analyzer

A Spring Boot REST API that analyzes job descriptions using Claude AI. Paste a job posting and get back structured insights: required skills, tech stack, red flags, culture signals, and fit indicators.

Built as a learning project to deeply understand the Anthropic Java SDK, LLM streaming, and prompt caching.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3.2.5 |
| Build tool | Maven |
| AI model | Claude Haiku 4.5 (Anthropic) |
| SDK | anthropic-java 2.27.0 |
| Deploy target (planned) | AWS ECS Fargate + RDS PostgreSQL |

---

## Getting Started

### Prerequisites
- Java 17+
- Maven 3.8+
- An [Anthropic API key](https://console.anthropic.com/)

### Setup

```bash
# 1. Clone the repo
git clone https://github.com/YOUR_USERNAME/jd-analyzer.git
cd jd-analyzer

# 2. Create your local env file (.env is gitignored — never committed)
cp .env.example .env
# Open .env and paste your real ANTHROPIC_API_KEY

# 3. Load env vars and start the server
export $(cat .env | xargs)
mvn spring-boot:run
```

Server starts on `http://localhost:8080`.

---

## API

### `POST /analyze`

Analyzes a job description and returns structured insights.

**Request**
```json
{
  "text": "Senior Software Engineer at Acme Corp..."
}
```

| Field | Type | Constraints |
|---|---|---|
| `text` | String | Required, max 50,000 characters |

**Response**
```json
{
  "analysis": "## Role Summary\n...",
  "model": "claude-haiku-4-5",
  "inputTokens": 312,
  "outputTokens": 487,
  "cachedTokens": 290
}
```

| Field | Description |
|---|---|
| `analysis` | Markdown-formatted analysis (8 sections) |
| `model` | Model that processed the request |
| `inputTokens` | Total input tokens billed |
| `outputTokens` | Tokens generated |
| `cachedTokens` | Input tokens served from cache (~90% cheaper) |

**Example curl**
```bash
curl -X POST http://localhost:8080/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "Senior Software Engineer at Acme Corp. 5+ years Java, Spring Boot, AWS required. Salary $150k-$180k."}'
```

---

## Key Design Decisions

**Why streaming?**
Claude can take 10–30 seconds on a long analysis. A blocking call would hit the HTTP read timeout. `createStreaming()` opens a Server-Sent Events connection — tokens arrive as they're generated, so the connection stays alive the whole time.

**Why prompt caching?**
The 8-point analysis structure in the system prompt is identical every request. Anthropic's prompt caching stores this prefix server-side after the first call. Subsequent requests pay ~10% of normal input token cost for those tokens. Breakeven: 2 requests.

**Why Haiku over Opus?**
Structured extraction (summarize, categorize, flag) doesn't need Opus-level reasoning. Haiku costs $1/$5 per 1M in/out tokens vs Opus's $5/$25. Same task, 5x cheaper.

---

## Project Roadmap

- [x] Week 1–2: Working `POST /analyze` with streaming + prompt caching
- [ ] Week 3–4: Structured JSON extraction (replace markdown with typed fields)
- [ ] Week 5–6: PostgreSQL persistence — save and retrieve analyses
- [ ] Week 7–8: User authentication (JWT)
- [ ] Week 9–10: AWS ECS Fargate deployment + RDS

---

## Daily Progress Log

### 2026-05-12 — Day 1

**What I built:**
- Full Spring Boot project scaffold from scratch
- Integrated Anthropic Java SDK with `AnthropicOkHttpClient`
- Streaming response handling via `createStreaming()` and `RawMessageStreamEvent`
- Prompt caching on the system prompt with `CacheControlEphemeral`
- Token usage tracking (input, output, cached) surfaced in the API response
- Input validation with `@Valid`, `@NotBlank`, `@Size`
- Git repo with proper `.gitignore` — secrets never committed

**What I learned:**
- `@SpringBootApplication` is a composite of `@Configuration` + `@EnableAutoConfiguration` + `@ComponentScan`
- Java records auto-generate constructor, getters, equals, hashCode, toString — replaces ~40 lines of boilerplate
- Lambda variables must be "effectively final"; use `long[]` instead of `long` to mutate inside a lambda
- Streaming events arrive in order: `message_start` → many `content_block_delta` → `message_delta`. Each carries different data
- Prompt caching requires minimum ~1024 tokens to activate and the cached prefix must be byte-identical across requests
- `.gitignore` must be committed before all other files so secrets can never accidentally be staged
- `Model.of("claude-haiku-4-5")` uses a model alias; adding a date suffix pins to an exact version (useful in production)
