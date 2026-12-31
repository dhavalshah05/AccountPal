import { useEffect, useState } from "react"
import {
  ArrowRight, CalendarDays, ChevronDown, LoaderCircle, Pencil, Plus, ReceiptText, RefreshCw, Trash2, Undo2, WifiOff, X,
} from "lucide-react"
import {
  WebTransactionsContent, type AccountsSnapshot, type AccountsStore, type TransactionsActions, type TransactionsStore,
  type WebTransaction, type WebTransactionError,
} from "./kotlin"
import TransactionFormDialog, { type TransactionFormResult } from "./TransactionFormDialog"
import { AccountTile } from "./AccountTile"
import { DateRangeDialog } from "./DateRangeDialog"
import { DeleteTransactionDialog } from "./TransactionDialogs"
import { countLabel, formatDate, formatRange } from "./transactionFormat"
import { useScreenState } from "./useScreenState"

const errors: Record<WebTransactionError["name"], string> = {
  NETWORK_UNAVAILABLE: "No network connection. Check your connection and try again.",
  TIMEOUT: "The request timed out. Try again.",
  UNAUTHORIZED: "Sign in again to see your transactions.",
  SERVER_ERROR: "The server is unavailable. Try again later.",
  UNKNOWN: "Something went wrong. Please try again.",
  INVALID_DATE_RANGE: "The start date must be on or before the end date.",
  INVALID_AMOUNT: "Enter a positive amount.",
  INVALID_CREDIT_ACCOUNT: "The credit account is unavailable.",
  INVALID_DEBIT_ACCOUNT: "The debit account is unavailable.",
  TRANSACTION_NOT_FOUND: "This transaction no longer exists.",
  TRANSACTION_CONFLICT: "This transaction changed elsewhere. Review the latest details before deleting it.",
  RESTORE_UNAVAILABLE: "This transaction can no longer be restored.",
}

function TransactionRow({ transaction, onEdit, onDelete, disabled }: {
  transaction: WebTransaction
  onEdit: () => void
  onDelete: () => void
  disabled: boolean
}) {
  const { amount, creditAccountName, debitAccountName, description } = transaction
  const label = [amount, creditAccountName, "to", debitAccountName, description].join(" ").trim()
  return (
    <tr className="entry" onClick={disabled ? undefined : onEdit}>
      <th scope="row">
        <div className="transfer">
          <AccountTile name={debitAccountName} />
          <span>{creditAccountName}</span><ArrowRight size={16} /><span>{debitAccountName}</span>
        </div>
      </th>
      <td className="description">{description}</td>
      <td className="amount">{amount}</td>
      <td onClick={event => event.stopPropagation()}>
        <div className="entry-actions">
          <button className="icon" aria-label={"Edit " + label} aria-haspopup="dialog"
            disabled={disabled} onClick={onEdit}>
            <Pencil size={17} />
          </button>
          <button className="icon remove" aria-label={"Delete " + label} aria-haspopup="dialog"
            disabled={disabled} onClick={onDelete}>
            <Trash2 size={17} />
          </button>
        </div>
      </td>
    </tr>
  )
}

function TransactionTable({ loaded, accounts, actions, restoring, onEdit }: {
  accounts: AccountsSnapshot
  loaded: WebTransactionsContent.Loaded
  actions: TransactionsActions
  restoring: boolean
  onEdit: (transaction: WebTransaction) => void
}) {
  return (
    <table aria-label="Transactions" aria-busy={loaded.isRefreshing}>
      <thead><tr><th>Credit → Debit</th><th>Description</th><th>Amount</th><th>Actions</th></tr></thead>
      {loaded.groups.map(group =>
        <tbody key={group.date}>
          <tr className="day">
            <th scope="rowgroup" colSpan={4}>
              <div className="line">
                <time dateTime={group.date}>{formatDate(group.date)}</time>
                <span>{group.spendingLabel(accounts)}</span>
              </div>
            </th>
          </tr>
          {group.transactions.map(transaction =>
            <TransactionRow key={transaction.id} transaction={transaction} disabled={restoring || loaded.isRefreshing}
              onEdit={() => onEdit(transaction)} onDelete={() => actions.requestDelete(transaction)} />
          )}
        </tbody>
      )}
    </table>
  )
}

function Warning({ error, dismiss, retry }: {
  error: WebTransactionError
  dismiss: () => void
  retry?: () => void
}) {
  return (
    <div role="alert" className="warning">
      <span>{errors[error.name]}</span>
      {retry && <button onClick={retry}>Retry</button>}
      <button className="icon" aria-label="Dismiss error" onClick={dismiss}><X size={16} /></button>
    </div>
  )
}

