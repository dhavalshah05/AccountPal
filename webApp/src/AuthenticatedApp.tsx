import { lazy, Suspense, useEffect, useState } from "react"
import { ArrowLeftRight, Wallet } from "lucide-react"
import type { AccountsStore, AuthSnapshot, TransactionsStore, WebApp } from "./kotlin"
import { AccountsPage } from "./AccountsPage"
import { LogoutButton } from "./LogoutButton"

const TransactionsPage = lazy(() => import("./TransactionsPage"))

type Page =
  | { name: "accounts", store: AccountsStore }
  | { name: "transactions", store: TransactionsStore }

export function AuthenticatedApp({ user, app }: {
  user: AuthSnapshot.SignedIn
  app: WebApp
}) {
  const [page, setPage] = useState<Page>()

  useEffect(() => {
    let accountsStore: AccountsStore | undefined
    let transactionsStore: TransactionsStore | undefined

    function navigate() {
      if (location.hash === "#transactions") {
        transactionsStore ??= app.createTransactionsStore()
        setPage({ name: "transactions", store: transactionsStore })
      } else {
        accountsStore ??= app.createAccountsStore()
        setPage({ name: "accounts", store: accountsStore })
      }
    }

    navigate()
    window.addEventListener("hashchange", navigate)
    return () => {
      window.removeEventListener("hashchange", navigate)
      accountsStore?.close()
      transactionsStore?.close()
    }
  }, [app])

  const loading = <div className="message" role="status">Loading AccountPal…</div>
  if (!page) return loading
  const showingTransactions = page.name === "transactions"
  return (
    <>
      <title>{showingTransactions ? "Transactions · AccountPal" : "Accounts · AccountPal"}</title>
      <header>
        <div className="wrap line">
          <div className="brand"><img src="/logo.svg" alt="" width="36" />AccountPal</div>
          <nav aria-label="Main">
            <a href="#accounts" aria-current={!showingTransactions ? "page" : undefined}><Wallet size={17} />Accounts</a>
            <a href="#transactions" aria-current={showingTransactions ? "page" : undefined}>
              <ArrowLeftRight size={17} />Transactions
            </a>
          </nav>
          <div className="identity">
            {user.email && <span title={user.email}>{user.email}</span>}
            <LogoutButton actions={app.auth.actions} />
          </div>
        </div>
      </header>
      <Suspense fallback={loading}>
        {showingTransactions ? <TransactionsPage store={page.store} /> : <AccountsPage store={page.store} />}
      </Suspense>
    </>
  )
}
