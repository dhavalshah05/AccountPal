package dev.cwd.accountpal.mobile

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.HexFormat
import java.util.UUID

class MobileLogin(val id: UUID, val subject: String, val email: String?, val token: String)

@Service
class MobileLogins(private val db: JdbcClient) {
	private val random = SecureRandom()

	private fun newToken(): String {
		val bytes = ByteArray(32)
		random.nextBytes(bytes)
		return HexFormat.of().formatHex(bytes)
	}

	private fun hash(token: String) = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())

	fun create(subject: String, email: String?): MobileLogin {
		db.sql("DELETE FROM accountpal.mobile_logins WHERE expires_at <= now()").update()
		val token = newToken()
		val id = db.sql("""
			INSERT INTO accountpal.mobile_logins(user_id, email, token_hash, expires_at)
			VALUES (:subject, :email, :hash, now() + interval '90 days') RETURNING id
		""").param("subject", subject).param("email", email).param("hash", hash(token))
			.query(UUID::class.java).single()
		return MobileLogin(id, subject, email, token)
	}

	fun renew(token: String): MobileLogin? {
		if (token.length != 64) return null
		val next = newToken()
		// Only one request can exchange a given token, even across backend instances.
		return db.sql("""
			UPDATE accountpal.mobile_logins
			SET token_hash = ?, expires_at = now() + interval '90 days'
			WHERE token_hash = ? AND expires_at > now()
			RETURNING id, user_id, email
		""").params(hash(next), hash(token)).query { rs, _ ->
			MobileLogin(rs.getObject("id", UUID::class.java), rs.getString("user_id"), rs.getString("email"), next)
		}.optional().orElse(null)
	}

	fun revoke(id: UUID) {
		db.sql("DELETE FROM accountpal.mobile_logins WHERE id = ?").param(id).update()
	}
}
