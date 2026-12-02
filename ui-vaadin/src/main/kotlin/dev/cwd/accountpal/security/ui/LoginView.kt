package dev.cwd.accountpal.security.ui

import com.vaadin.flow.component.html.Anchor
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Image
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import com.vaadin.flow.server.auth.AnonymousAllowed

@AnonymousAllowed
@Route("login")
@PageTitle("Sign in | AccountPal")
class LoginView : Main(), BeforeEnterObserver {
	private val loginError = Paragraph("Google sign-in could not be completed. Please try again.")

	init {
		addClassName("login-page")
		val book = Div(Span().apply { addClassName("brand-mark") }).apply { addClassName("login-book") }
		val illustration = Div(book).apply {
			addClassName("login-illustration")
			element.setAttribute("aria-hidden", "true")
		}
		val googleButton = Image("images/google-sign-in.png", "Sign in with Google")
		val googleLogin = Anchor("/oauth2/authorization/google", googleButton)
		googleLogin.element.setAttribute("router-ignore", true)
		googleLogin.addClassName("google-sign-in")
		loginError.addClassName("form-error")
		loginError.element.setAttribute("role", "alert")
		val content = Div(
			H1("AccountPal"),
			Paragraph("Sign in to open your personal ledger."),
			loginError,
			googleLogin,
		).apply { addClassName("login-content") }
		add(Div(illustration, content).apply { addClassName("login-card") })
	}

	override fun beforeEnter(event: BeforeEnterEvent) {
		loginError.isVisible = "error" in event.location.queryParameters.parameters
	}
}
