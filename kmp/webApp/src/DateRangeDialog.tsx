import { useState } from "react"
import { Dialog } from "./Dialog"

export function DateRangeDialog({ start, end, apply, clear, close }: {
  start?: string | null
  end?: string | null
  apply: (start: string, end: string) => boolean
  clear?: () => void
  close: () => void
}) {
  const [error, setError] = useState("")
  return (
    <Dialog onClose={close}>
      <form onChange={() => setError("")} onSubmit={event => {
        event.preventDefault()
        const { startDate, endDate } = event.currentTarget
        if (apply(startDate.value, endDate.value)) {
          close()
          return
        }
        const missingDate = !startDate.value || !endDate.value
        setError(missingDate ? "Choose both dates." : "The start date must be on or before the end date.")
      }}>
        <h2 id="editor-title">Filter by date</h2>
        <label>Start date<input type="date" name="startDate" defaultValue={start ?? ""} /></label>
        <label>End date<input type="date" name="endDate" defaultValue={end ?? ""} /></label>
        {error && <p role="alert">{error}</p>}
        <div className="buttons date-actions">
          {clear && <button type="button" className="secondary clear-dates" onClick={() => { clear(); close() }}>Clear dates</button>}
          <button type="button" className="secondary" onClick={close}>Cancel</button>
          <button className="primary">Apply dates</button>
        </div>
      </form>
    </Dialog>
  )
}
