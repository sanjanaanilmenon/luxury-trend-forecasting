# Backend

Spring Boot 4 / Java 21 API for the luxury trend tool: weekly Google Trends ingestion, scoring and reports. The full
spec is in [docs/requirements.md](../docs/requirements.md).

## Run it locally

Docker must be running; tests and the local run start their own Postgres (with pgvector) through Testcontainers.

```bash
./mvnw spring-boot:test-run   # API on http://localhost:8080 with the mock trends provider
./mvnw verify                 # build and all tests, no external calls
```

On Windows cmd or PowerShell use `mvnw.cmd`. API docs are at `/swagger-ui.html`.

The database starts empty. Fill the preset regions with mock data (the secret is the local test value):

```bash
curl -X POST -H "X-Internal-Secret: test-internal-secret" http://localhost:8080/internal/ingest
```

To run against your own database, set the variables below and use `./mvnw spring-boot:run`. The database needs the
`vector` extension; Flyway creates the schema.

There is no endpoint that makes an admin. Register a user, then run
`update users set role = 'ADMIN' where email = '...'` and log in again.

## Environment variables

Secrets belong in the environment, never in the repo.

| Variable | Required | Purpose |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | yes | JDBC URL, for example `jdbc:postgresql://host/db?sslmode=require` |
| `SPRING_DATASOURCE_USERNAME` | yes | Database user |
| `SPRING_DATASOURCE_PASSWORD` | yes | Database password |
| `APP_JWT_SECRET` | yes | Signs login tokens; at least 32 bytes, startup fails otherwise |
| `APP_INTERNAL_SECRET` | for ingestion | Value of the `X-Internal-Secret` header; when blank, every `/internal` call is refused |
| `APP_CORS_ALLOWED_ORIGINS` | in production | Frontend origins, comma separated; default `http://localhost:5173` |
| `APP_TRENDS_PROVIDER` | no | `csv` (default), `serpapi`, `dataforseo` or `mock` |
| `APP_TRENDS_FALLBACK_PROVIDER` | no | Same names, or `none`; default `csv` |
| `APP_TRENDS_ANCHOR_TERM` | no | Term shared by every request; default `fashion` |
| `SERPAPI_API_KEY` | for `serpapi` | Startup fails without it when `serpapi` is selected |
| `DATAFORSEO_LOGIN` | for `dataforseo` | API login; startup fails without it when `dataforseo` is selected |
| `DATAFORSEO_PASSWORD` | for `dataforseo` | API password, as above |
| `OPENAI_API_KEY` | no | Enables embeddings and AI-written reports; without it articles are linked by keyword and reports are assembled without AI |
| `OPENAI_BASE_URL`, `OPENAI_CHAT_MODEL`, `OPENAI_EMBEDDING_MODEL` | no | Override the endpoint and models set in `application.yaml` |
| `APP_REPORTS_RATE_LIMIT` | no | Reports per user per hour; default 5 |
| `YOUTUBE_API_KEY` | no | Enables YouTube as a content source |
| `REDDIT_CLIENT_ID`, `REDDIT_CLIENT_SECRET` | no | Enable Reddit as a content source; both are needed |
| `APP_CONTENT_USER_AGENT` | no | User-Agent sent to feeds and Wikimedia |
| `PORT` | no | HTTP port; default 8080, set by hosts such as Render |

Everything else is in [application.yaml](src/main/resources/application.yaml) and can be overridden the same way: drop
the dashes and use underscores for dots, so `app.trends.serpapi.monthly-limit` is `APP_TRENDS_SERPAPI_MONTHLYLIMIT`.

## Trends providers

| Name | Data | Notes |
| --- | --- | --- |
| `csv` | Files uploaded by an admin | Cannot fetch, so only imported regions have data |
| `serpapi` | SerpApi | Limits default to the free plan: 250 requests a month, on-demand pulls stop at 180, 50 an hour |
| `dataforseo` | DataForSEO live endpoint | Every request is billed. The limits (800 a month, on-demand 700) cap spending |
| `mock` | Generated | Local development and tests |

**Fallback.** When the primary runs out of quota or a call fails, the fallback is tried for the whole region. An
automated fallback fetches; note that `dataforseo` bills for it. A `csv` fallback uses the newest imported files, kept
for 90 days, and only when they are newer than the stored data. If neither helps, the region keeps its data.
With a `csv` primary, an automated fallback pulls on-demand regions, and preset regions without data or whose import was
missed for a week.

