package dev.cwd.accountpal.security.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import com.vaadin.flow.spring.security.AuthenticationContext
import dev.cwd.accountpal.layout.ui.AccountPalLayout
import jakarta.annotation.security.PermitAll
import org.springframework.security.oauth2.core.oidc.user.OidcUser

@PermitAll
@Route(value = "profile", layout = AccountPalLayout::class)
@PageTitle("Profile | AccountPal")
class ProfileView(authentication: AuthenticationContext) : Main() {
	init {
		addClassName("page-content")
		val user = authentication.getAuthenticatedUser(OidcUser::class.java).orElseThrow()
		add(
			H1("Profile"),
			Paragraph("Signed in as ${user.email}"),
			Paragraph("Google user ID: ${user.subject}"),
			Button("Sign out") { authentication.logout() },
		)
	}
}
