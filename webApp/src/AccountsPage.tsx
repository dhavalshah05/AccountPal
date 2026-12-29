import { useEffect, useState } from "react"
import {
  ArrowDownLeft, ArrowUpRight, ArrowLeftRight, Banknote, BriefcaseBusiness,
  ChartNoAxesCombined, Landmark, LoaderCircle, Pencil, Plane, Plus, RefreshCw,
  Search, SearchX, ShoppingBasket, Wallet, WalletCards, WifiOff, X, type LucideIcon,
} from "lucide-react"
import {
  WebAccountFilter, WebAccountsContent, WebEmptyReason, type WebAccount, type AccountsStore,
  type WebAccountCounts, type WebCommonError,
} from "./kotlin"
import { useScreenState } from "./useScreenState"
import { typeLabels, usageLabels } from "./AccountForm"
import { EditAccountDialog } from "./EditAccountDialog"
import { CreateAccountDialog } from "./CreateAccountDialog"
import { DemoControls } from "./DemoControls"
import type { Scenario } from "./main"

const icons: Record<string, [LucideIcon, string]> = {
  Cash: [Banknote, "mint"],
  Groceries: [ShoppingBasket, "peach"],
  "HDFC Bank": [Landmark, "blue"],
  Investments: [ChartNoAxesCombined, "purple"],
  "Old Wallet": [Wallet, "gray"],
  Salary: [BriefcaseBusiness, "pink"],
  Travel: [Plane, "cyan"],
}

const usageIcons = {
  CREDIT_ONLY: ArrowDownLeft,
  DEBIT_ONLY: ArrowUpRight,
  CREDIT_AND_DEBIT: ArrowLeftRight,
}

const errors: Record<WebCommonError["name"], string> = {
  NETWORK_UNAVAILABLE: "No network connection. Check your connection and try again.",
  TIMEOUT: "The request timed out. Try again.",
  UNAUTHORIZED: "Sign in again to see your accounts.",
  SERVER_ERROR: "The server is unavailable. Try again later.",
  UNKNOWN: "Something went wrong. Please try again.",
}

function AccountFilters({ selected, counts, onSelect }: {
  selected: WebAccountFilter
  counts: WebAccountCounts
  onSelect: (filter: WebAccountFilter) => void
}) {
  const filters = [
    { filter: WebAccountFilter.ALL, label: "All", count: counts.total },
    { filter: WebAccountFilter.ENABLED, label: "Enabled", count: counts.enabled },
    { filter: WebAccountFilter.DISABLED, label: "Disabled", count: counts.disabled },
  ]

  return (
    <div className="filters" role="group" aria-label="Filter accounts">
      {filters.map(({ filter, label, count }) =>
        <button key={filter.name} aria-pressed={selected === filter} onClick={() => onSelect(filter)}>
          {label} <span>{count}</span>
        </button>
      )}
    </div>
  )
}

function AccountRow({ account, edit }: { account: WebAccount, edit: () => void }) {
  const [Icon, color] = Object.hasOwn(icons, account.name) ? icons[account.name] : [Wallet, "purple"]
  const Usage = usageIcons[account.usage.name]
  const type = typeLabels[account.accountType.name]
  return (
    <tr>
      <th scope="row">
        <button className="name" onClick={edit}>
          <span className={"tile " + color}><Icon size={21} /></span>{account.name}
        </button>
      </th>
      <td className="account-type">{type}</td>
      <td className="account-usage">
        <span className="usage">
          <Usage size={16} /><span className="mobile-type">{type} · </span>{usageLabels[account.usage.name]}
        </span>
      </td>
      <td><span className={account.enabled ? "badge active" : "badge"}>
        {account.enabled ? "Enabled" : "Disabled"}
      </span></td>
      <td><button className="icon" aria-label={"Edit " + account.name} onClick={edit}>
        <Pencil size={17} />
      </button></td>
    </tr>
  )
}

