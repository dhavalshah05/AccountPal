import { useEffect, useState } from "react"
import { LoaderCircle, X } from "lucide-react"
import {
  WebTransactionFormStatus, type TransactionFormStore, type TransactionsStore, type WebTransaction,
} from "./kotlin"
import { Dialog, DiscardChangesDialog } from "./Dialog"
import { AccountPicker } from "./AccountPicker"
import { useScreenState } from "./useScreenState"

export type TransactionFormResult = "saved" | "outside" | "discarded"
type CloseForm = (result: TransactionFormResult) => void

export default function TransactionFormDialog({ store, original, onClose }: {
  store: TransactionsStore
  original: WebTransaction | null
  onClose: CloseForm
}) {
  const [form, setForm] = useState<TransactionFormStore>()

  useEffect(() => {
    const instance = original
      ? store.actions.editTransactionStore(original)
      : store.actions.createTransactionStore()
    setForm(instance)
    return () => instance.close()
  }, [store, original])

  return form && <TransactionForm store={form} onClose={onClose} />
}

function TransactionForm({ store, onClose }: { store: TransactionFormStore, onClose: CloseForm }) {
  const state = useScreenState(store)
  const { actions } = store
  const { status, outsideDateRange, amountError, showDateRequiredError } = state
  const saving = status === WebTransactionFormStatus.SAVING
  const cancel = () => actions.requestClose()

  useEffect(() => {
    if (status === WebTransactionFormStatus.SAVED) onClose(outsideDateRange ? "outside" : "saved")
    if (status === WebTransactionFormStatus.DISCARDED) onClose("discarded")
  }, [status, outsideDateRange, onClose])

  if (status === WebTransactionFormStatus.SAVED || status === WebTransactionFormStatus.DISCARDED) return null
  if (status === WebTransactionFormStatus.CONFIRM_DISCARD) {
    return <DiscardChangesDialog onKeep={() => actions.keepEditing()} onDiscard={() => actions.discardChanges()} />
  }

  return (
    <Dialog onClose={cancel}>
      <form className="transaction-form" noValidate aria-busy={saving} onSubmit={event => {
        event.preventDefault()
        actions.save()
      }}>
        <div className="line">
          <h2 id="editor-title">{state.isEditingExistingTransaction ? "Edit transaction" : "Add transaction"}</h2>
          <button type="button" className="icon" aria-label="Close" disabled={saving} onClick={cancel}><X /></button>
        </div>
        <div className="transaction-details">
          <div className="field">
            <label htmlFor="amount">Amount (₹)</label>
            <input id="amount" inputMode="decimal" autoComplete="off" placeholder="0.00" required
              disabled={saving} value={state.amount} aria-invalid={!!amountError}
              aria-describedby={amountError ? "amount-error" : undefined}
              onChange={event => actions.onAmountChanged(event.target.value)} />
            {amountError && <p role="alert" id="amount-error">Enter a positive amount with up to two decimal places.</p>}
          </div>
          <div className="field">
            <label htmlFor="transaction-date">Date</label>
            <input id="transaction-date" type="date" required disabled={saving} value={state.date}
              aria-invalid={showDateRequiredError} aria-describedby={showDateRequiredError ? "date-error" : undefined}
              onChange={event => actions.onDateChanged(event.target.value)} />
            {showDateRequiredError && <p role="alert" id="date-error">Enter a valid date.</p>}
          </div>
        </div>
        {state.loadingAccounts && (
          <div className="account-loading" role="status"><LoaderCircle size={17} className="spin" />Loading accounts…</div>
        )}
        {state.accountsError && (
          <div className="line" role="alert">
            Couldn’t load accounts.
            <button type="button" className="secondary" onClick={() => actions.retryAccounts()}>Retry</button>
          </div>
        )}
        {!state.loadingAccounts && !state.accountsError && (
          <>
            <AccountPicker side="Credit" accounts={state.creditAccounts} selectedId={state.creditAccountId}
              disabled={saving} invalid={!!state.creditAccountError} onSelect={id => actions.onCreditAccountSelected(id)} />
            <AccountPicker side="Debit" accounts={state.debitAccounts} selectedId={state.debitAccountId}
              disabled={saving} invalid={!!state.debitAccountError} onSelect={id => actions.onDebitAccountSelected(id)} />
          </>
        )}
        <label>Description (optional)
          <textarea rows={3} placeholder="What was this transaction for?" disabled={saving} value={state.description}
            onChange={event => actions.onDescriptionChanged(event.target.value)} />
        </label>
        {state.transactionError && (
          <p role="alert">Couldn’t save this transaction. Close the form and reopen it from the list.</p>
        )}
        {state.submissionError && <p role="alert">Couldn’t save this transaction. Please try again.</p>}
        <div className="buttons">
          <button type="button" className="secondary" disabled={saving} onClick={cancel}>Cancel</button>
          <button className="primary" disabled={!state.canSave}>{saving ? "Saving…" : "Save transaction"}</button>
        </div>
      </form>
    </Dialog>
  )
}
