# AI-Powered Luxury Trend Intelligence: Requirements

An AI-powered tool that aggregates fashion and luxury signals to surface emerging trends before they go mainstream.

This is a personal project. The plan below targets free tiers: React on Vercel, a Spring Boot container on a free host, and Postgres on Neon or Supabase. Free-tier limits and API terms change often, so confirm them before committing.

## 1. Problem

Brand managers and strategists need to spot emerging trends to plan runway shows, campaigns, celebrity placements and publications. The information exists everywhere but is fragmented, and finding trends by hand is slow. By the time a trend is found, competitors are already using it.

Context:

- AI research tools are multiplying
- The volume of social and cultural data keeps growing
- Luxury brands need faster strategic decisions
- Trend cycles are getting shorter

## 2. Goals and success metrics

**Business goals**

1. Automate luxury research
2. Produce an aggregated trend report
3. Give insight into competitor brands and their strategy

**User goals**

1. Visualize emerging and declining trends
2. Generate reports from the data gathered

**Success metrics**

- Trend prediction accuracy (see section 12 for how to measure it)
- Trend report generation time

## 3. Personas

**Primary: Luxury brand strategist**

- Responsibilities: market analysis, trend forecasting, campaign planning
- Pain points: information overload, manual research, slow reporting
- Goals: faster insight generation, better trend forecasting

**Secondary: Fashion student or researcher**

- Responsibilities: industry research, brand analysis
- Pain points: scattered information sources
- Goals: understand luxury market dynamics

## 4. User stories

1. As a luxury brand strategist, I want to monitor emerging trends across multiple sources so that I can make faster strategic decisions.
2. As a strategist, I want AI-generated summaries so that I can avoid manually reading hundreds of articles.
3. As a strategist, I want competitor monitoring so that I can understand market movements.
4. As a researcher, I want historical trend analysis so that I can identify recurring patterns.

## 5. Scope

**Must have (MVP)**

- Trend dashboard
- Competitor tracking
- AI summaries
- Weekly report generation
- Trend scoring engine

**Nice to have**

- Predictive trend forecasting
- Sentiment analysis
- Personalized alerts

**Out of scope**

- Mobile application
- E-commerce features
- Social media publishing

## 6. Functional requirements

### 6.1 Trend dashboard

A central dashboard of luxury trend signals.

- Display top trends
- Visualize trend scores
- Show historical trend movement
- Attribute every trend to its sources
- Let the user pick the region the trends are shown for
- Show the date the data was last updated

Acceptance criteria:

- The user can view top trends
- The user can switch region and see the trends for that region
- The dashboard loads in under 3 seconds
- Trends update automatically

### 6.2 Competitor tracking

Monitor selected luxury brands.

- Track competitor mentions
- Display trend comparisons between brands
- Highlight unusual activity spikes

Acceptance criteria:

- The user can add competitors
- Competitor data refreshes daily

### 6.3 AI trend reports

Generate executive-ready trend summaries.

- One-click report generation
- Source-backed insights
- Export functionality (PDF)

Acceptance criteria:

- A report is generated in under 60 seconds
- The report includes citations

### 6.4 User flow

1. User logs in
2. User lands on the dashboard
3. User reviews trend signals
4. User explores trend details
5. User generates a report
6. User exports the findings

## 7. Definition of a trend

**What we track**: fashion trends, made up of five kinds of term.

| Category | Examples |
| --- | --- |
| Colors | sage green, burgundy |
| Materials | leather, linen |
| Silhouettes | wide-leg, oversized blazer |
| Products and accessories | ballet flats, shoulder bags |
| Aesthetics | quiet luxury, coquette |

**Data source**: Google Trends, using weekly consumer search-interest data. The user chooses the region in the app.

**Regions**: the United States loads by default. The United States, France, the United Kingdom, Italy and India are preset regions, pulled on the weekly schedule. Any other country is pulled on demand the first time a user selects it, then cached until the next weekly refresh (see the on-demand region policy in section 9.1).

Each tracked term has a weekly interest series. Its trend score is computed from that series: current level, growth over recent weeks, and how long the rise has lasted, so that sustained trends are separated from one-week spikes. Articles from RSS and news sources are secondary. They supply context and citations for AI summaries and reports, not trend detection.

