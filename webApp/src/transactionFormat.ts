import type { TransactionsSnapshot } from "./kotlin"

const dates = new Intl.DateTimeFormat("en-IN", {
  day: "numeric", month: "short", year: "numeric", timeZone: "UTC",
})
const rupees = new Intl.NumberFormat("en-IN")

export function formatDate(date: string) {
  return dates.format(new Date(date))
}

export function formatRange({ start, end }: TransactionsSnapshot) {
  if (start && end) return start === end ? formatDate(start) : formatDate(start) + " – " + formatDate(end)
  if (start) return "From " + formatDate(start)
  if (end) return "Through " + formatDate(end)
  return "All dates"
}

export function formatAmount(amount: string) {
  const [whole, fraction] = amount.split(".")
  return "₹" + rupees.format(BigInt(whole)) + "." + fraction
}

export function countLabel(count: number) {
  return count + (count === 1 ? " transaction" : " transactions")
}
