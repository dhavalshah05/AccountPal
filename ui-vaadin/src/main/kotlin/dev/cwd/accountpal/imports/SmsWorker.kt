package dev.cwd.accountpal.imports

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.UUID

private data class Job(val id: UUID, val owner: String, val bytes: ByteArray, val date: LocalDate, val attempt: Int)

@Component
class SmsWorker(private val db: JdbcClient, private val cipher: SmsCipher, private val ai: ExpenseExtractor) {
	// Lease a row without keeping a database transaction open during the model call.
	private fun claim() = db.sql("""
		UPDATE accountpal.sms_imports SET retrying=false, attempts=attempts+1, next_attempt=now()+interval '2 minutes'
		WHERE id=(SELECT id FROM accountpal.sms_imports WHERE status='QUEUED' AND next_attempt<=now()
			ORDER BY next_attempt FOR UPDATE SKIP LOCKED LIMIT 1)
		RETURNING id,user_id,payload,received_date,attempts
	""").query { rs, _ ->
		Job(rs.getObject(1, UUID::class.java), rs.getString(2), rs.getBytes(3),
			rs.getObject(4, LocalDate::class.java), rs.getInt(5))
	}.optional().orElse(null)

	fun processOne() {
		val job = claim() ?: return
		val expense = try {
			ai.extract(cipher.decrypt(job.owner, job.bytes), job.date)
		} catch (_: Exception) {
			// Provider errors and parsing exceptions can contain the SMS. Never log them.
			db.sql("""UPDATE accountpal.sms_imports SET retrying=true, next_attempt=now()+least(attempts*30,900)*interval '1 second'
				WHERE id=? AND status='QUEUED' AND attempts=?""").params(job.id, job.attempt).update()
			return
		}
		db.sql("""UPDATE accountpal.sms_imports SET status=:status, payload=NULL,
			expense_date=:date, amount=:amount, source=:source, merchant=:merchant
			WHERE id=:id AND status='QUEUED' AND attempts=:attempt""")
			.param("status", if (expense == null) "IGNORED" else "REVIEW")
			.param("date", expense?.date).param("amount", expense?.amount)
			.param("source", expense?.source).param("merchant", expense?.merchant)
			.param("id", job.id).param("attempt", job.attempt).update()
	}
}

@Component
@EnableScheduling
@ConditionalOnProperty(name = ["accountpal.sms.enabled"], havingValue = "true")
class SmsScheduler(private val worker: SmsWorker) {
	@Scheduled(fixedDelay = 2000, initialDelayString = "\${accountpal.sms.delay:0}")
	fun poll() = worker.processOne()
}