## 8. Technical architecture

### 8.1 Stack

| Layer | Choice |
| --- | --- |
| Frontend | React, TypeScript, Vite, Tailwind CSS |
| Backend | Java 21, Spring Boot 3, REST APIs |
| Database | PostgreSQL with pgvector (Neon or Supabase free tier) |
| AI layer | OpenAI API (embeddings and chat), RAG pipeline |
| Cache | Caffeine in-memory cache (replaces Redis) |
| Scheduling | Scheduled GitHub Actions workflow calling the ingestion endpoint |
| CI/CD | GitHub Actions, plus Vercel's Git integration |
| Hosting | Vercel (frontend), Render, Koyeb or Railway (backend container) |

### 8.2 Processing pipeline

1. Maintain the list of tracked terms (colors, materials, silhouettes, products and accessories, aesthetics)
2. Fetch weekly Google Trends interest for each term in the preset regions (and on demand for other regions)
3. Store the values as returned. The official API scales them consistently across requests, so terms and requests can be compared directly. With SerpApi or CSV files, rescale using the anchor term
4. Score each term from its weekly series (level, growth, how long the rise has lasted)
5. Fetch supporting content from the secondary sources (RSS feeds, YouTube, Reddit, Wikimedia pageviews), then clean and deduplicate it
6. Link articles to trends using embeddings, for citations and summaries
7. Detect competitor spikes (rolling baseline with a z-score)
8. Store weekly interest and scores for history charts

### 8.3 AI layer

- Embeddings for linking articles to trends and for retrieval
- RAG pipeline: chunking, retrieval, and prompts that force citations
- Report generation under 60 seconds, using async jobs and cached intermediate summaries
- A small evaluation set to check hallucinations and citation accuracy
- A token cap per report to control cost

## 9. External data sources and APIs

| Source / API | Used for | Cost | Notes |
| --- | --- | --- | --- |
| OpenAI API | Embeddings, summaries, report text | Paid, prepaid credit | Cheap at portfolio scale. Gemini's free tier is an alternative. |
| RSS feeds (Vogue, Business of Fashion, WWD, Highsnobiety) | Article headlines and summaries | Free | Check each site's terms. Many feeds give only excerpts. |
| Google Trends (via SerpApi, with the official API if approved) | Primary source: weekly consumer search interest per tracked term and region | SerpApi free plan: 250 searches a month. Official API: free (confirm quota). | MVP default is SerpApi, with a manual CSV import as the fallback (sections 9.1 and 9.2). The official API is in alpha and given by application. If granted, it replaces them: its values are consistently scaled across requests, cover a rolling window of about 5 years, and support regions and sub-regions (ISO 3166-2). |
| Reddit API | Community buzz from fashion subreddits | Free for low volume | Needs OAuth credentials and approval. |
| YouTube Data API v3 | Video mentions and view counts | Free daily quota | Search calls use up the quota quickly. |
| Wikimedia Pageviews API | Brand attention over time | Free | No key. Needs a descriptive User-Agent header. |

Google Trends drives trend detection. The other sources are secondary: they supply context, citations and competitor mentions. The MVP secondary sources are RSS feeds, the YouTube Data API, the Reddit API and the Wikimedia Pageviews API. News APIs (NewsAPI, GNews) are left out for now.

TikTok and Instagram are excluded because access is heavily restricted. Scraping with Jsoup is used only where a site's terms allow it.

### 9.1 Google Trends access plan

Access to the official API is granted on a rolling basis and prioritizes verified research and projects, so approval is not guaranteed. The MVP therefore uses SerpApi's free plan as the primary provider, with the manual CSV import (section 9.2) as the fallback. The official API replaces them if access is granted. Everything sits behind one provider interface, so the active provider is a configuration choice.

