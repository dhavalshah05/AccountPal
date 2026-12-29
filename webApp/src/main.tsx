import { StrictMode } from "react"
import { createRoot } from "react-dom/client"
import { AuthSnapshot, WebApp } from "./kotlin"
import { AuthenticatedApp } from "./AuthenticatedApp"
import { LoginPage } from "./LoginPage"
import { useScreenState } from "./useScreenState"
import "@fontsource-variable/dm-sans"
import "./styles.css"
import "./transactions.css"
import "./auth.css"

const app = new WebApp()
const auth = app.auth

function App() {
  const state = useScreenState(auth)
  if (state instanceof AuthSnapshot.SignedIn) {
    return <AuthenticatedApp key={state.googleId} user={state} app={app} />
  }
  return <LoginPage state={state} actions={auth.actions} />
}

const root = createRoot(document.getElementById("root")!)
root.render(<StrictMode><App /></StrictMode>)
void auth.actions.restoreSession()

window.addEventListener("pagehide", event => {
  if (event.persisted) return
  root.unmount()
  app.close()
})

window.addEventListener("pageshow", event => {
  if (event.persisted) void auth.actions.restoreSession()
})
