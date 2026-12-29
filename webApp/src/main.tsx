import { StrictMode, useEffect, useState } from "react"
import { createRoot } from "react-dom/client"
import { createAccountsStore, type AccountsStore } from "./kotlin"
import { AccountsPage } from "./AccountsPage"
import "@fontsource-variable/dm-sans"
import "./styles.css"

export type Scenario = "sample" | "empty" | "error"

function App() {
  const [session, setSession] = useState<{ scenario: Scenario }>({ scenario: "sample" })
  const [store, setStore] = useState<AccountsStore>()

  useEffect(() => {
    const accounts = createAccountsStore(session.scenario === "empty", session.scenario === "error")
    setStore(accounts)
    return () => accounts.close()
  }, [session])

  if (!store) return null
  return <AccountsPage store={store} restart={scenario => setSession({ scenario })} />
}

createRoot(document.getElementById("root")!).render(<StrictMode><App /></StrictMode>)
