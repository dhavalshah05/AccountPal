package dev.cwd.accountpal.accounts.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.grid.Grid
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.component.icon.VaadinIcon
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.QueryParameters
import com.vaadin.flow.router.Route
import com.vaadin.flow.router.RouterLink
import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountUsage
import dev.cwd.accountpal.layout.ui.AccountPalLayout
import jakarta.annotation.security.PermitAll

internal fun AccountUsage.label(): String = when (this) {
	AccountUsage.CREDIT_ONLY -> "Credit only"
	AccountUsage.DEBIT_ONLY -> "Debit only"
	AccountUsage.CREDIT_AND_DEBIT -> "Credit and debit"
}

@PermitAll
@Route(value = "accounts", layout = AccountPalLayout::class)
@PageTitle("Accounts | AccountPal")
class AccountsView(private val accountService: AccountService) : Main(), BeforeEnterObserver {
	private val grid = createGrid()

	init {
		addClassName("page-content")
		val addAccount = Button("Add account", VaadinIcon.PLUS.create()).apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
			addClickListener { openAccountDialog() }
		}
		val heading = Div(H1("Accounts"), addAccount).apply { addClassName("page-heading") }
		add(heading, grid)
	}

	override fun beforeEnter(event: BeforeEnterEvent) = refreshAccounts()

	private fun createGrid(): Grid<Account> {
		return Grid(Account::class.java, false).apply {
			addClassNames("page-grid", "accounts-grid")
			element.setAttribute("aria-label", "Accounts")
			setAllRowsVisible(true)
			setSelectionMode(Grid.SelectionMode.NONE)
			setEmptyStateText("No accounts yet.")
			addComponentColumn { account ->
				RouterLink(account.name, AccountLedgerView::class.java).apply {
					setQueryParameters(QueryParameters.of(LEDGER_ACCOUNT_PARAMETER, account.name))
					addClassName("account-ledger-link")
				}
			}.setHeader("Account").setComparator(Account::name).setWidth("126px").setFlexGrow(2)
			addColumn { it.accountType?.label() }.setHeader("Type").setWidth("120px").setFlexGrow(1)
			addColumn { it.usage.label() }.setHeader("Allowed for").setWidth("135px").setFlexGrow(1)
			addComponentColumn { createStatus(it) }.setHeader("Status").setWidth("8rem").setFlexGrow(0)
			addComponentColumn { createEditButton(it) }.setWidth("88px").setFlexGrow(0).setFrozenToEnd(true)
		}
	}

	private fun createStatus(account: Account): Span {
		val status = if (account.enabled) "Enabled" else "Disabled"
		return Span(status).apply {
			addClassName("account-status")
			if (account.enabled) addClassName("account-status-enabled")
		}
	}

	private fun createEditButton(account: Account): Button {
		return Button("Edit") { openAccountDialog(account) }.apply {
			addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL)
			element.setAttribute("aria-label", "Edit ${account.name}")
		}
	}

	private fun openAccountDialog(account: Account? = null) {
		val dialog = AccountDialog(accountService, account, ::refreshAccounts)
		dialog.addOpenedChangeListener { event ->
			if (!event.isOpened) remove(dialog)
		}
		add(dialog)
		dialog.open()
	}

	private fun refreshAccounts() {
		grid.setItems(accountService.listAccounts())
	}
}
