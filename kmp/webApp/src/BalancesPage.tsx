import { useEffect, useState } from "react"
import { LoaderCircle, Plus, RefreshCw, Scale, WalletCards, WifiOff, X } from "lucide-react"
import {
  WebBalanceSide, WebBalanceSortOrder, WebBalancesContent, WebBalancesEmptyReason,
  type BalancesStore, type WebBalanceCounts, type WebCommonError,
} from "./kotlin"
import { useScreenState } from "./useScreenState"
import { ledgerLink } from "./ledgerNavigation"
import { AccountTile } from "./AccountTile"
import { CreateAccountDialog } from "./CreateAccountDialog"
import { ReportPeriodSelector } from "./ReportPeriodSelector"
import "./balances.css"

const errors: Record<WebCommonError["name"], string> = {
  NETWORK_UNAVAILABLE: "No network connection. Check your connection and try again.",
  TIMEOUT: "The request timed out. Try again.",
  UNAUTHORIZED: "Sign in again to see your balances.",
  SERVER_ERROR: "The server is unavailable. Try again later.",
  UNKNOWN: "Couldn’t read balances. Please try again.",
}

const emptyLabels: Record<WebBalancesEmptyReason["name"], string> = {
  NO_ACCOUNTS: "No accounts yet",
  NO_CREDIT_ACCOUNTS: "No credit accounts",
  NO_DEBIT_ACCOUNTS: "No debit accounts",
  NO_SETTLED_ACCOUNTS: "No settled accounts",
}

const sortLabels: Record<WebBalanceSortOrder["name"], string> = {
  NAME_ASC: "Name A–Z",
  NAME_DESC: "Name Z–A",
  HIGHEST_BALANCE: "Highest balance",
  LOWEST_BALANCE: "Lowest balance",
}

function BalanceFilters({ counts, selected, onSelect }: {
  counts: WebBalanceCounts
  selected: WebBalanceSide
  onSelect: (side: WebBalanceSide) => void
}) {
  const sides = [
    { side: WebBalanceSide.CREDIT, label: "Credit", count: counts.credit },
    { side: WebBalanceSide.DEBIT, label: "Debit", count: counts.debit },
  ]
  return (
    <div className="filters" role="group" aria-label="Filter balances">
      {sides.map(({ side, label, count }) =>
        <button key={side.name} aria-pressed={selected === side} onClick={() => onSelect(side)}>
          {label} <span>{count}</span>
        </button>
      )}
    </div>
  )
}

export default function BalancesPage({ store }: { store: BalancesStore }) {
  const { content, selectedSide, showZeroBalances, sortOrder, period } = useScreenState(store)
  const { actions } = store
  const [adding, setAdding] = useState(false)
  const loaded = content instanceof WebBalancesContent.Loaded ? content : null
  const busy = content === WebBalancesContent.Loading || loaded?.isRefreshing

  useEffect(() => {
    const updateToday = () => actions.onVisible()
    updateToday()
    window.addEventListener("focus", updateToday)
    return () => window.removeEventListener("focus", updateToday)
  }, [actions])

  return (
    <main className="wrap balances">
      <section className="hero">
        <div>
          <h1>Account balances</h1>
          <p>{period.balanceCaption}</p>
        </div>
        <ReportPeriodSelector period={period} actions={actions} />
      </section>
      <section className="panel" aria-label="Balances" aria-busy={busy}>
        <div className="toolbar">
          {loaded && <BalanceFilters counts={loaded.counts} selected={selectedSide}
            onSelect={side => actions.onSideSelected(side)} />}
          {loaded && loaded.emptyReason !== WebBalancesEmptyReason.NO_ACCOUNTS && (
            <label className="balance-zeros">
              <input type="checkbox" checked={showZeroBalances}
                onChange={event => actions.setShowZeroBalances(event.target.checked)} />
              Show zero balances ({loaded.counts.settled})
            </label>
          )}
          <label className="balance-sort">Sort by
            <select value={sortOrder.name} disabled={!loaded}
              onChange={event => actions.onSortOrderChanged(WebBalanceSortOrder.valueOf(event.target.value))}>
              {WebBalanceSortOrder.values().map(order =>
                <option key={order.name} value={order.name}>{sortLabels[order.name]}</option>)}
            </select>
          </label>
          <button className="secondary refresh" disabled={busy} aria-label="Refresh balances"
            onClick={() => actions.refresh()}>
            <RefreshCw size={16} className={busy ? "spin" : ""} /><span>Refresh</span>
          </button>
        </div>
        {loaded?.refreshError && (
          <div className="warning" role="alert">
            <span>{errors[loaded.refreshError.name]}</span>
            <button onClick={() => actions.retry()}>Retry</button>
            <button aria-label="Dismiss" className="icon" onClick={() => actions.dismissRefreshError()}><X size={16} /></button>
          </div>
        )}
        {content === WebBalancesContent.Loading && (
          <div className="message" role="status"><LoaderCircle className="spin" />Loading balances…</div>
        )}
        {content instanceof WebBalancesContent.Error && (
          <div className="message" role="alert">
            <WifiOff /><h2>Couldn’t load balances</h2><p>{errors[content.error.name]}</p>
            <button className="secondary" onClick={() => actions.retry()}>Try again</button>
          </div>
        )}
        {loaded?.emptyReason && (
          <div className="message" role="status">
            {loaded.emptyReason === WebBalancesEmptyReason.NO_ACCOUNTS ? <WalletCards /> : <Scale />}
            <h2>{emptyLabels[loaded.emptyReason.name]}</h2>
            {loaded.emptyReason === WebBalancesEmptyReason.NO_ACCOUNTS &&
              <button className="primary" onClick={() => setAdding(true)}><Plus size={18} />Add an account</button>}
          </div>
        )}
        {loaded && !loaded.emptyReason && (
          <ul className="balance-list" aria-label="Account balances">
            {loaded.balances.map(balance =>
              <li key={balance.name}>
                <a href={ledgerLink(balance.name, period)}>
                  <AccountTile name={balance.name} />
                  <span>{balance.name}</span>
                  <strong>{balance.amount}</strong>
                </a>
              </li>
            )}
          </ul>
        )}
      </section>
      {adding && <CreateAccountDialog store={store} onClose={() => setAdding(false)} />}
    </main>
  )
}