**Partial pulls.** When some requests fail, the other terms are stored and the dashboard says that the region is
incomplete. The failed requests are sent again when someone opens the region 6 hours later or more.

**One scale per region.** Values from different providers, anchor terms or window lengths cannot be compared, so a
region holds only one kind. New data on another scale replaces the region only when it covers all of its active terms, or when
the stored data is more than four weeks behind. Data that ends earlier than the stored data is always refused.

**CSV import.** `POST /api/admin/trends/import` (admin, multipart) takes `file`, `region`, `anchorTerm`, `startDate`,
`endDate` and optionally `termCount`. A file holds the anchor and at most 4 tracked terms. When the answer says
`"applied": false`, the file is stored but the region still shows its previous data; `message` says why, usually because
more files of the set are needed. The incomplete current week is left out.

**On-demand regions.** `US`, `FR`, `GB`, `IT` and `IN` are pulled weekly. Any other country is pulled when a user first
selects it: the top 20 terms by US score, reused for 7 days, one new region per user per day, and not at all when the
pull would pass the on-demand limit. `regionStatus` in `GET /api/trends` reports `READY`, `FETCHING` or `UNAVAILABLE`
with the reason. Failed pulls are remembered in memory for an hour, so a restart allows an earlier retry.

## Internal and admin endpoints

| Endpoint | Access | Purpose |
| --- | --- | --- |
| `POST /internal/ingest` | `X-Internal-Secret` header | Prunes old rows, then pulls and scores the preset regions. Returns 202 at once; a second call during a run is ignored |
| `POST /internal/ingest/content` | `X-Internal-Secret` header | Pulls the secondary sources, links articles to trends and counts competitor mentions. Returns 202 at once; a second call during a run is ignored |
| `POST /api/admin/trends/import` | Admin | CSV import, see above |
| `GET /api/admin/backtest` | Admin | Prediction accuracy on the stored series |
| `GET /actuator/health` | Public | Health check |

[weekly-ingest.yml](../.github/workflows/weekly-ingest.yml) calls the first one every Monday;
[daily-content.yml](../.github/workflows/daily-content.yml) calls `/internal/ingest/content` every 4 hours, because some
feeds only list their latest few articles.

**Pruning** keeps 400 days of scores (always at least each term's newest one), 260 weeks of interest and unexpired
provider responses. Change it under `app.trends.retention`.

**Backtest** parameters:

| Parameter | Default | Meaning |
| --- | --- | --- |
| `region` | `US` | Region whose stored series are replayed |
| `horizonWeeks` | 8 | How far ahead to look |
| `minGrowth` | 0.15 | Growth over the baseline from which a term is flagged as rising |
| `minDurationWeeks` | 2 | Weeks the rise must have lasted |
| `minRise` | 0.1 | How much higher later interest must be to count as a rise |

Read `hitRate` next to `baseRate`, the share of all term-weeks that rose regardless of the flag; `lift` is one divided by
the other. Neighbouring weeks overlap, so a year of data holds much less evidence than `observations` suggests. Import a
longer CSV window for a more reliable result.

## Load test

[load/cached-reads.js](load/cached-reads.js) needs [k6](https://grafana.com/docs/k6/latest/set-up/install-k6/). It
registers a throwaway user, then reads the dashboard and the region list with 20 virtual users. It fails when the 95th
percentile is 500 ms or more, or when over 1% of requests fail.

```bash
k6 run backend/load/cached-reads.js
k6 run -e BASE_URL=https://staging.example.com -e VUS=50 backend/load/cached-reads.js
```

The region (`-e REGION=US`) must have data. No results are recorded yet: measure before quoting a number, and state the
host and the number of users with it.

## Deployment

The [Dockerfile](Dockerfile) builds a runnable image with a capped heap for small instances. CI builds it on every pull
request but does not push it.

```bash
docker build -t luxury-trend-backend backend
```

[render.yaml](../render.yaml) describes the service for Render:

1. Create a Postgres database with the `vector` extension (Neon or Supabase).
2. In Render, create a Blueprint from this repo and fill in the variables it asks for. For `serpapi` and `dataforseo`
   only the selected provider needs its credentials. Leave out optional variables you do not use: delete them after the
   first sync instead of saving them empty, because an empty value replaces the default.
3. Set `APP_CORS_ALLOWED_ORIGINS` to the frontend's URL.
4. In the GitHub repo, set the variable `BACKEND_URL` and the secret `APP_INTERNAL_SECRET` for the weekly run.

A free instance sleeps when idle, so the first request after a pause is slow.
