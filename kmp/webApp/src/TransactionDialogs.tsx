import { Dialog } from "./Dialog"
import type { TransactionsActions, WebTransaction } from "./kotlin"
import { formatAmount, formatDate } from "./transactionFormat"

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
