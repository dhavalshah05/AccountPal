package dev.cwd.accountpal.accounts.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.component.select.Select
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import com.vaadin.flow.spring.security.AuthenticationContext
import dev.cwd.accountpal.accounts.AccountChoice
import dev.cwd.accountpal.accounts.AccountConflict
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountSetup
import dev.cwd.accountpal.accounts.AccountType
import dev.cwd.accountpal.home.ui.DashboardView
import jakarta.annotation.security.PermitAll
import java.util.UUID

internal fun AccountType.label() = name.lowercase().replaceFirstChar { it.uppercase() }

internal fun accountTypeSelect() = Select<AccountType>().apply {
	label = "Account type"
	placeholder = "Choose type"
	setItems(AccountType.entries)
	setItemLabelGenerator { it.label() }
}

@PermitAll
@Route("account-setup")
@PageTitle("Account setup | AccountPal")
class AccountSetupView(
	private val accounts: AccountService,
	private val authentication: AuthenticationContext,
) : Main(), BeforeEnterObserver {
	private val fields = mutableMapOf<UUID, Select<AccountType>>()
	private val error = Paragraph().apply {
		addClassName("form-error")
		element.setAttribute("role", "alert")
	}

	override fun beforeEnter(event: BeforeEnterEvent) {
		val setup = accounts.setup()
		if (setup.remaining.isEmpty()) event.forwardTo(DashboardView::class.java)
		else render(setup)
	}

	private fun render(setup: AccountSetup) {
		fields.clear()
		removeAll()
		addClassNames("page-content", "account-setup")
		val completed = setup.total - setup.remaining.size
		add(H1("Classify your accounts"), Paragraph("$completed of ${setup.total} saved"))
		add(Paragraph("Choose a type for every account to continue. You can save progress and return later."))
		add(Paragraph("Bank and cash → Asset · Credit card → Liability · Salary → Income · Purchases → Expense · Opening balance → Equity"))
		for (account in setup.remaining) {
			val name = if (account.enabled) account.name else "${account.name} (disabled)"
			val field = accountTypeSelect().apply {
				label = null
				setAriaLabel("Type for $name")
			}
			fields[account.id] = field
			add(Div(Span(name), field).apply { addClassName("setup-row") })
		}
		val save = Button("Save progress") { saveProgress() }
		save.addThemeVariants(ButtonVariant.PRIMARY)
		add(error, Div(save, Button("Refresh") { refresh(accounts.setup()) },
			Button("Sign out") { authentication.logout() }).apply { addClassName("range-actions") })
	}

	private fun refresh(setup: AccountSetup) {
		error.text = ""
		if (setup.remaining.isEmpty()) ui.orElseThrow().navigate(DashboardView::class.java)
		else render(setup)
	}

	private fun saveProgress() {
		val choices = fields.mapNotNull { (id, field) -> field.value?.let { AccountChoice(id, it) } }
		try {
			refresh(accounts.classify(choices))
		} catch (conflict: AccountConflict) {
			refresh(accounts.setup())
			error.text = conflict.message
		} catch (invalid: IllegalArgumentException) {
			error.text = invalid.message
		}
	}
}
