import { useEffect, useRef } from "react"
import { ChevronDown, FlaskConical } from "lucide-react"
import type { TransactionsStore } from "./kotlin"

export type Scenario = "sample" | "empty" | "error"

export function DemoControls({ store, restart }: {
  store: TransactionsStore
  restart: (scenario: Scenario) => void
}) {
  const menu = useRef<HTMLDetailsElement>(null)
  useEffect(() => {
    const close = (event: Event) => {
      if (menu.current && !menu.current.contains(event.target as Node)) menu.current.open = false
    }
    document.addEventListener("pointerdown", close)
    document.addEventListener("focusin", close)
    return () => {
      document.removeEventListener("pointerdown", close)
      document.removeEventListener("focusin", close)
    }
  }, [])

  return (
    <details ref={menu} onKeyDown={event => {
      if (event.key === "Escape") {
        event.currentTarget.open = false
        event.currentTarget.querySelector("summary")?.focus()
      }
    }}>
      <summary><FlaskConical size={16} />Demo controls<ChevronDown size={15} /></summary>
      <div className="menu" onClick={() => { menu.current!.open = false }}>
        <strong>Current session</strong>
        <button onClick={() => store.actions.simulateSlowRefresh()}>Slow refresh</button>
        <button onClick={() => store.actions.simulateRefreshError()}>Refresh error</button>
        <hr />
        <strong>Start a new session</strong>
        <p>Replaces your in-memory changes.</p>
        <button onClick={() => restart("sample")}>Reset sample transactions</button>
        <button onClick={() => restart("empty")}>Empty transaction list</button>
        <button onClick={() => restart("error")}>Initial load error</button>
      </div>
    </details>
  )
}
