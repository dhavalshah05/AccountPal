import { StrictMode, useEffect, useState } from "react"
import { createRoot } from "react-dom/client"
import { WebSession, type AccountsStore } from "./kotlin"
import { AccountsPage } from "./AccountsPage"
import "@fontsource-variable/dm-sans"
import "./styles.css"

export type Scenario = "sample" | "empty" | "error"

function App() {
  const [session, setSession] = useState(() => new WebSession())
  const [store, setStore] = useState<AccountsStore>()

  useEffect(() => {
    const accounts = session.createAccountsStore()
    setStore(accounts)
    return () => accounts.close()
  }, [session])

  function restart(scenario: Scenario) {
    setSession(new WebSession(scenario === "empty", scenario === "error"))
  }

  if (!store) return null
  return <AccountsPage store={store} restart={restart} />
}

createRoot(document.getElementById("root")!).render(<StrictMode><App /></StrictMode>)