export default function TransactionsPage({ store, accounts }: { store: TransactionsStore, accounts: AccountsStore }) {
  const accountState = useScreenState(accounts)
  const state = useScreenState(store)
  const { content, pendingDelete, deleting, restoring, actionError, hasUndo, hasDateFilter } = state
  const { actions } = store
  const [choosingDates, setChoosingDates] = useState(false)
  const [editor, setEditor] = useState<{ original: WebTransaction | null }>()
  const [notice, setNotice] = useState("")

  useEffect(() => {
    if (!notice) return
    const timer = setTimeout(() => setNotice(""), 5000)
    return () => clearTimeout(timer)
  }, [notice])

  function openForm(original: WebTransaction | null) {
    setNotice("")
    setEditor({ original })
  }

  function closeForm(result: TransactionFormResult) {
    setEditor(undefined)
    if (result === "saved") setNotice("Transaction saved")
    if (result === "outside") setNotice("Transaction saved. It is outside the selected date range.")
  }

  const loaded = content instanceof WebTransactionsContent.Loaded ? content : null
  const busy = content === WebTransactionsContent.Loading || loaded?.isRefreshing

  function refresh() {
    accounts.actions.refresh()
    actions.refresh()
  }

  const clearDates = () => actions.clearDateRange()

  return (
    <main className="wrap transactions">
      <section className="hero">
        <h1>Transactions</h1>
        <p>Review money moving between accounts.</p>
        <button className="primary" aria-haspopup="dialog" disabled={!loaded} onClick={() => openForm(null)}>
          <Plus size={18} />Add transaction
        </button>
        <img className="art" src="/wallet.svg" alt="" />
      </section>
      <section className="panel" aria-label="Transaction list">
        <div className="toolbar">
          <button className="secondary date-filter" aria-haspopup="dialog" onClick={() => setChoosingDates(true)}>
            <CalendarDays size={17} />{formatRange(state)}<ChevronDown size={16} />
          </button>
          <span role="status">{loaded && countLabel(loaded.count)}</span>
          {hasDateFilter && loaded?.count !== 0 && <button onClick={clearDates}><X size={15} />Clear dates</button>}
          <button className="secondary refresh" aria-label="Refresh transactions" disabled={busy}
            onClick={refresh}>
            <RefreshCw size={16} className={busy ? "spin" : ""} /><span>Refresh</span>
          </button>
        </div>
        {notice && <div className="saved-transaction" role="status">{notice}</div>}
        {actionError && <Warning error={actionError} dismiss={() => actions.dismissActionError()} />}
        {loaded?.refreshError && <Warning error={loaded.refreshError} retry={refresh}
          dismiss={() => actions.dismissRefreshError()} />}
        {content === WebTransactionsContent.Loading && (
          <div className="message" role="status"><LoaderCircle className="spin" />Loading transactions…</div>
        )}
        {content instanceof WebTransactionsContent.Error && (
          <div role="alert" className="message">
            <WifiOff /><h2>Couldn’t load transactions</h2><p>{errors[content.error.name]}</p>
            <button className="secondary" onClick={refresh}>Try again</button>
          </div>
        )}
        {loaded?.count === 0 && (
          <div className="message">
            <ReceiptText />
            <h2>{hasDateFilter ? "No transactions in this date range" : "No transactions yet"}</h2>
            {hasDateFilter && <button className="secondary" onClick={clearDates}>Clear dates</button>}
          </div>
        )}
        {loaded && loaded.count > 0 && (
          <TransactionTable loaded={loaded} accounts={accountState} actions={actions} restoring={restoring} onEdit={openForm} />
        )}
      </section>
      {editor && <TransactionFormDialog store={store} original={editor.original} onClose={closeForm} />}
      {choosingDates && <DateRangeDialog start={state.start} end={state.end}
        apply={(start, end) => actions.applyDateRange(start, end)} close={() => setChoosingDates(false)} />}
      {pendingDelete && <DeleteTransactionDialog transaction={pendingDelete} deleting={deleting} actions={actions} />}
      {hasUndo && (
        <div className="notice undo" role="status">
          Transaction deleted
          <button disabled={restoring} onClick={() => actions.undoDelete()}>
            <Undo2 size={16} />{restoring ? "Restoring…" : "Undo"}
          </button>
          <button aria-label="Dismiss undo" disabled={restoring} onClick={() => actions.dismissUndo()}>
            <X size={17} />
          </button>
        </div>
      )}
    </main>
  )
}
