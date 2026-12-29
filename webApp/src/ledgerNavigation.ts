import type { AccountLedgerStore, WebWorkspace } from "./kotlin"
import { metricForPath, metrics } from "./overviewNavigation"

type Range = { start?: string | null, end?: string | null }
export type LedgerRoute = { store: AccountLedgerStore, back: string, label: string }

export function ledgerLink(name: string, period?: Range, overview?: string) {
  const query = new URLSearchParams({ account: name })
  if (!period) return "#accounts/ledger?" + query
  if (period.start) query.set("start", period.start)
  if (period.end) query.set("end", period.end)
  if (!overview) return "#balances/ledger?" + query
  query.set("from", overview)
  return "#overview/ledger?" + query
}

export function openLedger(hash: string, workspace: WebWorkspace): LedgerRoute | undefined {
  const [path, search] = hash.split("?")
  const query = new URLSearchParams(search)
  const name = query.get("account")
  if (!name?.trim()) return
  if (path === "#accounts/ledger") {
    return { store: workspace.createAccountLedgerStore(name), back: "#accounts", label: "Accounts" }
  }
  if (path !== "#balances/ledger" && path !== "#overview/ledger") return
  const store = workspace.createReportLedgerStore(name, query.get("start") ?? "", query.get("end") ?? "")
  if (!store) return
  if (path === "#balances/ledger") return { store, back: "#balances", label: "Balances" }
  const back = query.get("from") ?? "#overview"
  const parent = back.split("?")[0]
  const metric = metricForPath(parent)
  if (metric) return { store, back, label: metrics[metric.name].label }
  return { store, back: parent === "#overview" ? back : "#overview", label: "Overview" }
}
