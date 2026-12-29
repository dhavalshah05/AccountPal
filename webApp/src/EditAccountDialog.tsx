import { useEffect, useState } from "react"
import {
  WebEditAccountStatus, type AccountsStore, type EditAccountStore, type WebAccount,
} from "./kotlin"
import { AccountDialog, AccountForm, AccountTypeField, DiscardChangesDialog, messages, typeLabels } from "./AccountForm"
import { useScreenState } from "./useScreenState"

export function EditAccountDialog({ store, account, onClose }: {
  store: AccountsStore
  account: WebAccount
  onClose: (saved: boolean) => void
}) {
  const [form, setForm] = useState<EditAccountStore>()

  useEffect(() => {
    const instance = store.actions.editAccountStore(account)
    setForm(instance)
    return () => instance.close()
  }, [store, account])

  return form && <EditAccountForm store={form} onClose={onClose} />
}

function EditAccountForm({ store, onClose }: {
  store: EditAccountStore
  onClose: (saved: boolean) => void
}) {
  const state = useScreenState(store)
  const { actions } = store
  const { status, accountError, submissionError } = state
  const saving = status === WebEditAccountStatus.SAVING

  useEffect(() => {
    if (status === WebEditAccountStatus.SAVED) onClose(true)
    if (status === WebEditAccountStatus.DISCARDED) onClose(false)
  }, [status, onClose])

  switch (status) {
    case WebEditAccountStatus.SAVED:
    case WebEditAccountStatus.DISCARDED:
      return null
    case WebEditAccountStatus.CONFIRM_DISCARD:
      return <DiscardChangesDialog onKeep={() => actions.keepEditing()} onDiscard={() => actions.discardChanges()} />
    case WebEditAccountStatus.CONFIRM_TYPE_CHANGE:
      return <ConfirmTypeChange store={store} />
    case WebEditAccountStatus.CONFLICT:
      return <AccountConflict store={store} />
  }

  const error = submissionError ? "Could not save this account. Please try again." : undefined
  return (
    <AccountForm title="Edit account" saving={saving} canSave={state.canSave}
      onSave={() => actions.save()} onClose={() => actions.requestClose()}
      usage={state.usage} enabled={state.enabled}
      onUsageChanged={usage => actions.onUsageChanged(usage)}
      onEnabledChanged={enabled => actions.onEnabledChanged(enabled)}
      error={accountError ? messages[accountError.name] : error}>
      <label>Account name<input disabled value={state.name} /></label>
      <AccountTypeField value={state.selectedType} disabled={saving}
        onSelect={type => actions.onAccountTypeSelected(type)} />
    </AccountForm>
  )
}

function ConfirmTypeChange({ store }: { store: EditAccountStore }) {
  const { name, originalType, selectedType } = store.getSnapshot()
  const cancel = () => store.actions.cancelTypeChange()
  return (
    <AccountDialog onClose={cancel}>
      <div className="confirmation">
        <h2 id="editor-title">Change account type?</h2>
        <p>Change <strong>{name}</strong> from <strong>{typeLabels[originalType.name]}</strong> to{" "}
          <strong>{typeLabels[selectedType.name]}</strong>?</p>
        <p>This will recalculate past reports. Your transactions will stay unchanged.</p>
        <div className="buttons">
          <button className="secondary" onClick={cancel}>Cancel</button>
          <button className="primary" onClick={() => store.actions.confirmTypeChange()}>Confirm change</button>
        </div>
      </div>
    </AccountDialog>
  )
}

function AccountConflict({ store }: { store: EditAccountStore }) {
  const { name, accountError } = store.getSnapshot()
  const close = () => store.actions.requestClose()
  return (
    <AccountDialog onClose={close}>
      <div className="confirmation">
        <h2 id="editor-title">{accountError?.name === "ACCOUNT_NOT_FOUND" ? "Account unavailable" : "Account has changed"}</h2>
        <p role="alert"><strong>{name}</strong> — {messages[accountError?.name ?? "ACCOUNT_CONFLICT"]}</p>
        <div className="buttons">
          <button className="primary" onClick={close}>Close</button>
        </div>
      </div>
    </AccountDialog>
  )
}
