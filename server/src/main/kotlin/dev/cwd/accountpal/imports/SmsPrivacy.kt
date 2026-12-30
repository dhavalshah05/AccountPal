package dev.cwd.accountpal.imports

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.util.HexFormat
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object SmsPrivacy {
	private val reference = Regex("""(?i)\b(?:upi\s*(?:ref(?:erence)?|txn)|utr|rrn|ref(?:erence)?|txn\s*id)\s*(?:no\.?|number|id)?[\s.:#-]*([a-z0-9]{8,32})\b""")
	private val balance = Regex("""(?i)\b(?:(?:avl|avail|available|closing|a/c)\.?\s*)?(?:bal(?:ance)?|limit)\b[\s.:=-]*(?:rs\.?|inr|₹)?\s*[\d,.]+""")
	private val contact = Regex("""(?i)https?://\S+|[\w.+-]+@[\w.-]+|\b(?:\d[ -]?){9,18}\d\b""")

	fun redact(text: String): String {
		val cleaned = text.replace(reference, "").replace(balance, "")
		return cleaned.replace(contact, "[redacted]").replace(Regex("""\d{6,}""")) { "XX" + it.value.takeLast(4) }
	}

	fun paymentRef(text: String) = reference.find(text)?.groupValues?.get(1)?.uppercase()

	fun digest(owner: String, value: String): String {
		val normalized = value.lowercase().replace(Regex("""\s+"""), "")
		val bytes = MessageDigest.getInstance("SHA-256").digest("$owner:$normalized".toByteArray())
		return HexFormat.of().formatHex(bytes)
	}
}

@Component
class SmsCipher(@Value("\${ACCOUNTPAL_SMS_KEY:}") private val secret: String) {
	private fun key(): SecretKeySpec {
		if (!secret.matches(Regex("[a-fA-F0-9]{64}"))) {
			throw InboxProblem("SMS_IMPORT_DISABLED", "SMS import is unavailable.")
		}
		return SecretKeySpec(HexFormat.of().parseHex(secret), "AES")
	}

	fun encrypt(owner: String, text: String): ByteArray {
		val cipher = Cipher.getInstance("AES/GCM/NoPadding")
		cipher.init(Cipher.ENCRYPT_MODE, key())
		cipher.updateAAD(owner.toByteArray())
		return cipher.iv + cipher.doFinal(text.toByteArray())
	}

	fun decrypt(owner: String, bytes: ByteArray): String {
		val cipher = Cipher.getInstance("AES/GCM/NoPadding")
		cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
		cipher.updateAAD(owner.toByteArray())
		return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
	}
}