- **Apply** to the official alpha with a concrete use case: weekly search interest for a defined set of fashion terms and regions.
- **Provider interface**: a `TrendsProvider` with one method (term, region, date range, returning weekly values). Implementations: a mock that returns fixture data (used to build scoring and the dashboard first), SerpApi (primary), a CSV importer for manual weekly downloads (fallback, section 9.2), DataForSEO and the official API. The active one is chosen by configuration. The fallback is used when the primary's monthly quota is used up or a call fails.
- **HTTP client**: Spring `RestClient` for every provider.
- **Caching**: store each raw JSON response in a `provider_responses` table (jsonb), keyed by provider, term set, region and date range, with a 7-day lifetime. Then normalize the values into `trend_interest`. Caching avoids repeat calls, but it does not reduce the first pull.

**Providers** (confirm current prices and limits before choosing):

| Provider | Cost | When to use |
| --- | --- | --- |
| SerpApi | Free plan: 250 searches a month, 50 an hour. Starter: $25 a month for 1,000 searches. | Primary for the MVP |
| DataForSEO | Pay as you go, billed per task of up to 5 keywords. Minimum deposit listed as $50. | Upgrade path if the free tier is not enough, for example to pull all preset regions on a schedule |
| Bright Data SERP API | Advertises a free tier of 5K requests a month | Alternative. Check whether the free tier is recurring or a trial. |

**Scaling**: web-based providers return at most 5 terms per request and scale values from 0 to 100 within that request. Every request therefore includes a shared anchor term, which leaves 4 tracked terms per request. Store the full returned series each week and rescale values with the anchor so growth rates stay consistent. The official API scales values consistently across requests and needs no anchor.

**Request budget** (requests per region per week = terms ÷ 4):

| Setup | Terms | Regions pulled weekly | Requests per week | Requests per month |
| --- | --- | --- | --- | --- |
| Reduced MVP | 60 | United States | 15 | about 65 |
| Full plan | 120 | US, France, UK, Italy, India | 150 | about 650 |

The reduced MVP fits SerpApi's free plan (250 searches a month) and leaves about 185 requests a month for on-demand regions. The full plan needs a paid plan or another provider.

**On-demand region policy**

- Fetch only the top 20 terms by US score for an on-demand region (about 5 requests). The UI says "showing top 20 terms for this region".
- Run the fetch as an async job. The page shows "fetching this region" and polls for the result.
- Keep a monthly counter of provider requests (the `provider_usage` table). When it nears the plan limit, stop on-demand fetches and show that the region is unavailable right now.
- Cache each region's result for 7 days, so a second user choosing the same region costs nothing.
- Limit each user to one new region per day.
- Respect the provider's hourly limit (50 searches an hour on the free plan) by queueing requests.
- Compare terms within a region only. Values are scaled within each region, so scores are not comparable across regions.

**Check before building**: run one SerpApi request (anchor term plus 4 terms, US, a multi-year range) and confirm that it returns weekly points, accepts a region parameter, allows 5 terms per request, and that values rescale cleanly with the anchor. If any of these fails, the request counts above change.

Third-party scrapers sit in a gray area with Google's terms. That is acceptable for a personal project, but label the data "Source: Google Trends" and do not present it as an official Google feed.

### 9.2 Manual CSV import (fallback)

The weekly Google Trends data can be downloaded by hand from the Trends website as CSV files and imported. It is the fallback when the SerpApi quota is used up or its terms change, and the source for the historical backfill and a stable demo dataset. It runs as a `CsvTrendsProvider` behind the same `TrendsProvider` interface, so switching providers is a configuration change.

- **Scope**: the United States only, about 60 terms. With an anchor term in every file (4 tracked terms per file), that is about 15 downloads a week. Only regions with manual downloads have data, so on-demand regions need an automated provider.
- **Replace, don't append**: each download is scaled from 0 to 100 within that file. Every week, re-download the same window with the same terms and anchor, and replace that region's series. Never add only the newest week to older data.
- **Import endpoint**: an admin-only `POST /api/admin/trends/import` takes the CSV plus the region, anchor term and date range. It validates the file, stores the raw file in `provider_responses`, rescales values using the anchor term, and writes to `trend_interest`.
- **Parsing**: the exported file has a short header block before the data, and very low values may appear as text such as "<1" instead of numbers. Check a real export before writing the parser, and document how those values are treated (for example, as 0.5).
- **Validation**: reject a file if its region, anchor term, date range or term count differs from what was declared, or if the anchor term is missing.
- **Freshness**: the dashboard shows the date the data was last updated.

