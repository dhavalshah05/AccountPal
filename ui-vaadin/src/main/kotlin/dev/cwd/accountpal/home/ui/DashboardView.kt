package dev.cwd.accountpal.home.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.datepicker.DatePicker
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.H2
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.component.icon.VaadinIcon
import com.vaadin.flow.component.select.Select
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import com.vaadin.flow.router.RouterLink
import dev.cwd.accountpal.accounts.AccountBalance
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.accounts.ui.AccountLedgerView
import dev.cwd.accountpal.accounts.ui.AccountsView
import dev.cwd.accountpal.layout.ui.AccountPalLayout
import dev.cwd.accountpal.transactions.ui.RupeeFormatter
import dev.cwd.accountpal.transactions.ui.TRANSACTION_DATE_PATTERN
import dev.cwd.accountpal.transactions.ui.transactionDateFormat
import jakarta.annotation.security.PermitAll
import java.util.Locale
import org.springframework.dao.DataAccessException

private enum class BalanceOrder(val label: String, val order: Comparator<AccountBalance>) {
	NAME_ASC("Name A–Z", compareBy(String.CASE_INSENSITIVE_ORDER, AccountBalance::name)),
	NAME_DESC("Name Z–A", NAME_ASC.order.reversed()),
	BALANCE_DESC("Highest balance", compareByDescending(AccountBalance::netInPaisa)),
	BALANCE_ASC("Lowest balance", compareBy(AccountBalance::netInPaisa)),
}

@PermitAll
@Route(value = "dashboard", layout = AccountPalLayout::class)
@PageTitle("Dashboard | AccountPal")
class DashboardView(private val accountService: AccountService) : Main(), BeforeEnterObserver {
	private val money = RupeeFormatter()
	private var applied = DashboardSelection.thisMonth()
	private var balances = emptyList<AccountBalance>()
	private val periodButtons = DashboardPeriod.entries.associateWith { period ->
		Button(period.label) { selectPeriod(period) }.apply { addClassName("period-button") }
	}
	private val start = datePicker("Start date")
	private val end = datePicker("End date")
	private val error = Paragraph().apply {
		addClassName("form-error")
		element.setAttribute("role", "alert")
		isVisible = false
	}
	private val customFields = createRangeEditor()
	private val asOf = Paragraph().apply {
		addClassName("dashboard-date")
		element.setAttribute("aria-live", "polite")
	}
	private val summary = Div()
	private val cards = Div().apply { addClassName("balance-cards") }
	private val sort = Select<BalanceOrder>().apply {
		setItems(BalanceOrder.entries)
		setItemLabelGenerator { it.label }
		setAriaLabel("Sort accounts")
		value = BalanceOrder.NAME_ASC
		addClassName("balance-sort")
		addValueChangeListener { renderCards() }
	}

	init {
		addClassNames("page-content", "dashboard")
		val periods = Div(*periodButtons.values.toTypedArray()).apply {
			addClassName("period-switch")
			element.setAttribute("role", "group")
			element.setAttribute("aria-label", "Balance period")
		}
		val heading = Div(Div(H1("Dashboard"), asOf), periods).apply { addClassNames("page-heading", "dashboard-heading") }
		val accounts = Div(H2("Accounts"), sort).apply { addClassName("dashboard-accounts-heading") }
		add(heading, customFields, summary, accounts, cards)
	}

	override fun beforeEnter(event: BeforeEnterEvent) {
		applied = DashboardSelection.read(event.location.queryParameters) ?: DashboardSelection.thisMonth()
		if (applied.period == DashboardPeriod.CUSTOM) {
			openRangeEditor(applied.range)
		} else {
			setEditorVisible(false)
		}
		periodButtons.forEach { (period, button) ->
			button.element.setAttribute("aria-pressed", (period == applied.period).toString())
		}
		loadReport()
	}

	private fun loadReport() {
		val range = applied.range
		asOf.text = range.end?.let { "Closing balances as of ${transactionDateFormat.format(it)}" }
			?: "Closing balances across all dates"
		summary.removeAll()
		cards.removeAll()
		try {
			val report = accountService.summary(range)
			summary.add(FinancialSummaryPanel(report, range))
			balances = report.balances
			sort.isVisible = balances.size > 1
			renderCards()
		} catch (error: DataAccessException) {
			balances = emptyList()
			sort.isVisible = false
			summary.add(Paragraph("Could not load the report."), Button("Try again") { loadReport() })
		}
	}

