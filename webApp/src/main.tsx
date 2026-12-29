import { StrictMode } from "react"
import { createRoot } from "react-dom/client"
import { AuthSnapshot, createAuthStore } from "./kotlin"
import { AuthenticatedApp } from "./AuthenticatedApp"
import { LoginPage } from "./LoginPage"
import { useScreenState } from "./useScreenState"
import "@fontsource-variable/dm-sans"
import "./styles.css"
import "./transactions.css"
import "./auth.css"

const auth = createAuthStore()

function App() {
  const state = useScreenState(auth)
  if (state instanceof AuthSnapshot.SignedIn) {
    return <AuthenticatedApp key={state.googleId} user={state} actions={auth.actions} />
  }
  return <LoginPage state={state} actions={auth.actions} />
}

const root = createRoot(document.getElementById("root")!)
root.render(<StrictMode><App /></StrictMode>)
void auth.actions.restoreSession()

window.addEventListener("pagehide", event => {
  if (event.persisted) return
  root.unmount()
  auth.close()
})

window.addEventListener("pageshow", event => {
  if (event.persisted) void auth.actions.restoreSession()
})
