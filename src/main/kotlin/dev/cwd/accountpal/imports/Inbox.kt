package dev.cwd.accountpal.imports

import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.mobile.TransactionForm
import dev.cwd.accountpal.security.CurrentLedgerUser
import dev.cwd.accountpal.transactions.TransactionService
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

class InboxProblem(val code: String, message: String) : RuntimeException(message)

data class IncomingSms(
	val owner: String,
	val text: String,
	val received: LocalDate,
	val receivedAtMillis: Long? = null,
)
data class Approval(val entry: TransactionForm, val remember: Boolean, val confirmDuplicate: Boolean)
data class Mapping(val id: UUID, val kind: String, val label: String, val accountId: UUID)
data class MappingChange(val accountId: UUID?)
data class Draft(
	val id: UUID, val date: LocalDate, val amountInPaisa: Long?, val source: String?, val merchant: String?,
	val creditAccountId: UUID?, val debitAccountId: UUID?, val duplicate: Boolean, val retrying: Boolean,
	val readyForReview: Boolean,
)
data class InboxContents(val drafts: List<Draft>, val mappings: List<Mapping>)

@Service
class Inbox(
	private val db: JdbcClient,
	private val user: CurrentLedgerUser,
	private val cipher: SmsCipher,
	private val accounts: AccountService,
	private val transactions: TransactionService,
	@Value("\${accountpal.sms.enabled:false}") private val enabled: Boolean,
) {
	fun receive(sms: IncomingSms): Map<String, Boolean> {
		val owner = user.googleId()
		if (owner != sms.owner) throw InboxProblem("OWNER_MISMATCH", "Sign in with the original account.")
		if (!enabled) throw InboxProblem("SMS_IMPORT_DISABLED", "SMS import is disabled.")
		val ref = SmsPrivacy.paymentRef(sms.text)?.let { SmsPrivacy.digest(owner, it) }
		val receipt = if (ref == null) sms.receivedAtMillis?.takeIf { it > 0 } else null
		// A manual share has no timestamp, so also check for a prior live copy.
		val count = db.sql("""
			INSERT INTO accountpal.sms_imports(user_id,fingerprint,payment_ref,received_date,payload,received_at_millis)
			SELECT :owner,:hash,:ref,:received,:payload,:receipt
			WHERE :hasReceipt OR NOT EXISTS (
				SELECT 1 FROM accountpal.sms_imports WHERE user_id=:owner AND fingerprint=:hash
			)
			ON CONFLICT DO NOTHING
		""").param("owner", owner).param("hash", SmsPrivacy.digest(owner, sms.text))
			.param("ref", ref).param("received", sms.received)
			.param("receipt", receipt).param("hasReceipt", receipt != null)
			.param("payload", cipher.encrypt(owner, SmsPrivacy.redact(sms.text))).update()
		return mapOf("accepted" to (count == 1))
	}

	fun list(): InboxContents {
		val owner = user.googleId()
		val mappings = db.sql("SELECT * FROM accountpal.sms_mappings WHERE user_id=? ORDER BY kind,label")
			.param(owner).query { rs, _ ->
				Mapping(rs.getObject("id", UUID::class.java), rs.getString("kind"), rs.getString("label"),
					rs.getObject("account_id", UUID::class.java))
			}.list()
		val accountsById = accounts.listAccounts().associateBy { it.id }
		fun suggested(kind: String, label: String?): UUID? {
			val mapping = mappings.find { it.kind == kind && it.label == label?.uppercase() } ?: return null
			val account = accountsById[mapping.accountId] ?: return null
			return account.id.takeIf { if (kind == "SOURCE") account.canCredit else account.canDebit }
		}
		val drafts = db.sql("""
			SELECT i.*, EXISTS (SELECT 1 FROM accountpal.transactions t WHERE t.user_id=i.user_id
				AND t.deleted_at IS NULL AND t.transaction_date=i.expense_date AND t.amount_in_paisa=i.amount) AS duplicate
			FROM accountpal.sms_imports i WHERE user_id=? AND status IN ('QUEUED','REVIEW') ORDER BY created_at DESC
		""").param(owner).query { rs, _ ->
			val source = rs.getString("source")
			val merchant = rs.getString("merchant")
			Draft(rs.getObject("id", UUID::class.java),
				rs.getObject("expense_date", LocalDate::class.java) ?: rs.getObject("received_date", LocalDate::class.java),
				rs.getObject("amount", Long::class.javaObjectType), source, merchant,
				suggested("SOURCE", source), suggested("MERCHANT", merchant), rs.getBoolean("duplicate"),
				rs.getBoolean("retrying"), rs.getString("status") == "REVIEW")
		}.list()
		return InboxContents(drafts, mappings)
	}

	private fun remember(kind: String, label: String?, account: UUID) {
		if (label.isNullOrBlank()) return
		db.sql("""INSERT INTO accountpal.sms_mappings(user_id,kind,label,account_id) VALUES (?,?,?,?)
			ON CONFLICT (user_id,kind,label) DO UPDATE SET account_id=excluded.account_id""")
			.params(user.googleId(), kind, label.uppercase(), account).update()
	}

	@Transactional
	fun approve(id: UUID, approval: Approval) {
		val owner = user.googleId()
		val row = db.sql("""SELECT source,merchant FROM accountpal.sms_imports
			WHERE id=? AND user_id=? AND status='REVIEW' FOR UPDATE""")
			.params(id, owner).query { rs, _ -> rs.getString(1) to rs.getString(2) }.optional()
		if (row.isEmpty) throw InboxProblem("DRAFT_UNAVAILABLE", "This expense is no longer available. Refresh your inbox.")
		val entry = approval.entry
		if (!approval.confirmDuplicate) {
			val exists = db.sql("""SELECT EXISTS (SELECT 1 FROM accountpal.transactions
				WHERE user_id=? AND transaction_date=? AND amount_in_paisa=? AND deleted_at IS NULL)""")
				.params(owner, entry.date, entry.amountInPaisa).query(Boolean::class.java).single()
			if (exists) throw InboxProblem("DUPLICATE_EXPENSE", "Same date and amount already entered. Confirm this is a separate expense.")
		}
		transactions.addTransaction(entry.date, entry.amountInPaisa, entry.creditAccountId, entry.debitAccountId, entry.description)
		if (approval.remember) {
			remember("SOURCE", row.get().first, entry.creditAccountId)
			remember("MERCHANT", row.get().second, entry.debitAccountId)
		}
		finish(id, "APPROVED")
	}

	fun ignore(id: UUID) = finish(id, "IGNORED")

	private fun finish(id: UUID, status: String) {
		val changed = db.sql("""UPDATE accountpal.sms_imports SET status=?, payload=NULL, source=NULL, merchant=NULL,
			amount=NULL, expense_date=NULL WHERE id=? AND user_id=? AND status IN ('QUEUED','REVIEW')""")
			.params(status, id, user.googleId()).update()
		if (changed != 1) throw InboxProblem("DRAFT_UNAVAILABLE", "This alert was already handled. Refresh your inbox.")
	}

	fun retry(id: UUID) {
		val changed = db.sql("""UPDATE accountpal.sms_imports SET retrying=false,next_attempt=now()
			WHERE id=? AND user_id=? AND status='QUEUED' AND retrying""").params(id, user.googleId()).update()
		if (changed != 1) throw InboxProblem("DRAFT_UNAVAILABLE", "Refresh your inbox to see the latest expense.")
	}

	@Transactional
	fun changeMapping(id: UUID, account: UUID?) {
		val owner = user.googleId()
		if (account == null) {
			val deleted = db.sql("DELETE FROM accountpal.sms_mappings WHERE id=? AND user_id=?").params(id, owner).update()
			if (deleted == 0) throw InboxProblem("MAPPING_UNAVAILABLE", "Mapping no longer exists.")
			return
		}
		val kind = db.sql("SELECT kind FROM accountpal.sms_mappings WHERE id=? AND user_id=?")
			.params(id, owner).query(String::class.java).optional()
		if (kind.isEmpty) throw InboxProblem("MAPPING_UNAVAILABLE", "Mapping no longer exists.")
		if (kind.get() == "SOURCE") accounts.validateTransactionAccounts(account, null)
		else accounts.validateTransactionAccounts(null, account)
		db.sql("UPDATE accountpal.sms_mappings SET account_id=? WHERE id=? AND user_id=?")
			.params(account, id, owner).update()
	}
}
