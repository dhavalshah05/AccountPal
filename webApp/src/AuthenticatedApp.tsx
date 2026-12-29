import { lazy, Suspense, useEffect, useState } from "react"
import { ArrowLeftRight, Wallet } from "lucide-react"
import { createWebSession, type AccountsStore, type AuthActions, type AuthSnapshot, type TransactionsStore } from "./kotlin"
import { AccountsPage } from "./AccountsPage"
import { DemoControls, type Scenario } from "./DemoControls"
import { LogoutButton } from "./LogoutButton"

const TransactionsPage = lazy(() => import("./TransactionsPage"))

type Stores = { accounts: AccountsStore, transactions: TransactionsStore }

function currentPage(): keyof Stores {
  return location.hash === "#transactions" ? "transactions" : "accounts"
}

export function AuthenticatedApp({ user, actions }: {
  user: AuthSnapshot.SignedIn
  actions: AuthActions
}) {
  const [page, setPage] = useState(currentPage)
  const [demo, setDemo] = useState({ scenario: "sample" as Scenario, page })
  const [stores, setStores] = useState<Stores>()

  useEffect(() => {
    const navigate = () => setPage(currentPage())
    window.addEventListener("hashchange", navigate)
    return () => window.removeEventListener("hashchange", navigate)
  }, [])

  useEffect(() => {
    let closed = false
    let sessionStores: Stores | undefined
    const fail = demo.scenario === "error"
    createWebSession(demo.scenario === "empty", fail && demo.page === "accounts", fail && demo.page === "transactions")
      .then(session => {
        if (closed) return
        sessionStores = { accounts: session.createAccountsStore(), transactions: session.createTransactionsStore() }
        setStores(sessionStores)
      })
    return () => {
      closed = true
      sessionStores?.accounts.close()
      sessionStores?.transactions.close()
    }
  }, [demo])

  function restart(scenario: Scenario) {
    setStores(undefined)
    setDemo({ scenario, page })
  }

  const transactions = page === "transactions"
  if (!stores) return <div className="message" role="status">Loading AccountPal…</div>
  return (
    <>
      <title>{transactions ? "Transactions · AccountPal" : "Accounts · AccountPal"}</title>
      <header>
        <div className="wrap line">
          <div className="brand"><img src="/logo.svg" alt="" width="36" />AccountPal</div>
          <nav aria-label="Main">
            <a href="#accounts" aria-current={!transactions ? "page" : undefined}><Wallet size={17} />Accounts</a>
            <a href="#transactions" aria-current={transactions ? "page" : undefined}>
              <ArrowLeftRight size={17} />Transactions
            </a>
          </nav>
          <div className="identity">
            {user.email && <span title={user.email}>{user.email}</span>}
            <LogoutButton actions={actions} />
          </div>
        </div>
      </header>
      <div className="wrap sample-note">
        <span>Sample ledger · Changes last until you reload or sign out.</span>
        {import.meta.env.MODE === "test" &&
          <DemoControls store={stores[page]} item={transactions ? "transaction" : "account"} restart={restart} />}
      </div>
      <Suspense fallback={<div className="message" role="status">Loading transactions…</div>}>
        {transactions ? <TransactionsPage store={stores.transactions} /> : <AccountsPage store={stores.accounts} />}
      </Suspense>
    </>
  )
}
