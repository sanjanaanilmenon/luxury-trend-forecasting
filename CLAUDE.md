# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

AI-powered luxury/fashion trend intelligence tool: ingests weekly Google Trends search interest for tracked fashion terms, scores them, and produces AI-generated, citation-backed trend reports. `docs/requirements.md` is the full spec (data model, REST API, pipeline, provider plan) — read the relevant section before implementing a feature.

Current state: `backend/` has the skeleton for every module in the spec: full schema (Flyway V1 + example terms in V2), JWT auth, all section 13 endpoints, `TrendsProvider` with mock + CSV + SerpApi (quota counted in `provider_usage`), anchor rescaling, scoring, async ingestion and reports. Still placeholders: report content (no LLM/RAG, no citations), PDF export (501), secondary sources (RSS/YouTube/Reddit/Wikimedia), competitor mention collection, Bucket4j rate limiting, DataForSEO provider. `frontend/` is scaffolded (React/Vite/TypeScript, see `frontend/README.md`): auth (JWT in memory, route guard), API client, dashboard, trend detail page (interest chart, score breakdown, articles). Routes live in `src/routes.tsx`, shared by `App` and the tests. `src/lib/score.ts` mirrors the weights in `TrendScorer.java`; change both together. Competitors and reports pages are not built yet.

Backend layout (package-by-feature under `com.luxuryforecast.trend`): `auth`, `user`, `trends`, `region`, `provider` (TrendsProvider impls, CSV parser, `provider_responses` cache), `ingest` (pipeline, CSV import, anchor rescaling), `scoring`, `content` (sources/articles), `competitor`, `report`, `config`, `common`. The `test` profile (`application-test.yaml`) sets test secrets and the mock provider; `spring-boot:test-run` uses it.

## Backend commands

Run from `backend/` (use `mvnw.cmd` on Windows cmd/PowerShell, `./mvnw` in bash):

```
./mvnw verify                                   # build + all tests
./mvnw test -Dtest=TrendApplicationTests        # single test class
./mvnw test -Dtest=TrendApplicationTests#contextLoads   # single method
./mvnw spring-boot:test-run                     # run app locally with a Testcontainers Postgres
```

- Tests and `spring-boot:test-run` require Docker running (Testcontainers starts `pgvector/pgvector:pg17` via `TestcontainersConfiguration` with `@ServiceConnection`; plain `postgres` lacks the `vector` extension the schema needs).
- Required env vars for a real run: `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`, `APP_JWT_SECRET` (≥32 bytes, startup fails otherwise), `APP_INTERNAL_SECRET`; optional `APP_TRENDS_PROVIDER` (`csv` default, `mock`, `serpapi`), `SERPAPI_API_KEY` (required for `serpapi`, startup fails otherwise), `APP_CORS_ALLOWED_ORIGINS`.
- `application.yaml` has no datasource configured; plain `spring-boot:run` needs DB settings supplied via environment variables (secrets/DB URL must stay in env vars; `.env` is gitignored and Claude is denied reading it).

## Frontend commands

Run from `frontend/`: `npm run dev` (Vite on :5173, proxies `/api` to :8080), `npm test` (Vitest), `npm run build` (tsc + Vite), `npm run lint` (oxlint), `npm run gen:api` (OpenAPI types from the running backend).

## Stack notes

- Java 21, Spring Boot **4.2.0** (the requirements doc says "Spring Boot 3" — the pom is authoritative). Boot 4 uses modular starters, e.g. `spring-boot-starter-webmvc`, `spring-boot-starter-flyway`, and matching `*-test` starters; Testcontainers 2.x package `org.testcontainers.postgresql.PostgreSQLContainer`.
- Base package: `com.luxuryforecast.trend`.
- Persistence: Spring Data JPA + Flyway (PostgreSQL; pgvector planned for article embeddings). Schema changes go in Flyway migrations, not JPA auto-DDL.

## Architecture decisions from the spec

- **Google Trends is the only trend-detection source.** RSS/YouTube/Reddit/Wikimedia are secondary — used for citations, AI summary context and competitor mentions, not for scoring.
- **`TrendsProvider` interface** (term, region, date range → weekly values) with swappable implementations chosen by config: mock (fixtures, build scoring/dashboard first), `CsvTrendsProvider` (MVP default, manual weekly CSV via `POST /api/admin/trends/import`), SerpApi, DataForSEO. All external HTTP via Spring `RestClient`.
- **Raw responses cached** in `provider_responses` (jsonb, 7-day expiry), then normalized into `trend_interest`.
- **Anchor-term rescaling**: web/CSV sources return ≤5 terms per request scaled 0–100 within the request, so each request includes a shared anchor term (4 tracked terms + anchor). CSV imports **replace** a region's series each week, never append.
- **Trend score** = current level + recent growth + duration of the rise (discount one-week spikes); stored in `trend_scores` with `components` jsonb.
- **Competitor spikes**: rolling baseline z-score.
- **Async work**: report generation and ingestion return immediately; client polls. Ingestion is triggered by a scheduled GitHub Actions workflow calling `POST /internal/ingest` with a secret header.
- **Regions**: ISO 3166-2 codes; US default; presets US/FR/GB/IT/IN pulled weekly, others on demand then cached.
- Free-tier constraints drive design: Caffeine instead of Redis, capped JVM heap in Docker, prune old data.
