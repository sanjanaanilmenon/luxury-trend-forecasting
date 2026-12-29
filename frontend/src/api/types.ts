// API types, hand-written to mirror the backend DTOs (AuthDtos, TrendDtos, ReportDtos, RegionService.Region,
// PageResponse).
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