export function AccountsPage({ store, restart }: {
  store: AccountsStore
  restart: (scenario: Scenario) => void
}) {
  const { searchQuery, selectedFilter, showFilters, content } = useScreenState(store)
  const { actions } = store
  const [editing, setEditing] = useState<WebAccount | null>()
  const [showSaved, setShowSaved] = useState(false)
  useEffect(() => {
    if (!showSaved) return
    const timer = setTimeout(() => setShowSaved(false), 3000)
    return () => clearTimeout(timer)
  }, [showSaved])

  function openEditor(account: WebAccount | null) {
    setShowSaved(false)
    setEditing(account)
  }

  function closeEditor(saved: boolean) {
    setEditing(undefined)
    setShowSaved(saved)
  }

  const loaded = content instanceof WebAccountsContent.Loaded ? content : null
  const rows = loaded?.accounts
  const busy = content === WebAccountsContent.Loading || loaded?.isRefreshing
  const clearSearch = () => actions.onSearchQueryChanged("")

  return (
    <>
      <header>
        <div className="wrap line">
          <div className="brand"><img src="/logo.svg" alt="" width="36" />AccountPal</div>
          <DemoControls store={store} restart={restart} />
        </div>
      </header>
      <main className="wrap">
        <section className="hero">
          <h1>Accounts</h1>
          <p>Manage your accounts and how you use them.</p>
          <button className="primary" disabled={!loaded} onClick={() => openEditor(null)}>
            <Plus size={18} />Add account
          </button>
          <img className="art" src="/wallet.svg" alt="" />
        </section>
        <section className="panel" aria-label="Account list">
          <div className="toolbar">
            <div className="search">
              <Search size={19} />
              <input aria-label="Search accounts" placeholder="Search accounts"
                value={searchQuery} onChange={event => actions.onSearchQueryChanged(event.target.value)} />
              {searchQuery && <button className="icon" aria-label="Clear search" onClick={clearSearch}>
                <X size={16} />
              </button>}
            </div>
            {loaded && showFilters && (
              <AccountFilters selected={selectedFilter} counts={loaded.counts}
                onSelect={filter => actions.onFilterChanged(filter)} />
            )}
            {rows && !showFilters && (
              <span role="status" className="count">
                {rows.length} {rows.length === 1 ? "account" : "accounts"}
              </span>
            )}
            <button className="secondary refresh" disabled={busy} aria-label="Refresh accounts"
              onClick={() => actions.refresh()}>
              <RefreshCw size={16} className={busy ? "spin" : ""} /><span>Refresh</span>
            </button>
          </div>
          {loaded?.refreshError && (
            <div className="warning" role="alert">
              <span>{errors[loaded.refreshError.name]}</span>
              <button onClick={() => actions.retry()}>Retry</button>
              <button aria-label="Dismiss" className="icon" onClick={() => actions.dismissRefreshError()}>
                <X size={16} />
              </button>
            </div>
          )}
          {content === WebAccountsContent.Loading && (
            <div className="message" role="status"><LoaderCircle className="spin" />Loading accounts…</div>
          )}
          {content instanceof WebAccountsContent.Error && (
            <div className="message" role="alert">
              <WifiOff /><h2>Couldn’t load accounts</h2><p>{errors[content.error.name]}</p>
              <button className="secondary" onClick={() => actions.retry()}>Try again</button>
            </div>
          )}
          {loaded?.emptyReason === WebEmptyReason.NO_ACCOUNTS && (
            <div className="message">
              <WalletCards /><h2>No accounts yet</h2><p>Add your first account to start a ledger.</p>
            </div>
          )}
          {loaded?.emptyReason === WebEmptyReason.NO_ENABLED_ACCOUNTS && (
            <div className="message"><WalletCards /><h2>No enabled accounts</h2></div>
          )}
          {loaded?.emptyReason === WebEmptyReason.NO_DISABLED_ACCOUNTS && (
            <div className="message"><WalletCards /><h2>No disabled accounts</h2></div>
          )}
          {loaded?.emptyReason === WebEmptyReason.NO_SEARCH_RESULTS && (
            <div className="message">
              <SearchX /><h2>No matching accounts</h2>
              <button className="secondary" onClick={clearSearch}>Clear search</button>
            </div>
          )}
          {rows && rows.length > 0 && (
            <table aria-label="Accounts" aria-busy={busy}>
              <thead><tr><th>Account name</th><th>Type</th><th>Usage</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {rows.map(account =>
                  <AccountRow key={account.id} account={account} edit={() => openEditor(account)} />
                )}
              </tbody>
            </table>
          )}
        </section>
      </main>
      {showSaved && <div role="status" className="notice">Account saved</div>}
      {editing === null && <CreateAccountDialog store={store} onClose={closeEditor} />}
      {editing && <EditAccountDialog store={store} account={editing} onClose={closeEditor} />}
    </>
  )
}
