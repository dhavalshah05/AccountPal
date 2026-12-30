import { WebFinancialMetric, WebReportPeriodKind, type WebReportPeriod, type WebWorkspace } from "./kotlin"

export const metrics = {
  INCOME: { label: "Income", path: "#overview/income", explanation: "Income received minus reversals" },
  EXPENSES: { label: "Expenses", path: "#overview/expenses", explanation: "Spending minus refunds and contributions" },
  ASSETS: { label: "Assets", path: "#overview/assets", explanation: "Asset balances including overdrafts" },
  LIABILITIES: { label: "Liabilities", path: "#overview/liabilities", explanation: "Outstanding balances minus overpayments" },
  NET_WORTH: { label: "Net worth", path: "#overview/net-worth", explanation: "Assets minus liabilities" },
} satisfies Record<WebFinancialMetric["name"], { label: string, path: string, explanation: string }>

export function metricForPath(path: string) {
  return WebFinancialMetric.values().find(metric => metrics[metric.name].path === path)
}

export function reportLink(period: WebReportPeriod, metric?: WebFinancialMetric) {
  const path = metric ? metrics[metric.name].path : "#overview"
  if (period.kind === WebReportPeriodKind.LIFETIME) return path + "?period=lifetime"
  if (period.kind === WebReportPeriodKind.THIS_MONTH) return path + "?period=month"
  return path + "?start=" + period.start + "&end=" + period.end
}

export function restorePeriod(workspace: WebWorkspace, search: string) {
  const query = new URLSearchParams(search)
  const start = query.get("start")
  const end = query.get("end")
  if (query.get("period") === "month") workspace.useCurrentMonth()
  else if (query.get("period") === "lifetime") workspace.restoreReportPeriod("", "")
  else if (start && end) workspace.restoreReportPeriod(start, end)
}
