package dev.cwd.accountpal.transactions.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.checkbox.Checkbox
import dev.cwd.accountpal.imports.Approval
import dev.cwd.accountpal.imports.Draft
import dev.cwd.accountpal.mobile.TransactionForm
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.combobox.ComboBox
import com.vaadin.flow.component.datepicker.DatePicker
import com.vaadin.flow.component.dialog.Dialog
import com.vaadin.flow.component.formlayout.FormLayout
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.component.notification.Notification
import com.vaadin.flow.component.notification.NotificationVariant
import com.vaadin.flow.component.textfield.BigDecimalField
import com.vaadin.flow.component.textfield.TextArea
import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.transactions.Transaction
import dev.cwd.accountpal.transactions.TransactionService
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

internal class TransactionDialog(
	private val transactionService: TransactionService,
	accounts: List<Account>,
	private val original: Transaction?,
	private val onSaved: () -> Unit,
	private val draft: Draft? = null,
	private val onApprove: ((Approval) -> Unit)? = null,
) : Dialog() {
	private val date = DatePicker("Date").apply {
		locale = Locale.ENGLISH
		i18n = DatePicker.DatePickerI18n().setDateFormats(TRANSACTION_DATE_PATTERN, "dd/MM/yyyy")
		isRequired = true
		errorMessage = "Enter a valid date."
		value = original?.date ?: draft?.date ?: LocalDate.now()
	}
	private val amount = BigDecimalField("Amount").apply {
		locale = Locale.forLanguageTag("en-IN")
		setPrefixComponent(Span("₹"))
		isRequired = true
		errorMessage = "Enter an amount."
		(original?.amountInPaisa ?: draft?.amountInPaisa)?.let { value = BigDecimal.valueOf(it, 2) }
	}
	private val creditAccount = createAccountPicker("Credit account", accounts, original?.creditAccountId ?: draft?.creditAccountId, Account::canCredit)
	private val debitAccount = createAccountPicker("Debit account", accounts, original?.debitAccountId ?: draft?.debitAccountId, Account::canDebit)
	private val description = TextArea("Description").apply {
		placeholder = "Optional"
		value = original?.description ?: draft?.merchant.orEmpty()
	}
	private val remember = Checkbox("Remember these account choices", true)
	private val confirm = Checkbox("This is a separate expense with the same date and amount")
	private val error = Paragraph().apply {
		addClassName("form-error")
		element.setAttribute("role", "alert")
		isVisible = false
	}

	init {
		headerTitle = if (original == null) "Add transaction" else "Edit transaction"
		width = "min(36rem, calc(100vw - 2rem))"
		isCloseOnOutsideClick = false
		val form = FormLayout(date, amount, creditAccount, debitAccount, description).apply {
			setResponsiveSteps(FormLayout.ResponsiveStep("0", 1), FormLayout.ResponsiveStep("400px", 2))
			setColspan(description, 2)
		}
		if (draft != null) {
			headerTitle = "Review expense"
			add(Paragraph(listOfNotNull(draft.source, draft.merchant).joinToString(" → ")))
			if (draft.duplicate) add(Paragraph("Possible duplicate in your ledger.").apply { addClassName("form-error") })
		}
		add(form)
		if (draft != null) {
			remember.isVisible = draft.source != null || draft.merchant != null
			confirm.isVisible = draft.duplicate
			add(remember, confirm)
		}
		add(error)

		val cancel = Button("Cancel") { close() }
		val save = Button(if (draft == null) "Save transaction" else "Approve expense") { saveTransaction() }.apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
		}
		footer.add(cancel, save)
		limitAmountDecimalPlaces()
	}

	private fun limitAmountDecimalPlaces() {
		amount.element.executeJs(
			"""
			const allowedAmount = /^[+-]?[0-9]*(?:\.[0-9]{0,2})?${'$'}/;
			let previousValue = '';
			let selectionStart = 0;
			let selectionEnd = 0;

			this.addEventListener('beforeinput', event => {
				const input = event.target;
				if (!(input instanceof HTMLInputElement)) return;
				previousValue = input.value;
				selectionStart = input.selectionStart;
				selectionEnd = input.selectionEnd;
			}, true);

			// Restore rejected edits before Vaadin reads the input.
			this.addEventListener('input', event => {
				const input = event.target;
				if (!(input instanceof HTMLInputElement)) return;
				if (allowedAmount.test(input.value)) {
					previousValue = input.value;
					return;
				}
				input.value = previousValue;
				input.setSelectionRange(selectionStart, selectionEnd);
			}, true);
			""".trimIndent()
		)
	}

	private fun createAccountPicker(
		label: String,
		accounts: List<Account>,
		originalAccountId: UUID?,
		canUseAccount: (Account) -> Boolean,
	): ComboBox<Account> {
		val choices = accounts.filter { canUseAccount(it) || it.id == originalAccountId }
		return ComboBox<Account>(label).apply {
			setItems(choices)
			setItemLabelGenerator(Account::name)
			value = choices.firstOrNull { it.id == originalAccountId }
			isRequired = true
			errorMessage = "Choose an account."
			if (choices.isEmpty()) helperText = "Enable an account for this side on the Accounts page."
		}
	}

	private fun saveTransaction() {
		if (!isOpened) return
		val selectedDate = date.value
		val enteredAmount = amount.value
		val selectedCreditAccount = creditAccount.value
		val selectedDebitAccount = debitAccount.value

		date.isInvalid = selectedDate == null || date.isInvalid
		amount.isInvalid = enteredAmount == null || amount.isInvalid
		creditAccount.isInvalid = selectedCreditAccount == null
		debitAccount.isInvalid = selectedDebitAccount == null
		if (selectedDate == null || enteredAmount == null || selectedCreditAccount == null || selectedDebitAccount == null ||
			date.isInvalid || amount.isInvalid) {
			showError("Check the date, amount, and both accounts.")
			return
		}

		if (enteredAmount.scale() > 2) {
			showError("Enter an amount with up to two decimal places.")
			return
		}

		val amountInPaisa = try {
			enteredAmount.multiply(BigDecimal.valueOf(100)).longValueExact()
		} catch (_: ArithmeticException) {
			showError("Enter an amount within the supported range.")
			return
		}

		try {
			if (draft != null) {
				val entry = TransactionForm(selectedDate, amountInPaisa, selectedCreditAccount.id, selectedDebitAccount.id, description.value)
				requireNotNull(onApprove)(Approval(entry, remember.value, confirm.value))
			} else if (original == null) {
				transactionService.addTransaction(
					selectedDate, amountInPaisa, selectedCreditAccount.id, selectedDebitAccount.id, description.value,
				)
			} else {
				transactionService.updateTransaction(
					original, selectedDate, amountInPaisa, selectedCreditAccount.id, selectedDebitAccount.id, description.value,
				)
			}
		} catch (exception: IllegalArgumentException) {
			if (draft != null) confirm.isVisible = true
			showError(exception.message ?: "Check the transaction details.")
			return
		}

		close()
		onSaved()
		Notification.show("Transaction saved", 3000, Notification.Position.BOTTOM_END)
			.addThemeVariants(NotificationVariant.SUCCESS)
	}

	private fun showError(message: String) {
		error.text = message
		error.isVisible = true
	}
}
