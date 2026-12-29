import { useState } from "react"
import {
  ArrowDownLeft, ArrowUpRight, ArrowLeftRight, Banknote, BriefcaseBusiness,
  ChartNoAxesCombined, Landmark, LoaderCircle, Pencil, Plane, Plus, RefreshCw,
  Search, SearchX, ShoppingBasket, Wallet, WalletCards, WifiOff, X, type LucideIcon,
} from "lucide-react"
import {
  WebAccountsContent, WebEmptyReason, type WebAccount, type AccountsStore, type WebCommonError,
} from "./kotlin"
import { useScreenState } from "./useScreenState"
import { AccountEditor, usageLabels } from "./AccountEditor"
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

function AccountRow({ account, edit }: { account: WebAccount, edit: () => void }) {
  const [Icon, color] = Object.hasOwn(icons, account.name) ? icons[account.name] : [Wallet, "purple"]
  const Usage = usageIcons[account.usage.name]
  return (
    <tr>
      <th scope="row">
        <button className="name" onClick={edit}>
          <span className={"tile " + color}><Icon size={21} /></span>{account.name}
        </button>
      </th>
      <td><span className="usage"><Usage size={16} />{usageLabels[account.usage.name]}</span></td>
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
  const { searchQuery, content } = useScreenState(store)
  const { actions } = store
  const [editing, setEditing] = useState<WebAccount | null>()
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
          <button className="primary" disabled={!loaded} onClick={() => setEditing(null)}>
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
            <span role="status" className="count">
              {rows && rows.length + (rows.length === 1 ? " account" : " accounts")}
            </span>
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
          {loaded?.emptyReason === WebEmptyReason.NO_SEARCH_RESULTS && (
            <div className="message">
              <SearchX /><h2>No matching accounts</h2>
              <button className="secondary" onClick={clearSearch}>Clear search</button>
            </div>
          )}
          {rows && rows.length > 0 && (
            <table aria-label="Accounts" aria-busy={busy}>
              <thead><tr><th>Account name</th><th>Usage</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {rows.map(account =>
                  <AccountRow key={account.id} account={account} edit={() => setEditing(account)} />
                )}
              </tbody>
            </table>
          )}
        </section>
      </main>
      {editing !== undefined && (
        <AccountEditor store={store} account={editing} onClose={() => setEditing(undefined)} />
      )}
    </>
  )
}
