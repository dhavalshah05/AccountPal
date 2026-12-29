import { useState } from "react"
import { ArrowLeft, CalendarDays, LoaderCircle, ReceiptText, RefreshCw, WifiOff, X } from "lucide-react"
import {
  WebLedgerContent, type AccountLedgerStore, type WebLedgerDateGroup, type WebLedgerError,
} from "./kotlin"
import { useScreenState } from "./useScreenState"
import { DateRangeDialog } from "./DateRangeDialog"
import { LedgerSummary } from "./LedgerSummary"
import { formatAmount, formatDate, formatRange } from "./transactionFormat"
import "./accountLedger.css"

const errors: Record<WebLedgerError["name"], string> = {
  NETWORK_UNAVAILABLE: "No network connection. Check your connection and try again.",
  TIMEOUT: "The request timed out. Try again.",
  UNAUTHORIZED: "Sign in again to see this ledger.",
  SERVER_ERROR: "The server is unavailable. Try again later.",
  UNKNOWN: "Couldn’t read this ledger. Please try again.",
  INVALID_DATE_RANGE: "The start date must be on or before the end date.",
  ACCOUNT_UNAVAILABLE: "This account is unavailable. Return to the list and choose an account.",
}

function LedgerDay({ group }: { group: WebLedgerDateGroup }) {
  const count = group.entries.length
  return (
    <section className="ledger-day">
      <h3 className="line">
        <time dateTime={group.date}>{formatDate(group.date)}</time>
        <span>{count === 1 ? "1 entry" : count + " entries"}</span>
      </h3>
      <ul>
        {group.entries.map(entry => (
          <li key={entry.id}>
            <div>
              <strong>{entry.otherAccount}</strong>
              {entry.description && <p>{entry.description}</p>}
            </div>
            <div className="postings">
              {entry.debit && <div>{formatAmount(entry.debit)} <span className="debit">Debit</span></div>}
              {entry.credit && <div>{formatAmount(entry.credit)} <span className="credit">Credit</span></div>}
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}

export default function AccountLedgerPage({ store }: { store: AccountLedgerStore }) {
  const state = useScreenState(store)
  const { content, canFilterTotals } = state
  const { actions } = store
  const [choosingDates, setChoosingDates] = useState(false)
  const loaded = content instanceof WebLedgerContent.Loaded ? content : null
  const busy = content === WebLedgerContent.Loading || loaded?.isRefreshing
  const origin = canFilterTotals ? "Accounts" : "Balances"

  return (
    <main className="wrap ledger">
      <a className="ledger-back" href={"#" + origin.toLowerCase()}><ArrowLeft size={16} />Back to {origin}</a>
      <section className="hero">
        <div className="ledger-title">
          <h1>{state.accountName}</h1>
          {loaded && <span className={loaded.account.enabled ? "badge active" : "badge"}>
            {loaded.account.enabled ? "Active account" : "Disabled account"}
          </span>}
        </div>
        <div className="ledger-period">
          <div>
            <strong>{formatRange(state)}</strong>
            {canFilterTotals && <p>Dates apply to totals only. History shows all entries.</p>}
          </div>
          {canFilterTotals && <button className="secondary" aria-haspopup="dialog" onClick={() => setChoosingDates(true)}>
            <CalendarDays size={16} />Filter totals
          </button>}
        </div>
        {loaded && <LedgerSummary summary={loaded.summary} />}
      </section>
      <section className="panel" aria-label="Transaction history" aria-busy={busy}>
        <div className="toolbar">
          <h2>Transaction history</h2>
          <button className="secondary refresh" disabled={busy} aria-label="Refresh ledger" onClick={() => actions.refresh()}>
            <RefreshCw size={16} className={busy ? "spin" : ""} /><span>Refresh</span>
          </button>
        </div>
        {loaded?.refreshError && <div className="warning" role="alert">
          <span>{errors[loaded.refreshError.name]}</span>
          <button onClick={() => actions.retry()}>Retry</button>
          <button aria-label="Dismiss" className="icon" onClick={() => actions.dismissRefreshError()}><X size={16} /></button>
        </div>}
        {content === WebLedgerContent.Loading &&
          <div className="message" role="status"><LoaderCircle className="spin" />Loading ledger…</div>}
        {content instanceof WebLedgerContent.Error && <div className="message" role="alert">
          <WifiOff /><h2>Couldn’t load ledger</h2><p>{errors[content.error.name]}</p>
          <button className="secondary" onClick={() => actions.retry()}>Try again</button>
        </div>}
        {loaded && loaded.groups.length === 0 && <div className="message" role="status">
          <ReceiptText /><h2>{canFilterTotals ? "No transactions for this account yet" : "No transactions in this period"}</h2>
        </div>}
        {loaded?.groups.map(group => <LedgerDay key={group.date} group={group} />)}
      </section>
      {choosingDates && <DateRangeDialog start={state.start} end={state.end}
        apply={(start, end) => actions.applyTotalsRange(start, end)}
        clear={() => actions.clearTotalsRange()} close={() => setChoosingDates(false)} />}
    </main>
  )
}
