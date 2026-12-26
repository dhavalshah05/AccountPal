package dev.cwd.accountpal.transactions.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.confirmdialog.ConfirmDialog
import com.vaadin.flow.component.datepicker.DatePicker
import com.vaadin.flow.component.grid.ColumnTextAlign
import com.vaadin.flow.component.grid.Grid
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.component.icon.VaadinIcon
import com.vaadin.flow.component.notification.Notification
import com.vaadin.flow.component.notification.NotificationVariant
import com.vaadin.flow.component.orderedlayout.FlexComponent
import com.vaadin.flow.component.orderedlayout.HorizontalLayout
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.layout.ui.AccountPalLayout
import dev.cwd.accountpal.transactions.Transaction
import dev.cwd.accountpal.transactions.TransactionService
import jakarta.annotation.security.PermitAll
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale
import java.util.UUID

private const val END_DATE_TOO_EARLY = "End date must be on or after start date."

@PermitAll
@Route(value = "transactions", layout = AccountPalLayout::class)
@PageTitle("Transactions | AccountPal")
class TransactionsView(
	private val transactionService: TransactionService,
	private val accountService: AccountService,
) : Div(), BeforeEnterObserver {
	private val rupeeFormat = RupeeFormatter()
	private val transactionCount = Paragraph().apply {
		addClassName("transaction-count")
		element.setAttribute("aria-live", "polite")
	}
	private val startDate = createDatePicker("Start date")
	private val endDate = createDatePicker("End date").apply {
		i18n = i18n.setMinErrorMessage(END_DATE_TOO_EARLY)
	}
	private val rangeError = Paragraph().apply {
		addClassName("form-error")
		element.setAttribute("role", "alert")
		isVisible = false
	}
	private var appliedStartDate: LocalDate? = null
	private var appliedEndDate: LocalDate? = null
	private val grid = createGrid()

	init {
		startDate.addValueChangeListener { endDate.min = it.value }
		add(createContent())
	}

	override fun beforeEnter(event: BeforeEnterEvent) = refreshTransactions()

	private fun createContent(): Main {
		val addTransaction = Button("Add transaction", VaadinIcon.PLUS.create()).apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
			addClickListener { openTransactionDialog() }
		}
		val heading = Div(H1("Transactions"), addTransaction).apply { addClassName("page-heading") }
		val scrollHint = Paragraph("Scroll horizontally to see all columns.").apply { addClassName("table-scroll-hint") }
		return Main(heading, createDateFilter(), scrollHint, grid).apply { addClassName("page-content") }
	}

	private fun createDateFilter(): Div {
		val dates = Div(startDate, endDate).apply {
			addClassName("transaction-date-fields")
			element.setAttribute("role", "group")
			element.setAttribute("aria-label", "Transaction date range")
		}
		val apply = Button("Apply") { applyDateRange() }.apply { element.setAttribute("aria-label", "Apply date range") }
		val clear = Button("Clear") { clearDateRange() }.apply {
			addThemeVariants(ButtonVariant.TERTIARY)
			element.setAttribute("aria-label", "Clear dates")
		}
		val actions = HorizontalLayout(apply, clear).apply { isSpacing = false }
		val controls = Div(dates, actions, transactionCount).apply { addClassName("transaction-filter-controls") }
		return Div(controls, rangeError).apply { addClassName("transaction-filter") }
	}

	private fun createDatePicker(label: String): DatePicker {
		return DatePicker(label).apply {
			locale = Locale.ENGLISH
			placeholder = "Any date"
			i18n = DatePicker.DatePickerI18n()
				.setDateFormats(TRANSACTION_DATE_PATTERN, "dd/MM/yyyy")
				.setBadInputErrorMessage("Enter a valid date.")
		}
	}

	private fun applyDateRange() {
		rangeError.isVisible = false
		if (startDate.isInvalid || endDate.isInvalid) return

		val start = startDate.value
		val end = endDate.value
		if (start != null && end != null && end.isBefore(start)) {
			showRangeError(END_DATE_TOO_EARLY)
			return
		}
		setDateRange(start, end)
	}

	private fun clearDateRange() {
		startDate.clear()
		endDate.clear()
		startDate.isInvalid = false
		endDate.isInvalid = false
		setDateRange(null, null)
	}

	private fun setDateRange(start: LocalDate?, end: LocalDate?) {
		appliedStartDate = start
		appliedEndDate = end
		rangeError.isVisible = false
		refreshTransactions()
	}

	private fun showRangeError(message: String) {
		rangeError.text = message
		rangeError.isVisible = true
	}

	private fun openTransactionDialog(transaction: Transaction? = null) {
		val dialog = TransactionDialog(transactionService, accountService.listAccounts(), transaction, ::refreshTransactions)
		dialog.addOpenedChangeListener { event ->
			if (!event.isOpened) remove(dialog)
		}
		add(dialog)
		dialog.open()
	}

	private fun refreshTransactions() {
		val transactions = transactionService.listTransactions(appliedStartDate, appliedEndDate)
		val hasDateRange = appliedStartDate != null || appliedEndDate != null
		grid.setEmptyStateText(if (hasDateRange) "No transactions in this date range." else "No transactions yet.")
		grid.setItems(transactions)
		transactionCount.text = if (transactions.size == 1) "1 transaction" else "${transactions.size} transactions"
	}

	private fun editTransaction(id: UUID) {
		val transaction = transactionService.findTransaction(id)
		if (transaction == null) {
			refreshTransactions()
			Notification.show("This transaction could not be found.")
		} else {
			openTransactionDialog(transaction)
		}
	}

	private fun confirmDelete(transaction: Transaction) {
		ConfirmDialog().apply {
			setHeader("Delete transaction?")
			val amount = rupeeFormat.format(transaction.amountInPaisa)
			val date = transactionDateFormat.format(transaction.date)
			setText("Remove the $amount transaction dated $date from its account ledgers?")
			setCancelable(true)
			setConfirmText("Delete")
			setConfirmButtonTheme("error primary")
			addConfirmListener { deleteTransaction(transaction) }
			open()
		}
	}

	private fun deleteTransaction(transaction: Transaction) {
		val deletedAt = try {
			transactionService.deleteTransaction(transaction)
		} catch (exception: IllegalArgumentException) {
			refreshTransactions()
			Notification.show(exception.message ?: "Could not delete this transaction.")
				.addThemeVariants(NotificationVariant.ERROR)
			return
		}
		refreshTransactions()
		showDeleteUndo(transaction.id, deletedAt)
	}

	private fun showDeleteUndo(id: UUID, deletedAt: OffsetDateTime) {
		val notification = Notification().apply {
			position = Notification.Position.BOTTOM_END
			duration = 0
		}
		val undo = Button("Undo") {
			val restored = transactionService.restoreTransaction(id, deletedAt)
			notification.close()
			refreshTransactions()
			Notification.show(if (restored) "Transaction restored" else "This deletion is no longer available to undo.")
		}.apply { addThemeVariants(ButtonVariant.TERTIARY) }
		val dismiss = Button("Dismiss") { notification.close() }.apply { addThemeVariants(ButtonVariant.TERTIARY) }
		notification.add(HorizontalLayout(Span("Transaction deleted"), undo, dismiss).apply {
			alignItems = FlexComponent.Alignment.CENTER
		})
		notification.open()
	}

	private fun createTransactionActions(transaction: Transaction): HorizontalLayout {
		val edit = Button("Edit") { editTransaction(transaction.id) }.apply {
			addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL)
			element.setAttribute("aria-label", "Edit transaction")
		}
		val delete = Button("Delete") { confirmDelete(transaction) }.apply {
			addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL, ButtonVariant.ERROR)
			element.setAttribute("aria-label", "Delete transaction")
		}
		return HorizontalLayout(edit, delete).apply { isSpacing = false }
	}

	private fun createGrid(): Grid<Transaction> {
		return Grid(Transaction::class.java, false).apply {
			addClassName("page-grid")
			element.setAttribute("aria-label", "Transactions")
			setAllRowsVisible(true)
			setSelectionMode(Grid.SelectionMode.NONE)
			addColumn { transactionDateFormat.format(it.date) }.setHeader("Date").setWidth("136px").setFlexGrow(0)
			addColumn { rupeeFormat.format(it.amountInPaisa) }.setHeader("Credit")
				.setWidth("132px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn(Transaction::creditAccountName).setHeader("Credit account").setWidth("154px").setFlexGrow(0)
			addColumn { rupeeFormat.format(it.amountInPaisa) }.setHeader("Debit")
				.setWidth("132px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn(Transaction::debitAccountName).setHeader("Debit account").setWidth("154px").setFlexGrow(0)
			addColumn(Transaction::description).setHeader("Description").setWidth("240px").setFlexGrow(1)
			addComponentColumn(::createTransactionActions).setHeader("Actions")
				.setWidth("160px").setFlexGrow(0).setFrozenToEnd(true)
		}
	}
}