Weekly checklist, kept the same every time:

1. Use the same search type and category for every download
2. Use the same region and date range, one that returns weekly points (confirm which range does on the website)
3. Include the same anchor term in every file, with at most 4 tracked terms per file
4. Download and import on the same weekday
5. Check the import result for rejected files before regenerating reports

## 10. Backend requirements

- **Dependencies**: Spring Web, Spring Security (JWT, roles USER and ADMIN), Spring Data JPA, Flyway, Validation, Cache (Caffeine), Actuator, springdoc-openapi, OpenPDF, Jsoup, an RSS parser such as Rome
- **AI integration**: Spring AI or a plain HTTP client for OpenAI, with prompts that force citations
- **External APIs**: Spring `RestClient` for all external APIs, each behind a provider interface so sources can be swapped (see section 9.1)
- **Async work**: `@Async` or a small job table for ingestion and report generation. A report request returns immediately and the client polls for the result.
- **Protection**: rate limiting (Bucket4j) on report generation, CORS limited to the Vercel domain, a secret header on internal endpoints
- **Config**: secrets and the database URL as environment variables, never in the repo
- **Tests**: JUnit and Testcontainers for Postgres, plus one load test (k6) before any performance number is quoted
- **Packaging**: a multi-stage Dockerfile with a capped JVM heap, since free instances have little memory

## 11. Frontend requirements

- **Libraries**: React Router, TanStack Query for data fetching and caching, Recharts for charts
- **Pages**:
  - Login and register
  - Dashboard: top trends, score chart, sources
  - Trend detail: score history, linked articles
  - Competitors: add, remove, compare, spike highlights
  - Reports: generate, status, view, export
- **Auth**: keep the JWT in memory or an httpOnly cookie, use a route guard, and send the token on each API call
- **Config**: the API base URL as an environment variable set in Vercel
- **States**: loading, empty and error states on every page, because a sleeping free backend can be slow to wake
- **Tests**: Vitest and React Testing Library for key components

## 12. Data model

| Table | Key columns |
| --- | --- |
| users | id, email, password_hash, role, default_region, created_at |
| sources | id, name, type (rss or api), url, credibility_weight |
| articles | id, source_id, url, title, content, published_at, embedding (vector) |
| trends | id, label, category (color, material, silhouette, product, aesthetic), first_seen_at, status |
| trend_interest | trend_id, week_start, region (ISO 3166-2 code), interest |
| provider_responses | id, provider, request_key, region, payload (jsonb), fetched_at, expires_at |
| provider_usage | provider, month, request_count |
| trend_articles | trend_id, article_id, relevance |
| trend_scores | trend_id, scored_at, score, components (jsonb) |
| competitors | id, user_id, brand_name, aliases |
| competitor_activity | competitor_id, date, mention_count, z_score |
| reports | id, user_id, status, content, citations (jsonb), created_at |

Notes:

- Store cleaned article text, not full HTML. Free database tiers cap storage, so prune old rows.
- Manage the schema with Flyway migrations kept in the repo.

**Measuring prediction accuracy**: backtest by checking whether terms the system flagged as rising in the past later reached higher search interest or appeared in mainstream coverage, and record the hit rate. The official Google Trends API covers a rolling window of about 5 years, which limits how far back a backtest can go.

## 13. REST API

The backend exposes JSON endpoints under `/api`. Lists are paginated (`page`, `size`), trend endpoints take a `region` query parameter (ISO 3166-2 code), errors use one format, and OpenAPI docs are generated by springdoc.

| Method | Endpoint | Purpose | Auth |
| --- | --- | --- | --- |
| POST | /api/auth/register | Create an account | Public |
| POST | /api/auth/login | Return a JWT | Public |
| GET | /api/trends | Top trends, filter by window, category and region | User |
| GET | /api/regions | Regions available for selection | User |
| GET | /api/trends/{id} | Trend detail with sources | User |
| GET | /api/trends/{id}/history | Score over time | User |
| GET | /api/competitors | List tracked brands | User |
| POST | /api/competitors | Add a brand | User |
| DELETE | /api/competitors/{id} | Remove a brand | User |
| GET | /api/competitors/{id}/activity | Mentions and spikes over time | User |
| GET | /api/competitors/compare | Compare brands (ids as query parameter) | User |
| POST | /api/reports | Start report generation, return its id | User |
| GET | /api/reports/{id} | Status and content | User |
| GET | /api/reports/{id}/export | Download as PDF | User |
| POST | /api/admin/trends/import | Upload a Google Trends CSV with region, anchor term and date range | Admin |
| POST | /internal/ingest | Run ingestion and scoring (called by GitHub Actions) | Secret header |
| GET | /actuator/health | Health check for the host | Public |

