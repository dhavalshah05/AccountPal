package dev.cwd.accountpal.accounts.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.datepicker.DatePicker
import com.vaadin.flow.component.grid.ColumnTextAlign
import com.vaadin.flow.component.grid.Grid
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.H2
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.HasDynamicTitle
import com.vaadin.flow.router.QueryParameters
import com.vaadin.flow.router.Route
import com.vaadin.flow.router.RouterLink
import com.vaadin.flow.server.VaadinSession
import dev.cwd.accountpal.accounts.AccountLedger
import dev.cwd.accountpal.accounts.AccountLedgerEntry
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.home.ui.DashboardSelection
import dev.cwd.accountpal.home.ui.DashboardView
import dev.cwd.accountpal.layout.ui.AccountPalLayout
import dev.cwd.accountpal.transactions.TransactionService
import dev.cwd.accountpal.transactions.ui.RupeeFormatter
import dev.cwd.accountpal.transactions.ui.TRANSACTION_DATE_PATTERN
import jakarta.annotation.security.PermitAll
import dev.cwd.accountpal.transactions.ui.transactionDateFormat
import java.util.Locale

internal const val LEDGER_ACCOUNT_PARAMETER = "account"

@PermitAll
@Route(value = "accounts/ledger", layout = AccountPalLayout::class)
class AccountLedgerView(
	private val accountService: AccountService,
	private val transactionService: TransactionService,
) : Main(), BeforeEnterObserver, HasDynamicTitle {
	private var ledger = AccountLedger(emptyList())
	private val rupeeFormat = RupeeFormatter()
	private val accountTitle = H1()
	private val status = Span("Disabled").apply { addClassName("account-status") }
	private val missing = Paragraph("Choose an account from the Accounts page.")
	private val startDate = createDatePicker("Start date")
	private val endDate = createDatePicker("End date")
	private val appliedPeriod = Span()
	private val creditTotal = Span()
	private val debitTotal = Span()
	private val netTotal = Span()
	private val rangeError = Paragraph().apply {
		addClassName("form-error")
		element.setAttribute("role", "alert")
		isVisible = false
	}
	private val grid = createGrid()
	private val accountSummary = createSummary()
	private val dashboardSummary = Div().apply { addClassName("ledger-summary") }
	private val details = Div(accountSummary, dashboardSummary, createHistory())
	private val back = RouterLink().apply { addClassName("account-ledger-link") }

	init {
		addClassName("page-content")
		val heading = Div(accountTitle, status).apply { addClassNames("page-heading", "ledger-heading") }
		add(back, heading, missing, details)
	}

	override fun getPageTitle(): String = "${accountTitle.text} | AccountPal"

	override fun beforeEnter(event: BeforeEnterEvent) {
		val query = event.location.queryParameters
		val selection = DashboardSelection.read(query)
		setBackLink(selection)
		val name = query.parameters[LEDGER_ACCOUNT_PARAMETER]?.singleOrNull()
		val account = name?.let(accountService::findAccount)
		missing.isVisible = account == null
		details.isVisible = account != null
		status.isVisible = account?.enabled == false
		accountTitle.text = account?.name ?: "Account not found"
		if (account == null) return

		ledger = transactionService.getAccountLedger(account.id)
		accountSummary.isVisible = selection == null
		dashboardSummary.isVisible = selection != null
		if (selection != null) {
			showDashboardLedger(selection.range)
			return
		}
		grid.setItems(ledger.entries)
		grid.setEmptyStateText("No transactions for this account yet.")
		val range = VaadinSession.getCurrent().getAttribute(LedgerDateRange::class.java) ?: LedgerDateRange()
		startDate.value = range.start
		endDate.value = range.end
		rangeError.isVisible = false
		showTotals(range)
	}

	private fun setBackLink(selection: DashboardSelection?) {
		if (selection == null) {
			back.text = "← Accounts"
			back.setRoute(AccountsView::class.java)
			back.setQueryParameters(QueryParameters.empty())
		} else {
			back.text = "← Dashboard"
			back.setRoute(DashboardView::class.java)
			back.setQueryParameters(selection.parameters())
		}
	}

	private fun showDashboardLedger(range: LedgerDateRange) {
		val opening = ledger.openingBalance(range)
		val totals = ledger.totals(range)
		val cards = Div(
			totalCard("Opening balance", Span(rupeeFormat.balance(opening))),
			totalCard("Total Debit", Span(rupeeFormat.format(totals.debitInPaisa))),
			totalCard("Total Credit", Span(rupeeFormat.format(totals.creditInPaisa))),
			totalCard("Closing balance", Span(rupeeFormat.balance(opening + totals.netInPaisa))),
		).apply { addClassName("ledger-total-cards") }
		val period = if (range.start != null && range.end != null) {
			"${transactionDateFormat.format(range.start)} – ${transactionDateFormat.format(range.end)}"
		} else {
			"Lifetime"
		}
		dashboardSummary.removeAll()
		dashboardSummary.add(H2(period), cards)
		grid.setItems(ledger.entries.filter { range.includes(it.date) })
		grid.setEmptyStateText("No transactions in this period.")
	}

	private fun createSummary(): Div {
		val apply = Button("Apply date range") { applyDateRange() }.apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
		}
		val clear = Button("Clear dates") { clearDates() }.apply { addThemeVariants(ButtonVariant.TERTIARY) }
		val fields = Div(startDate, endDate, apply, clear).apply { addClassName("ledger-date-fields") }
		val summary = Div(
			appliedPeriod,
			Div(
				totalCard("Total Credit", creditTotal),
				totalCard("Total Debit", debitTotal),
				totalCard("Net (Debit − Credit)", netTotal),
			).apply { addClassName("ledger-total-cards") },
		).apply {
			addClassName("ledger-totals")
			element.setAttribute("aria-live", "polite")
		}
		val hint = Paragraph("This date range applies to totals across all accounts.")
		return Div(H2("Totals"), hint, fields, rangeError, summary).apply { addClassName("ledger-summary") }
	}

	private fun totalCard(label: String, amount: Span): Div {
		amount.addClassName("ledger-total-amount")
		return Div(Span(label), amount).apply { addClassName("ledger-total-card") }
	}

	private fun createHistory(): Div {
		val hint = Paragraph("Scroll horizontally to see all columns.").apply { addClassName("table-scroll-hint") }
		return Div(H2("Transactions"), hint, grid).apply { addClassName("ledger-history") }
	}

	private fun createDatePicker(label: String): DatePicker {
		return DatePicker(label).apply {
			locale = Locale.ENGLISH
			i18n = DatePicker.DatePickerI18n().setDateFormats(TRANSACTION_DATE_PATTERN, "dd/MM/yyyy")
		}
	}

	private fun applyDateRange() {
		if (startDate.isInvalid || endDate.isInvalid) {
			showRangeError("Enter valid dates.")
			return
		}
		val range = try {
			LedgerDateRange(startDate.value, endDate.value)
		} catch (exception: IllegalArgumentException) {
			showRangeError(exception.message ?: "Check the date range.")
			return
		}
		saveRange(range)
	}

	private fun showRangeError(message: String) {
		rangeError.text = message
		rangeError.isVisible = true
	}

	private fun clearDates() {
		startDate.clear()
		endDate.clear()
		startDate.isInvalid = false
		endDate.isInvalid = false
		saveRange(LedgerDateRange())
	}

	private fun saveRange(range: LedgerDateRange) {
		VaadinSession.getCurrent().setAttribute(LedgerDateRange::class.java, range)
		rangeError.isVisible = false
		showTotals(range)
	}

	private fun showTotals(range: LedgerDateRange) {
		val totals = ledger.totals(range)
		val start = range.start?.let(transactionDateFormat::format)
		val end = range.end?.let(transactionDateFormat::format)
		appliedPeriod.text = when {
			start != null && end != null -> "$start – $end"
			start != null -> "From $start"
			end != null -> "Through $end"
			else -> "All dates"
		}
		creditTotal.text = rupeeFormat.format(totals.creditInPaisa)
		debitTotal.text = rupeeFormat.format(totals.debitInPaisa)
		netTotal.text = rupeeFormat.format(totals.netInPaisa)
	}

	private fun createGrid(): Grid<AccountLedgerEntry> {
		return Grid(AccountLedgerEntry::class.java, false).apply {
			addClassName("page-grid")
			element.setAttribute("aria-label", "Account transactions")
			setAllRowsVisible(true)
			setSelectionMode(Grid.SelectionMode.NONE)
			setEmptyStateText("No transactions for this account yet.")
			addColumn { transactionDateFormat.format(it.date) }.setHeader("Date").setWidth("136px").setFlexGrow(0)
			addColumn { it.creditInPaisa?.let(rupeeFormat::format).orEmpty() }.setHeader("Credit")
				.setWidth("144px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn { it.debitInPaisa?.let(rupeeFormat::format).orEmpty() }.setHeader("Debit")
				.setWidth("144px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn(AccountLedgerEntry::description).setHeader("Description").setWidth("220px")
			addColumn(AccountLedgerEntry::otherAccount).setHeader("Other Account").setWidth("154px")
		}
	}
}
