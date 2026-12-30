import { LoaderCircle, WifiOff } from "lucide-react"
import type { WebReportError } from "./kotlin"

export const reportErrors: Record<WebReportError["name"], string> = {
  NETWORK_UNAVAILABLE: "No network connection. Check your connection and try again.",
  TIMEOUT: "The request timed out. Try again.",
  UNAUTHORIZED: "Sign in again to see this report.",
  SERVER_ERROR: "The server is unavailable. Try again later.",
  UNKNOWN: "Couldn’t read this report. Please try again.",
  INVALID_DATE_RANGE: "Choose a valid date range.",
}

export function ReportLoading() {
  return <div className="message" role="status"><LoaderCircle className="spin" />Loading report…</div>
}

export function ReportError({ error, retry }: { error: WebReportError, retry: () => void }) {
  return (
    <div className="message" role="alert">
      <WifiOff /><h2>Couldn’t load report</h2><p>{reportErrors[error.name]}</p>
      <button className="secondary" onClick={retry}>Try again</button>
    </div>
  )
}
