import { useEffect, useId, useState, type KeyboardEvent } from "react"
import { Check, ChevronDown } from "lucide-react"
import type { WebAccount } from "./kotlin"

type AccountPickerProps = {
  side: "Credit" | "Debit"
  accounts: readonly WebAccount[]
  selectedId?: string | null
  onSelect: (id: string | null) => void
  disabled: boolean
  invalid: boolean
}

export function AccountPicker({ side, accounts, selectedId, onSelect, disabled, invalid }: AccountPickerProps) {
  const label = side + " account"
  const id = useId()
  const [query, setQuery] = useState<string | null>(null)
  const [active, setActive] = useState(0)
  const open = query !== null
  const selected = accounts.find(account => account.id === selectedId)
  const search = query?.trim().toLowerCase() ?? ""
  const options = accounts.filter(account => account.name.toLowerCase().includes(search))
  const activeId = open && options[active] ? id + "-option-" + active : undefined
  const empty = !accounts.length

  useEffect(() => {
    if (activeId) document.getElementById(activeId)?.scrollIntoView({ block: "nearest" })
  }, [activeId])

  function showOptions() {
    setActive(Math.max(0, accounts.findIndex(account => account.id === selectedId)))
    setQuery("")
  }

  function choose(account: WebAccount) {
    onSelect(account.id)
    setQuery(null)
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault()
      if (!open) return showOptions()
      const next = event.key === "ArrowDown" ? active + 1 : active - 1
      setActive(Math.max(0, Math.min(next, options.length - 1)))
    }
    if (open && event.key === "Enter") {
      event.preventDefault()
      if (options[active]) choose(options[active])
    }
    if (open && event.key === "Escape") {
      event.preventDefault()
      setQuery(null)
    }
  }

  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="account-picker">
        <input id={id} role="combobox" required autoComplete="off" aria-autocomplete="list"
          aria-expanded={open} aria-controls={open ? id + "-list" : undefined} aria-activedescendant={activeId}
          aria-invalid={invalid} aria-describedby={invalid || empty ? id + "-hint" : undefined}
          disabled={disabled || empty} placeholder={open ? "Search accounts" : "Choose an account"}
          value={query ?? selected?.name ?? ""} onClick={() => { if (!open) showOptions() }}
          onKeyDown={onKeyDown} onFocus={event => event.target.select()} onBlur={() => setQuery(null)}
          onChange={event => {
            if (selected) onSelect(null)
            setQuery(event.target.value)
            setActive(0)
          }} />
        <ChevronDown size={17} />
        {open && (
          <div className="account-options" onMouseDown={event => event.preventDefault()}>
            <div role="listbox" aria-label={label} id={id + "-list"}>
              {options.map((account, index) =>
                <div role="option" id={id + "-option-" + index} key={account.id}
                  aria-selected={account.id === selectedId} className={index === active ? "highlight" : ""}
                  onClick={() => choose(account)}>
                  {account.name}{account.id === selectedId && <Check size={16} />}
                </div>
              )}
            </div>
            {!options.length && <p role="status">No matching accounts</p>}
          </div>
        )}
      </div>
      {empty && <p className="account-hint" id={id + "-hint"}>Enable an account for {side.toLowerCase()} in Accounts.</p>}
      {!empty && invalid && <p role="alert" id={id + "-hint"}>Choose a valid {label.toLowerCase()}.</p>}
    </div>
  )
}
