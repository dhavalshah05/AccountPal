import { lazy, Suspense, useEffect, useState } from "react"
import { ArrowLeftRight, Wallet } from "lucide-react"
import {
  createSampleTransactionsSession, type AccountsStore, type AuthSnapshot, type TransactionsStore, type WebApp,
} from "./kotlin"
import { AccountsPage } from "./AccountsPage"
import { DemoControls, type Scenario } from "./DemoControls"
import { LogoutButton } from "./LogoutButton"

const TransactionsPage = lazy(() => import("./TransactionsPage"))

function currentPage(): "accounts" | "transactions" {
  return location.hash === "#transactions" ? "transactions" : "accounts"
}

export function AuthenticatedApp({ user, app }: {
  user: AuthSnapshot.SignedIn
  app: WebApp
}) {
  const [page, setPage] = useState(currentPage)
  const [demo, setDemo] = useState({ scenario: "sample" as Scenario })
  const [accounts, setAccounts] = useState<AccountsStore>()
  const [sample, setSample] = useState<TransactionsStore>()

  useEffect(() => {
    const navigate = () => setPage(currentPage())
    window.addEventListener("hashchange", navigate)
    return () => window.removeEventListener("hashchange", navigate)
  }, [])

  useEffect(() => {
    const store = app.createAccountsStore()
    setAccounts(store)
    return () => store.close()
  }, [app])

  useEffect(() => {
    let closed = false
    let store: TransactionsStore | undefined
    createSampleTransactionsSession(demo.scenario === "empty", demo.scenario === "error").then(session => {
      if (closed) return
      store = session.createTransactionsStore()
      setSample(store)
    })
    return () => {
      closed = true
      store?.close()
    }
  }, [demo])

  function restart(scenario: Scenario) {
    setSample(undefined)
    setDemo({ scenario })
  }

  const transactions = page === "transactions"
  const loading = <div className="message" role="status">Loading AccountPal…</div>
  if (!accounts) return loading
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
            <LogoutButton actions={app.auth.actions} />
          </div>
        </div>
      </header>
      {!transactions && <AccountsPage store={accounts} />}
      {transactions && !sample && loading}
      {transactions && sample && <>
        <div className="wrap sample-note">
          <span>Transactions use sample accounts. Changes last until reload or sign-out.</span>
          {import.meta.env.MODE === "test" && <DemoControls store={sample} restart={restart} />}
        </div>
        <Suspense fallback={loading}>
          <TransactionsPage store={sample} />
        </Suspense>
      </>}
    </>
  )
}
