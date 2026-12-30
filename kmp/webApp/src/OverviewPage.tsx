import { useEffect, useState, type ReactNode } from "react"
import { ChevronRight, RefreshCw, X } from "lucide-react"
import {
  WebFinancialMetric, WebOverviewContent, type MetricBreakdownStore, type OverviewStore, type WebReportPeriod,
} from "./kotlin"
import { useScreenState } from "./useScreenState"
import { AccountTile } from "./AccountTile"
import { ReportPeriodSelector } from "./ReportPeriodSelector"
import { ledgerLink } from "./ledgerNavigation"
import { metrics, reportLink } from "./overviewNavigation"
import { formatDate, formatRange, signedAmount } from "./transactionFormat"
import { ReportError, ReportLoading, reportErrors } from "./ReportStatus"
import { MetricBreakdownPage } from "./MetricBreakdownPage"
import "./overview.css"

function Summary({ report, period }: { report: WebOverviewContent.Loaded, period: WebReportPeriod }) {
  function metricRow(metric: WebFinancialMetric, value: string) {
    return (
      <a className="metric-row" href={reportLink(period, metric)}>
        <span>{metrics[metric.name].label}</span>
        <strong>{signedAmount(value)}</strong>
        <ChevronRight size={17} />
      </a>
    )
  }

  return (
    <>
      <div className="report-cards">
        <section className="activity-card" aria-label="Activity">
          <p>{formatRange(period)}</p>
          <h2>Savings</h2>
          <strong className="report-total">{signedAmount(report.savings)}</strong>
          {metricRow(WebFinancialMetric.INCOME, report.income)}
          {metricRow(WebFinancialMetric.EXPENSES, report.expenses)}
        </section>
        <section className="position-card" aria-label="Financial position">
          <h2>Financial position</h2>
          <p>{period.end ? "As of " + formatDate(period.end) : "All dates"}</p>
          {metricRow(WebFinancialMetric.ASSETS, report.assets)}
          {metricRow(WebFinancialMetric.LIABILITIES, report.liabilities)}
          {metricRow(WebFinancialMetric.NET_WORTH, report.netWorth)}
        </section>
      </div>
      <section className="panel report-list" aria-label="Expenses by account">
        <div className="report-heading">
          <h2>Expenses by account</h2><p>{formatRange(period)}</p>
        </div>
        {report.expensesByAccount.length === 0 && <p className="report-empty">No expense accounts yet.</p>}
        {report.expensesByAccount.map(row =>
          <a className="report-row" key={row.id} href={ledgerLink(row.name, period, reportLink(period))}>
            <AccountTile name={row.name} />
            <span>{row.name}</span>
            <strong>{signedAmount(row.amount)}</strong>
            <ChevronRight size={17} />
          </a>
        )}
      </section>
    </>
  )
}

type Props = { store: OverviewStore, metric?: WebFinancialMetric, children?: ReactNode }

export default function OverviewPage({ store, metric, children }: Props) {
  const { actions } = store
  const { period, content } = useScreenState(store)
  const loaded = content instanceof WebOverviewContent.Loaded ? content : null
  const busy = content === WebOverviewContent.Loading || loaded?.isRefreshing
  const [breakdown, setBreakdown] = useState<{
    source: WebOverviewContent.Loaded
    store: MetricBreakdownStore
  }>()

  useEffect(() => {
    if (metric || children) return
    const update = () => actions.onVisible()
    update()
    window.addEventListener("focus", update)
    return () => window.removeEventListener("focus", update)
  }, [actions, metric, children])

  useEffect(() => {
    if (metric || children || !loaded || location.hash.split("?")[0] !== "#overview") return
    const link = reportLink(period)
    if (location.hash !== link) history.replaceState(history.state, "", link)
  }, [metric, children, loaded, period])

  useEffect(() => {
    if (!metric || !loaded || loaded.isRefreshing) {
      setBreakdown(undefined)
      return
    }
    const instance = actions.createMetricBreakdownStore(metric)
    if (instance) setBreakdown({ source: loaded, store: instance })
    return () => instance?.close()
  }, [actions, metric, loaded])

  if (children) return children
  if (metric) {
    if (content instanceof WebOverviewContent.Error) {
      return <main className="wrap breakdown">
        <a className="report-back" href="#overview">Back to Overview</a>
        <ReportError error={content.error} retry={() => actions.retry()} />
      </main>
    }
    if (!breakdown || breakdown.source !== loaded || breakdown.store.getSnapshot().metric !== metric) {
      return <ReportLoading />
    }
    return <MetricBreakdownPage store={breakdown.store} period={period} refreshOverview={() => {
      location.hash = "#overview"
      actions.refresh()
    }} />
  }

  return (
    <main className="wrap overview" aria-busy={busy}>
      <div className="overview-heading">
        <h1>Overview</h1>
        <ReportPeriodSelector period={period} actions={actions} />
        <button className="secondary refresh" disabled={busy} aria-label="Refresh overview" onClick={() => actions.refresh()}>
          <RefreshCw className={busy ? "spin" : ""} size={16} /><span>Refresh</span>
        </button>
      </div>
      {loaded?.refreshError && <div className="warning" role="alert">
        <span>{reportErrors[loaded.refreshError.name]}</span>
        <button onClick={() => actions.retry()}>Retry</button>
        <button aria-label="Dismiss" className="icon" onClick={() => actions.dismissRefreshError()}><X size={16} /></button>
      </div>}
      {content === WebOverviewContent.Loading && <ReportLoading />}
      {content instanceof WebOverviewContent.Error && <ReportError error={content.error} retry={() => actions.retry()} />}
      {loaded && <Summary report={loaded} period={period} />}
    </main>
  )
}
