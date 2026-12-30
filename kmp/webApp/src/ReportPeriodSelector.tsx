import { useState } from "react"
import { CalendarDays } from "lucide-react"
import { WebReportPeriodKind, type WebReportPeriod } from "./kotlin"
import { DateRangeDialog } from "./DateRangeDialog"
import "./reportPeriod.css"

type PeriodActions = {
  selectThisMonth(): void
  selectLifetime(): void
  applyCustomRange(start: string, end: string): boolean
}

export function ReportPeriodSelector({ period, actions }: { period: WebReportPeriod, actions: PeriodActions }) {
  const [editing, setEditing] = useState(false)
  return (
    <>
      <div className="period-options" role="group" aria-label="Report period">
        <button aria-pressed={period.kind === WebReportPeriodKind.THIS_MONTH}
          onClick={() => actions.selectThisMonth()}>This month</button>
        <button aria-pressed={period.kind === WebReportPeriodKind.LIFETIME}
          onClick={() => actions.selectLifetime()}>Lifetime</button>
        <button aria-pressed={period.kind === WebReportPeriodKind.CUSTOM} aria-haspopup="dialog"
          onClick={() => setEditing(true)}><CalendarDays size={15} />Custom</button>
      </div>
      {editing && <DateRangeDialog start={period.start} end={period.end}
        apply={(start, end) => actions.applyCustomRange(start, end)}
        clear={() => actions.selectLifetime()} close={() => setEditing(false)} />}
    </>
  )
}
