import { useEffect, useRef, useState, type SubmitEvent } from "react"
import { X } from "lucide-react"
import { WebAccountType, WebAccountUsage, type WebAccount, type WebAccountError, type AccountsStore } from "./kotlin"

export const typeLabels: Record<WebAccountType["name"], string> = {
  ASSET: "Asset",
  LIABILITY: "Liability",
  INCOME: "Income",
  EXPENSE: "Expense",
  EQUITY: "Equity",
}

export const usageLabels: Record<WebAccountUsage["name"], string> = {
  CREDIT_AND_DEBIT: "Credit & debit",
  CREDIT_ONLY: "Credit only",
  DEBIT_ONLY: "Debit only",
}

const messages: Record<WebAccountError["name"], string> = {
  DUPLICATE_NAME: "An account with this name already exists.",
  EMPTY_NAME: "Enter an account name.",
  ACCOUNT_NOT_FOUND: "This account no longer exists.",
}

export function AccountEditor({ store, account, onClose }: {
  store: AccountsStore
  account: WebAccount | null
  onClose: () => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [name, setName] = useState(account?.name ?? "")
  const [accountType, setAccountType] = useState(account?.accountType)
  const [usage, setUsage] = useState(account?.usage ?? WebAccountUsage.CREDIT_AND_DEBIT)
  const [enabled, setEnabled] = useState(account?.enabled ?? true)
  const [error, setError] = useState("")
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    const node = dialog.current!
    node.showModal()
    return () => node.close()
  }, [])

  async function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!accountType) return
    setSaving(true)
    try {
      const failure = await store.actions.saveAccount(account?.id, name, accountType, enabled, usage)
      if (failure) setError(messages[failure.name])
      else onClose()
    } catch {
      setError("Could not save this account. Please try again.")
    } finally {
      setSaving(false)
    }
  }

  return (
    <dialog ref={dialog} aria-labelledby="editor-title" onCancel={onClose}>
      <form onSubmit={submit}>
        <div className="line">
          <h2 id="editor-title">{account ? "Edit account" : "Add account"}</h2>
          <button type="button" className="icon" aria-label="Close" onClick={onClose}><X /></button>
        </div>
        <label>Account name
          <input value={name} disabled={!!account} placeholder="e.g. Savings"
            onChange={event => { setName(event.target.value); setError("") }} />
        </label>
        <label>Account type
          <select required disabled={!!account} value={accountType?.name ?? ""}
            onChange={event => setAccountType(WebAccountType.valueOf(event.target.value))}>
            <option value="" disabled>Choose type</option>
            {WebAccountType.values().map(type =>
              <option key={type.name} value={type.name}>{typeLabels[type.name]}</option>
            )}
          </select>
        </label>
        <label>Usage
          <select value={usage.name} onChange={e => setUsage(WebAccountUsage.valueOf(e.target.value))}>
            {WebAccountUsage.values().map(item =>
              <option key={item.name} value={item.name}>{usageLabels[item.name]}</option>
            )}
          </select>
        </label>
        <label className="check">
          <input type="checkbox" checked={enabled} onChange={e => setEnabled(e.target.checked)} />
          Enabled
        </label>
        {error && <p role="alert">{error}</p>}
        <div className="buttons">
          <button type="button" className="secondary" onClick={onClose}>Cancel</button>
          <button className="primary" disabled={saving}>Save account</button>
        </div>
      </form>
    </dialog>
  )
}
