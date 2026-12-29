import type { WebReportPeriod, WebWorkspace } from "./kotlin"

export function ledgerLink(name: string, period?: WebReportPeriod) {
  const query = new URLSearchParams({ account: name })
  if (!period) return "#accounts/ledger?" + query
  if (period.start) query.set("start", period.start)
  if (period.end) query.set("end", period.end)
  return "#balances/ledger?" + query
}

export function openLedger(hash: string, workspace: WebWorkspace) {
  const [path, search] = hash.split("?")
  const query = new URLSearchParams(search)
  const name = query.get("account")
  if (!name?.trim()) return
  switch (path) {
    case "#accounts/ledger":
      return workspace.createAccountLedgerStore(name)
    case "#balances/ledger":
      return workspace.createReportLedgerStore(name, query.get("start") ?? "", query.get("end") ?? "")
  }
}
