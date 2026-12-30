import { ArrowLeft, ChevronRight } from "lucide-react"
import {
  WebAccountType, WebBreakdownContent, WebFinancialMetric, type MetricBreakdownStore, type WebReportPeriod,
} from "./kotlin"
import { useScreenState } from "./useScreenState"
import { AccountTile } from "./AccountTile"
import { ledgerLink } from "./ledgerNavigation"
import { metrics, reportLink } from "./overviewNavigation"
import { formatDate, formatRange, signedAmount } from "./transactionFormat"
import { ReportError, ReportLoading } from "./ReportStatus"

function sectionTitle(type: WebAccountType) {
  switch (type) {
    case WebAccountType.INCOME: return "Income by account"
    case WebAccountType.EXPENSE: return "Expenses by account"
    case WebAccountType.ASSET: return "Assets"
    case WebAccountType.LIABILITY: return "Liabilities"
  }
}

type Props = { store: MetricBreakdownStore, period: WebReportPeriod, refreshOverview: () => void }

export function MetricBreakdownPage({ store, period, refreshOverview }: Props) {
  const state = useScreenState(store)
  const { content, metric, isActivity } = state
  const info = metrics[metric.name]
  const asOf = state.end ? "As of " + formatDate(state.end) : "All dates"
  const loaded = content instanceof WebBreakdownContent.Loaded ? content : null
  const netWorth = metric === WebFinancialMetric.NET_WORTH
  const liabilities = netWorth && loaded ? loaded.sections[1].total : null

  return (
    <main className="wrap breakdown">
      <a className="report-back" href="#overview"><ArrowLeft size={16} />Back to Overview</a>
      <section className="hero">
        <p>{isActivity ? formatRange(state) : asOf}</p>
        <h1>{info.label}</h1>
        <strong className="report-total">{signedAmount(state.total)}</strong>
        <p>{info.explanation}</p>
        {liabilities && loaded && <strong className="equation">
          {signedAmount(loaded.sections[0].total)} − {liabilities.startsWith("-")
            ? "(" + signedAmount(liabilities) + ")" : signedAmount(liabilities)}
        </strong>}
      </section>

      {content === WebBreakdownContent.Loading && <ReportLoading />}
      {content instanceof WebBreakdownContent.Error && <ReportError error={content.error} retry={() => store.actions.retry()} />}
      {content === WebBreakdownContent.SummaryMismatch && <div role="alert" className="panel message">
        <h2>These accounts no longer match the Overview total.</h2>
        <button className="primary" onClick={refreshOverview}>Refresh Overview</button>
      </div>}
      {loaded?.sections.map(section =>
        <section key={section.accountType.name} className="panel report-list" aria-label={sectionTitle(section.accountType)}>
          <div className="report-heading line">
            <h2>{sectionTitle(section.accountType)}</h2>
            {netWorth && <strong>{signedAmount(section.total)}</strong>}
          </div>
          {section.accounts.length === 0 && <p className="report-empty">
            {isActivity ? "No entries in this period." : "No accounts in this group."}
          </p>}
          {section.accounts.map(row =>
            <a key={row.id} className="report-row" href={ledgerLink(row.name, state, reportLink(period, metric))}>
              <AccountTile name={row.name} />
              <div>{row.name}
                {row.debit && row.credit && <p>{metric === WebFinancialMetric.INCOME
                  ? signedAmount(row.credit) + " credited − " + signedAmount(row.debit) + " debited"
                  : signedAmount(row.debit) + " debited − " + signedAmount(row.credit) + " credited"}</p>}
              </div>
              <strong>{signedAmount(row.amount)}</strong>
              <ChevronRight size={17} />
            </a>
          )}
        </section>
      )}
    </main>
  )
}
