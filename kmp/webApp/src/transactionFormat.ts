const dates = new Intl.DateTimeFormat("en-IN", {
  day: "numeric", month: "short", year: "numeric", timeZone: "UTC",
})
const rupees = new Intl.NumberFormat("en-IN")

export function formatDate(date: string) {
  return dates.format(new Date(date))
}

export function formatRange({ start, end }: { start?: string | null, end?: string | null }) {
  if (start && end) return start === end ? formatDate(start) : formatDate(start) + " – " + formatDate(end)
  if (start) return "From " + formatDate(start)
  if (end) return "Through " + formatDate(end)
  return "All dates"
}

export function formatAmount(amount: string, compact = false) {
  const [whole, fraction] = amount.split(".")
  const formatted = "₹" + rupees.format(BigInt(whole))
  return compact && fraction === "00" ? formatted : formatted + "." + fraction
}

export function signedAmount(amount: string) {
  return amount.startsWith("-") ? "−" + formatAmount(amount.slice(1), true) : formatAmount(amount, true)
}

export function countLabel(count: number) {
  return count + (count === 1 ? " transaction" : " transactions")
}
