import { useState } from "react"
import { LoaderCircle, LogOut } from "lucide-react"
import type { AuthActions } from "./kotlin"

export function LogoutButton({ actions }: { actions: AuthActions }) {
  const [busy, setBusy] = useState(false)
  const [failed, setFailed] = useState(false)

  async function logout() {
    if (busy) return
    setBusy(true)
    setFailed(false)
    try {
      const error = await actions.logout()
      setFailed(error != null)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="logout">
      <button className="secondary" onClick={logout} disabled={busy}>
        {busy ? <LoaderCircle className="spin" size={16} /> : <LogOut size={16} />}
        {busy ? "Signing out…" : "Sign out"}
      </button>
      {failed && <p role="alert">Couldn’t confirm sign-out. Please try again.</p>}
    </div>
  )
}
