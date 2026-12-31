import { lazy, Suspense, useEffect, useState } from "react"
import { ArrowLeftRight, LayoutDashboard, Scale, Wallet } from "lucide-react"
import type { AccountsStore, OverviewStore, WebFinancialMetric, AuthSnapshot, BalancesStore, TransactionsStore, WebApp } from "./kotlin"
import { AccountsPage } from "./AccountsPage"
import { LogoutButton } from "./LogoutButton"
import { openLedger, type LedgerRoute } from "./ledgerNavigation"
import { metricForPath, metrics, restorePeriod } from "./overviewNavigation"

const OverviewPage = lazy(() => import("./OverviewPage"))
const AccountLedgerPage = lazy(() => import("./AccountLedgerPage"))
const BalancesPage = lazy(() => import("./BalancesPage"))
const TransactionsPage = lazy(() => import("./TransactionsPage"))

type Page =
  | { name: "ledger", ledger: LedgerRoute }
  | { name: "overview", store: OverviewStore, metric?: WebFinancialMetric, ledger?: LedgerRoute }
  | { name: "accounts", store: AccountsStore }
  | { name: "transactions", store: TransactionsStore, accounts: AccountsStore }
  | { name: "balances", store: BalancesStore }

const titles = { overview: "Overview", ledger: "Account ledger", accounts: "Accounts", transactions: "Transactions", balances: "Balances" }

function CurrentPage({ page }: { page: Page }) {
  switch (page.name) {
    case "ledger": return <AccountLedgerPage {...page.ledger} />
    case "overview": return (
      <OverviewPage store={page.store} metric={page.metric}>
        {page.ledger && <AccountLedgerPage {...page.ledger} />}
      </OverviewPage>
    )
    case "accounts": return <AccountsPage store={page.store} />
    case "transactions": return <TransactionsPage store={page.store} accounts={page.accounts} />
    case "balances": return <BalancesPage store={page.store} />
  }
}

export function AuthenticatedApp({ user, app }: {
  user: AuthSnapshot.SignedIn
  app: WebApp
}) {
  const [page, setPage] = useState<Page>()

  useEffect(() => {
    const workspace = app.createWorkspace()
    let ledger: LedgerRoute | undefined
    let overviewStore: OverviewStore | undefined
    let balancesStore: BalancesStore | undefined
    let accountsStore: AccountsStore | undefined
    let transactionsStore: TransactionsStore | undefined

    function navigate() {
      ledger?.store.close()
      const nextLedger = openLedger(location.hash, workspace)
      ledger = nextLedger
      if (nextLedger) {
        // Keep the breakdown mounted while reading a linked ledger.
        setPage(current => current?.name === "overview" && nextLedger.back.startsWith("#overview")
          ? { ...current, ledger: nextLedger }
          : { name: "ledger", ledger: nextLedger })
        return
      }
      const [path, search] = location.hash.split("?")
      const metric = metricForPath(path)
      if (path === "#overview" || metric) {
        restorePeriod(workspace, search)
        overviewStore ??= workspace.createOverviewStore()
        setPage({ name: "overview", store: overviewStore, metric })
        return
      }
      switch (location.hash) {
        case "#transactions":
          accountsStore ??= workspace.createAccountsStore()
          transactionsStore ??= workspace.createTransactionsStore()
          setPage({ name: "transactions", store: transactionsStore, accounts: accountsStore })
          break
        case "#balances":
          balancesStore ??= workspace.createBalancesStore()
          setPage({ name: "balances", store: balancesStore })
          break
        default:
          accountsStore ??= workspace.createAccountsStore()
          setPage({ name: "accounts", store: accountsStore })
      }
    }

    navigate()
    window.addEventListener("hashchange", navigate)
    return () => {
      window.removeEventListener("hashchange", navigate)
      ledger?.store.close()
      overviewStore?.close()
      balancesStore?.close()
      accountsStore?.close()
      transactionsStore?.close()
    }
  }, [app])

  const loading = <div className="message" role="status">Loading AccountPal…</div>
  if (!page) return loading
  let title = titles[page.name]
  if (page.name === "overview" && page.metric) title = metrics[page.metric.name].label
  if (page.name === "overview" && page.ledger) title = titles.ledger
  return (
    <>
      <title>{title + " · AccountPal"}</title>
      <header>
        <div className="wrap line">
          <div className="brand"><img src="/logo.svg" alt="" width="36" />AccountPal</div>
          <nav aria-label="Main">
            <a href="#overview" aria-current={page.name === "overview" ? "page" : undefined}>
              <LayoutDashboard size={17} />Overview
            </a>
            <a href="#accounts" aria-current={page.name === "accounts" ? "page" : undefined}><Wallet size={17} />Accounts</a>
            <a href="#transactions" aria-current={page.name === "transactions" ? "page" : undefined}>
              <ArrowLeftRight size={17} />Transactions
            </a>
            <a href="#balances" aria-current={page.name === "balances" ? "page" : undefined}>
              <Scale size={17} />Balances
            </a>
          </nav>
          <div className="identity">
            {user.email && <span title={user.email}>{user.email}</span>}
            <LogoutButton actions={app.auth.actions} />
          </div>
        </div>
      </header>
      <Suspense fallback={loading}>
        <CurrentPage page={page} />
      </Suspense>
    </>
  )
}
