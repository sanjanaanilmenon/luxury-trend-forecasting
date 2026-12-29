// API types, hand-written to mirror the backend DTOs (AuthDtos, TrendDtos, ReportDtos, CompetitorDtos,
// RegionService.Region, PageResponse).
// TODO: run `npm run gen:api` with the backend up to produce src/api/schema.d.ts from springdoc's OpenAPI spec,
// then re-export from there so the types cannot drift from the Java records.

export type TrendCategory = 'COLOR' | 'MATERIAL' | 'SILHOUETTE' | 'PRODUCT' | 'AESTHETIC'

export type TrendStatus = 'ACTIVE' | 'ARCHIVED'

export interface RegisterRequest {
  email: string
  password: string
  defaultRegion?: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface TokenResponse {
  accessToken: string
  tokenType: string
  expiresInSeconds: number
}

export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface Region {
  code: string
  name: string
  preset: boolean
  hasData: boolean
}

export interface Country {
  code: string
  name: string
}

/** FETCHING: an on-demand pull is running. UNAVAILABLE: it cannot be pulled right now, for example no quota left. */
export type RegionState = 'READY' | 'FETCHING' | 'UNAVAILABLE'

export interface RegionStatus {
  state: RegionState
  message: string | null
  /** Set when only the top terms are tracked in the region. */
  termLimit: number | null
}

/** A dashboard row; score is null until the term has been scored in the region. */
export interface TrendSummary {
  id: number
  label: string
  category: TrendCategory
  score: number | null
  scoredAt: string | null
}

export interface TrendsResponse {
  region: string
  dataLastUpdated: string | null
  source: string
  trends: PageResponse<TrendSummary>
  /** Optional so the dashboard still works against a backend that does not send it. */
  regionStatus?: RegionStatus | null
}

export interface ScoreView {
  score: number
  components: Record<string, number>
  scoredAt: string
}

export interface ArticleRef {
  id: number
  title: string
  url: string
  sourceName: string
  publishedAt: string | null
  relevance: number
}

export interface TrendDetail {
  id: number
  label: string
  category: TrendCategory
  status: TrendStatus
  firstSeenAt: string
  region: string
  latestScore: ScoreView | null
  articles: ArticleRef[]
}

export interface InterestPoint {
  weekStart: string
  interest: number
}

export interface ScorePoint {
  scoredAt: string
  score: number
}

export interface TrendHistory {
  trendId: number
  region: string
  interest: InterestPoint[]
  scores: ScorePoint[]
}

export type ReportStatus = 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED'

export interface ReportCreated {
  id: number
  status: ReportStatus
}

export interface Citation {
  index: number
  articleId: number
  title: string
  url: string
}

/** content and citations are null until the report completes; error is set only when it fails. */
export interface ReportResponse {
  id: number
  status: ReportStatus
  region: string
  content: string | null
  citations: Citation[] | null
  error: string | null
  createdAt: string
  completedAt: string | null
}

export interface CreateCompetitorRequest {
  brandName: string
  aliases: string[]
}

export interface Competitor {
  id: number
  brandName: string
  aliases: string[]
}

/** One day of mentions; zScore is null until there is enough history to judge whether the day is unusual. */
export interface ActivityPoint {
  date: string
  mentionCount: number
  zScore: number | null
  spike: boolean
}

export interface CompetitorActivity {
  id: number
  brandName: string
  activity: ActivityPoint[]
}