## 14. Non-functional requirements

| Area | Target | Note |
| --- | --- | --- |
| API response | Under 500 ms | For cached reads |
| Dashboard load | Under 3 seconds | |
| Report generation | Under 60 seconds | Async job |
| Availability | 99% uptime | Design target. Free hosts sleep when idle, so do not claim this on the resume. |
| Scale | 10,000+ users | Design target (stateless services, horizontal scaling). Only claim what has been load tested. |
| Security | Authentication, role-based access, HTTPS only | Secrets in environment variables |

## 15. Hosting and deployment

| Need | Choice |
| --- | --- |
| Frontend | Vercel, deployed from the Git repo on each push |
| Backend | Docker container on Render, Koyeb or Railway |
| Database | Neon or Supabase free tier |
| Cache | Caffeine in-memory |
| Report exports | Generated on request, or stored in Supabase Storage or Cloudflare R2 |
| Scheduler | Scheduled GitHub Actions workflow |
| CI/CD | GitHub Actions for tests and the Docker build |
| Secrets and logs | Host environment variables and built-in logs |

Vercel cannot run a long-lived Spring Boot server, so the backend needs its own host. Free backend instances sleep when idle, which makes the first request slow. If the repo is on GitLab, Vercel still works, but GitHub Actions is replaced by GitLab CI with scheduled pipelines.

## 16. Risks and mitigations

| Risk | Mitigation |
| --- | --- |
| AI hallucinations | Citation-backed generation, evaluation set |
| Poor source quality | Curated source list with credibility weights |
| API rate limits | Caching and scheduled, batched ingestion |
| Trend noise | Weighted scoring model that discounts one-week spikes |
| Google Trends API is in alpha, with access by application | Apply early, use SerpApi as the primary provider with CSV as the fallback, build behind the `TrendsProvider` interface, cache raw responses |
| SerpApi free quota (250 searches a month) is used up | Request counter, top-20 on-demand fetches, 7-day cache, per-user region limit, CSV fallback, DataForSEO as the upgrade path |
| Manual weekly CSV import is missed or done inconsistently | Weekly checklist, import validation, a "data last updated" date on the dashboard |
| Free-tier limits and cold starts | Loading states, small payloads, pruning old data |
| LLM cost | Token cap per report, cheap embedding model |

## 17. Milestones

**Phase 1: Foundation**

- Complete requirements
- Design architecture
- Define data sources
- Test SerpApi's Google Trends engine with one request (weekly points, region parameter, terms per request)

**Phase 2: MVP**

1. Build the `TrendsProvider` interface with a mock, SerpApi and a CSV importer, then ingest Google Trends and the four secondary sources (RSS, YouTube, Reddit, Wikimedia) into Postgres
2. Build the scoring engine and a basic dashboard
3. Add embeddings and RAG summaries
4. Add competitor tracking and weekly reports

**Phase 3: Launch**

- Testing and performance optimization
- Deploy: frontend to Vercel, backend container to Render or Koyeb, database on Neon or Supabase
- Launch

## 18. Open questions

- Which terms are tracked at launch, and who curates the list for each category?
- Has the Google Trends API alpha application been approved? If so, it replaces SerpApi as the primary provider.
- Does SerpApi's Google Trends engine return weekly points, accept a region parameter and allow 5 terms per request? Test with one request before building.
- At what point is a paid provider (DataForSEO or a SerpApi paid plan) worth adding?
- Which specific RSS feeds are included at launch, and which subreddits and YouTube channels or search terms are monitored?
- Does competitor tracking use brand search interest from Google Trends, news mentions, or both?
- Which backend host is chosen (Render, Koyeb or Railway)?
