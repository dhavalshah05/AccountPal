package dev.cwd.accountpal.layout.ui

import com.vaadin.flow.component.Component
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.Header
import com.vaadin.flow.component.html.Nav
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.HighlightConditions
import com.vaadin.flow.router.RouterLayout
import com.vaadin.flow.router.RouterLink
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.ui.AccountSetupView
import dev.cwd.accountpal.accounts.ui.AccountsView
import dev.cwd.accountpal.home.ui.DashboardView
import dev.cwd.accountpal.imports.InboxView
import dev.cwd.accountpal.security.ui.ProfileView
import dev.cwd.accountpal.transactions.ui.TransactionsView
import jakarta.annotation.security.PermitAll

@PermitAll
class AccountPalLayout(private val accounts: AccountService) : Div(), RouterLayout, BeforeEnterObserver {
	override fun beforeEnter(event: BeforeEnterEvent) {
		if (accounts.setupRequired()) event.forwardTo(AccountSetupView::class.java)
	}

	init {
		addClassName("app-page")
		val mark = Span().apply {
			addClassName("brand-mark")
			element.setAttribute("aria-hidden", "true")
		}
		val brand = Div(mark, Span("AccountPal")).apply { addClassName("brand") }
		val navigation = Nav(
			navigationLink("Dashboard", DashboardView::class.java),
			navigationLink("Transactions", TransactionsView::class.java),
			navigationLink("Inbox", InboxView::class.java),
			navigationLink("Accounts", AccountsView::class.java).apply {
				highlightCondition = HighlightConditions.locationPrefix()
			},
			navigationLink("Profile", ProfileView::class.java),
		).apply {
			addClassName("app-navigation")
			element.setAttribute("aria-label", "Main navigation")
		}
		val headerContent = Div(brand, navigation).apply { addClassName("app-header-content") }
		add(Header(headerContent).apply { addClassName("app-header") })
	}

	private fun navigationLink(label: String, destination: Class<out Component>): RouterLink {
		return RouterLink(label, destination).apply {
			highlightCondition = HighlightConditions.sameLocation()
		}
	}
}
