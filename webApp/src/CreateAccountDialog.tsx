import { useEffect, useState } from "react"
import { WebAccountType, WebCreateAccountStatus, type AccountsStore, type CreateAccountStore } from "./kotlin"
import { AccountDialog, AccountForm, messages, typeLabels } from "./AccountEditor"
import { useScreenState } from "./useScreenState"

type CreateAccountProps = {
  store: AccountsStore
  onClose: (saved: boolean) => void
}

export function CreateAccountDialog({ store, onClose }: CreateAccountProps) {
  const [form, setForm] = useState<CreateAccountStore>()

  useEffect(() => {
    const instance = store.actions.createAccountStore()
    setForm(instance)
    return () => instance.close()
  }, [store])

  return form && <CreateAccountForm store={form} onClose={onClose} />
}

function CreateAccountForm({ store, onClose }: {
  store: CreateAccountStore
  onClose: (saved: boolean) => void
}) {
  const state = useScreenState(store)
  const { actions } = store
  const { status, nameError, showTypeRequiredError, submissionError } = state
  const saving = status === WebCreateAccountStatus.SAVING

  useEffect(() => {
    if (status === WebCreateAccountStatus.SAVED) onClose(true)
    if (status === WebCreateAccountStatus.DISCARDED) onClose(false)
  }, [status, onClose])

  if (status === WebCreateAccountStatus.SAVED || status === WebCreateAccountStatus.DISCARDED) return null

  if (status === WebCreateAccountStatus.CONFIRM_DISCARD) {
    return (
      <AccountDialog onClose={() => actions.keepEditing()}>
        <div className="discard">
          <h2 id="editor-title">Discard changes?</h2>
          <p>Your changes haven’t been saved.</p>
          <div className="buttons">
            <button className="secondary" onClick={() => actions.keepEditing()}>Keep editing</button>
            <button className="primary" onClick={() => actions.discardChanges()}>Discard</button>
          </div>
        </div>
      </AccountDialog>
    )
  }

  return (
    <AccountForm title="Add account" saving={saving} onSave={() => actions.save()}
      onClose={() => actions.requestClose()} usage={state.usage} enabled={state.enabled}
      onUsageChanged={usage => actions.onUsageChanged(usage)}
      onEnabledChanged={enabled => actions.onEnabledChanged(enabled)}
      error={submissionError ? "Could not save this account. Please try again." : undefined}>
      <div className="field">
        <label htmlFor="account-name">Account name</label>
        <input id="account-name" required disabled={saving} value={state.name}
          placeholder="e.g. Wallet" aria-invalid={!!nameError} aria-describedby={nameError ? "name-error" : undefined}
          onChange={event => actions.onNameChanged(event.target.value)} />
        {nameError && <p id="name-error" role="alert">{messages[nameError.name]}</p>}
      </div>
      <div className="field">
        <label htmlFor="account-type">Account type</label>
        <select id="account-type" required disabled={saving} value={state.selectedType?.name ?? ""}
          aria-invalid={showTypeRequiredError} aria-describedby={showTypeRequiredError ? "type-error" : undefined}
          onChange={event => actions.onAccountTypeSelected(WebAccountType.valueOf(event.target.value))}>
          <option value="" disabled>Choose type</option>
          {WebAccountType.values().map(type =>
            <option key={type.name} value={type.name}>{typeLabels[type.name]}</option>
          )}
        </select>
        {showTypeRequiredError && <p id="type-error" role="alert">Choose an account type.</p>}
      </div>
    </AccountForm>
  )
}
