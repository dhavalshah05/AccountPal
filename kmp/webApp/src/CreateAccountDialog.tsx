import { useEffect, useState } from "react"
import { WebCreateAccountStatus, type AccountsStore, type BalancesStore, type CreateAccountStore } from "./kotlin"
import { DiscardChangesDialog } from "./Dialog"
import { AccountForm, AccountTypeField, messages } from "./AccountForm"
import { useScreenState } from "./useScreenState"

type CreateAccountProps = {
  store: AccountsStore | BalancesStore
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
      <DiscardChangesDialog onKeep={() => actions.keepEditing()} onDiscard={() => actions.discardChanges()} />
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
      <AccountTypeField value={state.selectedType} disabled={saving} showError={showTypeRequiredError}
        onSelect={type => actions.onAccountTypeSelected(type)} />
    </AccountForm>
  )
}
