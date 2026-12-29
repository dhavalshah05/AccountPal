import { lazy, Suspense, useEffect, useState } from "react"
import { ArrowLeftRight, Scale, Wallet } from "lucide-react"
import type { AccountLedgerStore, AccountsStore, AuthSnapshot, BalancesStore, TransactionsStore, WebApp } from "./kotlin"
import { AccountsPage } from "./AccountsPage"
import { LogoutButton } from "./LogoutButton"
import { openLedger } from "./ledgerNavigation"

const AccountLedgerPage = lazy(() => import("./AccountLedgerPage"))
const BalancesPage = lazy(() => import("./BalancesPage"))
const TransactionsPage = lazy(() => import("./TransactionsPage"))

type Page =
  | { name: "ledger", store: AccountLedgerStore }
  | { name: "accounts", store: AccountsStore }
  | { name: "transactions", store: TransactionsStore }
  | { name: "balances", store: BalancesStore }

const titles = { ledger: "Account ledger", accounts: "Accounts", transactions: "Transactions", balances: "Balances" }

function CurrentPage({ page }: { page: Page }) {
  switch (page.name) {
    case "ledger": return <AccountLedgerPage store={page.store} />
    case "accounts": return <AccountsPage store={page.store} />
    case "transactions": return <TransactionsPage store={page.store} />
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
    let ledgerStore: AccountLedgerStore | undefined
    let balancesStore: BalancesStore | undefined
    let accountsStore: AccountsStore | undefined
    let transactionsStore: TransactionsStore | undefined

    function navigate() {
      ledgerStore?.close()
      ledgerStore = openLedger(location.hash, workspace) ?? undefined
      if (ledgerStore) {
        setPage({ name: "ledger", store: ledgerStore })
        return
      }
      switch (location.hash) {
        case "#transactions":
          transactionsStore ??= workspace.createTransactionsStore()
          setPage({ name: "transactions", store: transactionsStore })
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
      ledgerStore?.close()
      balancesStore?.close()
      accountsStore?.close()
      transactionsStore?.close()
    }
  }, [app])

  const loading = <div className="message" role="status">Loading AccountPal…</div>
  if (!page) return loading
  return (
    <>
      <title>{titles[page.name] + " · AccountPal"}</title>
      <header>
        <div className="wrap line">
          <div className="brand"><img src="/logo.svg" alt="" width="36" />AccountPal</div>
          <nav aria-label="Main">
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
