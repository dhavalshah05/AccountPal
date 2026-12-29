import { useEffect, useRef, type ReactNode } from "react"
import { X } from "lucide-react"
import { WebAccountType, WebAccountUsage, type WebAccountError } from "./kotlin"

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

export const messages: Record<WebAccountError["name"], string> = {
  DUPLICATE_NAME: "An account with this name already exists.",
  EMPTY_NAME: "Enter an account name.",
  ACCOUNT_CONFLICT: "This account changed elsewhere. Reopen it to review the latest type.",
  ACCOUNT_NOT_FOUND: "This account no longer exists.",
}

export function AccountDialog({ onClose, children }: { onClose: () => void, children: ReactNode }) {
  const dialog = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const node = dialog.current!
    node.showModal()
    node.querySelector<HTMLElement>("input:enabled, select:enabled")?.focus()
    return () => node.close()
  }, [])

  return (
    <dialog ref={dialog} aria-labelledby="editor-title" onCancel={event => {
      event.preventDefault()
      onClose()
    }}>
      {children}
    </dialog>
  )
}

export function AccountForm({ title, children, usage, enabled, saving, canSave = true, error, onUsageChanged,
  onEnabledChanged, onClose, onSave }: {
  title: string
  children: ReactNode
  usage: WebAccountUsage
  enabled: boolean
  saving: boolean
  canSave?: boolean
  error?: string
  onUsageChanged: (usage: WebAccountUsage) => void
  onEnabledChanged: (enabled: boolean) => void
  onClose: () => void
  onSave: () => void
}) {
  return (
    <AccountDialog onClose={() => { if (!saving) onClose() }}>
      <form noValidate aria-busy={saving} onSubmit={event => {
        event.preventDefault()
        onSave()
      }}>
        <div className="line">
          <h2 id="editor-title">{title}</h2>
          <button type="button" className="icon" aria-label="Close" onClick={onClose} disabled={saving}>
            <X />
          </button>
        </div>
        {children}
        <label>Allowed for
          <select value={usage.name} disabled={saving} onChange={e => onUsageChanged(WebAccountUsage.valueOf(e.target.value))}>
            {WebAccountUsage.values().map(item =>
              <option key={item.name} value={item.name}>{usageLabels[item.name]}</option>
            )}
          </select>
        </label>
        <div className="availability">
          <label className="check">
            <input type="checkbox" checked={enabled} disabled={saving} onChange={e => onEnabledChanged(e.target.checked)}
              aria-describedby="enabled-hint" />
            Enabled
          </label>
          <span id="enabled-hint">Available for new entries</span>
        </div>
        {error && <p role="alert">{error}</p>}
        <div className="buttons">
          <button type="button" className="secondary" onClick={onClose} disabled={saving}>Cancel</button>
          <button className="primary" disabled={saving || !canSave}>{saving ? "Saving…" : "Save account"}</button>
        </div>
      </form>
    </AccountDialog>
  )
}

export function AccountTypeField({ value, disabled, showError = false, onSelect }: {
  value: WebAccountType | null | undefined
  disabled: boolean
  showError?: boolean
  onSelect: (type: WebAccountType) => void
}) {
  return (
    <div className="field">
      <label htmlFor="account-type">Account type</label>
      <select id="account-type" required disabled={disabled} value={value?.name ?? ""}
        aria-invalid={showError} aria-describedby={showError ? "type-error" : undefined}
        onChange={event => onSelect(WebAccountType.valueOf(event.target.value))}>
        {!value && <option value="" disabled>Choose type</option>}
        {WebAccountType.values().map(type =>
          <option key={type.name} value={type.name}>{typeLabels[type.name]}</option>
        )}
      </select>
      {showError && <p id="type-error" role="alert">Choose an account type.</p>}
    </div>
  )
}

export function DiscardChangesDialog({ onKeep, onDiscard }: {
  onKeep: () => void
  onDiscard: () => void
}) {
  return (
    <AccountDialog onClose={onKeep}>
      <div className="confirmation">
        <h2 id="editor-title">Discard changes?</h2>
        <p>Your changes haven’t been saved.</p>
        <div className="buttons">
          <button className="secondary" onClick={onKeep}>Keep editing</button>
          <button className="primary" onClick={onDiscard}>Discard</button>
        </div>
      </div>
    </AccountDialog>
  )
}
