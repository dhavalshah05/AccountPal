import { LoaderCircle, RefreshCw } from "lucide-react"
import { AuthSnapshot, type AuthActions, type WebCommonError } from "./kotlin"
import { LogoutButton } from "./LogoutButton"

const errors: Record<WebCommonError["name"], string> = {
  NETWORK_UNAVAILABLE: "Check your internet connection and try again.",
  TIMEOUT: "The server took too long to respond. Please try again.",
  SERVER_ERROR: "AccountPal is temporarily unavailable. Please try again later.",
  UNAUTHORIZED: "Please sign in again.",
  UNKNOWN: "We couldn’t read your profile. Please try again.",
}

type Props = { state: AuthSnapshot, actions: AuthActions }

function LoginContent({ state, actions }: Props) {
  if (state === AuthSnapshot.Loading) {
    return <p role="status"><LoaderCircle className="spin" size={22} />Checking your session…</p>
  }

  if (state instanceof AuthSnapshot.Error) {
    return (
      <>
        <h1>Couldn’t check your session</h1>
        <p role="alert">{errors[state.error.name]}</p>
        <button className="primary" onClick={() => actions.restoreSession()}>
          <RefreshCw size={16} />Try again
        </button>
      </>
    )
  }

  if (state === AuthSnapshot.SetupRequired) {
    return (
      <>
        <h1>Finish account setup</h1>
        <p>Assign a type to each account in the existing AccountPal app, then check again.</p>
        <div className="buttons">
          <button className="primary" onClick={() => actions.restoreSession()}>Check again</button>
          <LogoutButton actions={actions} />
        </div>
      </>
    )
  }

  const loginFailed = location.pathname === "/login" && new URLSearchParams(location.search).has("error")
  return (
    <>
      <h1>Welcome back</h1>
      <p>Sign in to manage your accounts and transactions.</p>
      {loginFailed && <p role="alert">Google sign-in failed. Please try again.</p>}
      <a className="google-login" href="/oauth2/authorization/google">
        <img src="/google-sign-in.png" alt="Sign in with Google" width="198" height="44" />
      </a>
    </>
  )
}

export function LoginPage(props: Props) {
  return (
    <main className="auth-page">
      <title>Sign in · AccountPal</title>
      <div className="auth-card">
        <div className="auth-cover">
          <div className="brand"><img src="/logo.svg" alt="" width="36" height="36" />AccountPal</div>
          <img className="auth-wallet" src="/wallet.svg" alt="" />
        </div>
        <section className="auth-content">
          <LoginContent {...props} />
        </section>
      </div>
    </main>
  )
}
