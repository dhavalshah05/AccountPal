const dates = new Intl.DateTimeFormat("en-IN", {
  day: "numeric", month: "short", year: "numeric", timeZone: "UTC",
})

export function formatDate(date: string) {
  return dates.format(new Date(date))
}

export function formatRange({ start, end }: { start?: string | null, end?: string | null }) {
  if (start && end) return start === end ? formatDate(start) : formatDate(start) + " – " + formatDate(end)
  if (start) return "From " + formatDate(start)
  if (end) return "Through " + formatDate(end)
  return "All dates"
}

export function countLabel(count: number) {
  return count + (count === 1 ? " transaction" : " transactions")
}
