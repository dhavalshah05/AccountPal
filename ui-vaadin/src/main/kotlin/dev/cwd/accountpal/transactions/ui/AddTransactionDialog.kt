package dev.cwd.accountpal.transactions.ui

import com.vaadin.flow.component.button.Button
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
import dev.cwd.accountpal.transactions.TransactionService
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

internal class AddTransactionDialog(
	private val transactionService: TransactionService,
	accounts: List<Account>,
	private val onSaved: () -> Unit,
) : Dialog() {
	private val date = DatePicker("Date").apply {
		locale = Locale.ENGLISH
		i18n = DatePicker.DatePickerI18n().setDateFormats(TRANSACTION_DATE_PATTERN, "dd/MM/yyyy")
		isRequired = true
		errorMessage = "Enter a valid date."
		value = LocalDate.now()
	}
	private val amount = BigDecimalField("Amount").apply {
		locale = Locale.forLanguageTag("en-IN")
		setPrefixComponent(Span("₹"))
		isRequired = true
		errorMessage = "Enter an amount."
	}
	private val creditAccount = createAccountPicker("Credit account", accounts.filter(Account::canCredit))
	private val debitAccount = createAccountPicker("Debit account", accounts.filter(Account::canDebit))
	private val description = TextArea("Description").apply { placeholder = "Optional" }
	private val error = Paragraph().apply {
		addClassName("form-error")
		element.setAttribute("role", "alert")
		isVisible = false
	}

	init {
		headerTitle = "Add transaction"
		width = "min(36rem, calc(100vw - 2rem))"
		isCloseOnOutsideClick = false
		val form = FormLayout(date, amount, creditAccount, debitAccount, description).apply {
			setResponsiveSteps(FormLayout.ResponsiveStep("0", 1), FormLayout.ResponsiveStep("400px", 2))
			setColspan(description, 2)
		}
		val storageNote = Paragraph("Saved entries reset when the app restarts.").apply {
			addClassName("transaction-form-note")
		}
		add(form, error, storageNote)

		val cancel = Button("Cancel") { close() }
		val save = Button("Save transaction") { saveTransaction() }.apply {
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

	private fun createAccountPicker(label: String, accounts: List<Account>): ComboBox<String> {
		return ComboBox<String>(label).apply {
			setItems(accounts.map(Account::name))
			isRequired = true
			errorMessage = "Choose an account."
			if (accounts.isEmpty()) helperText = "Enable an account for this side on the Accounts page."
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
			transactionService.addTransaction(selectedDate, amountInPaisa, selectedCreditAccount, selectedDebitAccount, description.value)
		} catch (exception: IllegalArgumentException) {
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
