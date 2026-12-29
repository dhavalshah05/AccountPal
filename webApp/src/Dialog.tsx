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
