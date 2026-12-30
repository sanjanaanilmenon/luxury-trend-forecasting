import { Link, useParams, useSearchParams } from 'react-router-dom'

import { useTrendDetail, useTrendHistory } from '../api/trends'
import type { ArticleRef, TrendHistory } from '../api/types'
import { InterestChart } from '../components/InterestChart'
import { QueryState } from '../components/QueryState'
import { ScoreBreakdown } from '../components/ScoreBreakdown'
import { ScoreHistory } from '../components/ScoreHistory'
import { formatCategory } from '../lib/format'

export default function TrendDetailPage() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const region = (params.get('region') || 'US').toUpperCase()
  const trendId = Number(id)

  const detail = useTrendDetail(trendId, region)
  const history = useTrendHistory(trendId, region)

  return (
    <div className="space-y-6">
      <Link to={`/?region=${region}`} className="text-sm text-stone-500 hover:text-stone-900">
        ← Back to top trends
      </Link>

      <QueryState query={detail}>
        {(trend) => (
          <>
            <header>
              <h1 className="font-serif text-3xl capitalize">{trend.label}</h1>
              <p className="mt-1 text-sm text-stone-500">
                {formatCategory(trend.category)} · {trend.region}
                {trend.status === 'ARCHIVED' && ' · archived (no longer updated)'}
              </p>
            </header>

            <div className="grid items-start gap-6 lg:grid-cols-3">
              <div className="min-w-0 lg:col-span-2">
                <QueryState query={history}>{(h) => <History history={h} />}</QueryState>
              </div>

              {trend.latestScore ? (
                <ScoreBreakdown score={trend.latestScore} />
              ) : (
                <section className="rounded-lg bg-white p-5 text-sm text-stone-500 shadow-sm">
                  Not scored in this region yet. A term needs at least 8 weeks of data to be scored.
                </section>
              )}
            </div>

            <Articles articles={trend.articles} />
          </>
        )}
      </QueryState>
    </div>
  )
}

function History({ history }: { history: TrendHistory }) {
  return (
    <div className="space-y-6">
      <section aria-labelledby="interest-heading" className="rounded-lg bg-white p-5 shadow-sm">
        <h2 id="interest-heading" className="font-serif text-lg">
          Weekly search interest
        </h2>
        {history.interest.length === 0 ? (
          <p className="py-8 text-center text-stone-500">No search interest data for this region yet.</p>
        ) : (
          <InterestChart points={history.interest} />
        )}
        <p className="mt-2 text-xs text-stone-500">
          Source: Google Trends. Values and scores are not comparable across regions.
        </p>
      </section>

      <section aria-labelledby="score-history-heading" className="rounded-lg bg-white p-5 shadow-sm">
        <h2 id="score-history-heading" className="font-serif text-lg">
          Score history
        </h2>
        <ScoreHistory scores={history.scores} />
      </section>
    </div>
  )
}

function Articles({ articles }: { articles: ArticleRef[] }) {
  return (
    <section aria-labelledby="articles-heading" className="rounded-lg bg-white p-5 shadow-sm">
      <h2 id="articles-heading" className="font-serif text-lg">
        Supporting articles
      </h2>
      {articles.length === 0 ? (
        <p className="mt-2 text-sm text-stone-500">
          No linked articles yet. They appear once news sources are connected.
        </p>
      ) : (
        <ul className="mt-3 divide-y divide-stone-100">
          {articles.map((a) => (
            <li key={a.id} className="py-2">
              <a href={a.url} target="_blank" rel="noreferrer noopener" className="hover:underline">
                {a.title}
              </a>
              <p className="text-xs text-stone-500">
                {a.sourceName}
                {a.publishedAt && ` · ${new Date(a.publishedAt).toLocaleDateString()}`}
              </p>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
