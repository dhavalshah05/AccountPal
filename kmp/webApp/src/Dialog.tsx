import { useEffect, useRef, type ReactNode } from "react"

export function Dialog({ onClose, children }: { onClose: () => void, children: ReactNode }) {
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

export function DiscardChangesDialog({ onKeep, onDiscard }: {
  onKeep: () => void
  onDiscard: () => void
}) {
  return (
    <Dialog onClose={onKeep}>
      <div className="confirmation">
        <h2 id="editor-title">Discard changes?</h2>
        <p>Your changes haven’t been saved.</p>
        <div className="buttons">
          <button className="secondary" onClick={onKeep}>Keep editing</button>
          <button className="primary" onClick={onDiscard}>Discard</button>
        </div>
      </div>
    </Dialog>
  )
}
