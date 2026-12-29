import { useState } from "react"
import { Dialog } from "./Dialog"
import type { TransactionsActions, TransactionsSnapshot, WebTransaction } from "./kotlin"
import { formatAmount, formatDate } from "./transactionFormat"

export function DateRangeDialog({ state, actions, close }: {
  state: TransactionsSnapshot
  actions: TransactionsActions
  close: () => void
}) {
  const [invalid, setInvalid] = useState(false)
  return (
    <Dialog onClose={close}>
      <form onChange={() => setInvalid(false)} onSubmit={event => {
        event.preventDefault()
        const { startDate, endDate } = event.currentTarget
        if (actions.applyDateRange(startDate.value, endDate.value)) close()
        else setInvalid(true)
      }}>
        <h2 id="editor-title">Filter by date</h2>
        <label>Start date<input type="date" name="startDate" defaultValue={state.start ?? ""} /></label>
        <label>End date<input type="date" name="endDate" defaultValue={state.end ?? ""} /></label>
        {invalid && <p role="alert">Enter valid dates with the start date on or before the end date.</p>}
        <div className="buttons">
          <button type="button" className="secondary" onClick={close}>Cancel</button>
          <button className="primary">Apply dates</button>
        </div>
      </form>
    </Dialog>
  )
}

export function DeleteTransactionDialog({ transaction, deleting, actions }: {
  transaction: WebTransaction
  deleting: boolean
  actions: TransactionsActions
}) {
  const cancel = () => actions.cancelDelete()
  return (
    <Dialog onClose={cancel}>
      <div className="confirmation" aria-busy={deleting}>
        <h2 id="editor-title">Delete transaction?</h2>
        <p><strong>{formatAmount(transaction.amount)} · {formatDate(transaction.date)}</strong><br />
          {transaction.creditAccountName} → {transaction.debitAccountName}
          {transaction.description && <><br />{transaction.description}</>}
        </p>
        <p>This removes the transaction from both account ledgers.</p>
        <div className="buttons">
          <button className="secondary" disabled={deleting} onClick={cancel}>Cancel</button>
          <button className="primary danger" disabled={deleting} onClick={() => actions.confirmDelete()}>
            {deleting ? "Deleting…" : "Delete"}
          </button>
        </div>
      </div>
    </Dialog>
  )
}