	private fun selectPeriod(period: DashboardPeriod) {
		if (period == applied.period) return
		when (period) {
			DashboardPeriod.THIS_MONTH -> showSelection(DashboardSelection.thisMonth())
			DashboardPeriod.LIFETIME -> showSelection(DashboardSelection(period, LedgerDateRange()))
			DashboardPeriod.CUSTOM -> clearCustomRange()
		}
	}

	private fun createRangeEditor(): Div {
		val apply = Button("Apply range") { applyCustomRange() }.apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
		}
		val clear = Button("Clear") { clearCustomRange() }
		val actions = Div(apply, clear).apply { addClassName("range-actions") }
		return Div(start, end, actions, error).apply {
			setId("dashboard-range")
			addClassName("dashboard-range")
		}
	}

	private fun setEditorVisible(visible: Boolean) {
		customFields.isVisible = visible
		error.isVisible = false
		val button = periodButtons.getValue(DashboardPeriod.CUSTOM)
		button.element.setAttribute("aria-expanded", visible.toString())
		button.element.setAttribute("aria-controls", "dashboard-range")
	}

	private fun clearCustomRange() {
		val empty = DashboardSelection(DashboardPeriod.CUSTOM, LedgerDateRange())
		if (applied == empty) {
			openRangeEditor(empty.range)
		} else {
			showSelection(empty)
		}
	}

	private fun openRangeEditor(range: LedgerDateRange) {
		start.value = range.start
		end.value = range.end
		start.isInvalid = false
		end.isInvalid = false
		setEditorVisible(true)
	}

	private fun applyCustomRange() {
		val first = start.value
		val last = end.value
		val message = when {
			start.isInvalid || end.isInvalid || first == null || last == null -> "Enter a valid start and end date."
			last < first -> "The end date must be on or after the start date."
			else -> null
		}
		if (message != null) {
			error.text = message
			error.isVisible = true
			return
		}
		showSelection(DashboardSelection(DashboardPeriod.CUSTOM, LedgerDateRange(first, last)))
	}

	private fun showSelection(selection: DashboardSelection) {
		if (selection == applied) {
			setEditorVisible(selection.period == DashboardPeriod.CUSTOM)
		} else {
			ui.orElseThrow().navigate(DashboardView::class.java, selection.parameters())
		}
	}

	private fun datePicker(label: String) = DatePicker(label).apply {
		locale = Locale.ENGLISH
		i18n = DatePicker.DatePickerI18n().setDateFormats(TRANSACTION_DATE_PATTERN, "dd/MM/yyyy")
	}

	private fun renderCards() {
		cards.removeAll()
		if (balances.isEmpty()) {
			cards.add(Div(Paragraph("No accounts yet."), RouterLink("Go to Accounts", AccountsView::class.java)).apply {
				addClassName("dashboard-empty")
			})
			return
		}
		balances.sortedWith(sort.value.order).forEach { cards.add(balanceCard(it)) }
	}

	private fun balanceCard(balance: AccountBalance): RouterLink {
		val name = Span(balance.name).apply { addClassName("balance-name") }
		val arrow = VaadinIcon.ANGLE_RIGHT.create().apply { element.setAttribute("aria-hidden", "true") }
		val heading = Div(name, arrow).apply { addClassName("balance-card-heading") }
		val amount = Span(money.balanceAmount(balance.netInPaisa)).apply { addClassName("balance-amount") }
		val value = Div(amount).apply { addClassName("balance-value") }
		val side = money.balanceSide(balance.netInPaisa)
		if (side.isNotEmpty()) {
			value.add(Span(side).apply { addClassNames("balance-side", "balance-" + side.lowercase()) })
		}
		return RouterLink("", AccountLedgerView::class.java).apply {
			setQueryParameters(applied.parameters(balance.name))
			addClassName("balance-card")
			add(heading, value)
		}
	}
}
