package dev.cwd.accountpal.mobile

import dev.cwd.accountpal.accounts.AccountChoice
import dev.cwd.accountpal.accounts.AccountConflict
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.imports.Inbox
import dev.cwd.accountpal.imports.IncomingSms
import dev.cwd.accountpal.imports.InboxProblem
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/mobile")
class MobileSetupController(private val accounts: AccountService, private val inbox: Inbox) {
	@GetMapping("/profile")
	fun profile(@AuthenticationPrincipal user: OAuth2User) = mapOf(
		"email" to user.getAttribute<String>("email"),
		"googleId" to user.getAttribute<String>("sub"),
		"setupRequired" to accounts.setupRequired(),
	)

	@GetMapping("/account-setup")
	fun setup() = accounts.setup()

	@PostMapping("/account-setup")
	fun classify(@RequestBody choices: List<AccountChoice>) = accounts.classify(choices)

	// Android must be able to queue alerts before the user can approve them.
	@PostMapping("/inbox")
	fun receive(@RequestBody sms: IncomingSms) = inbox.receive(sms)
}

class SetupRequired : RuntimeException()

@RestControllerAdvice(assignableTypes = [MobileLedgerController::class, MobileSetupController::class])
class LedgerErrors {
	@ExceptionHandler(InboxProblem::class)
	fun inboxProblem(error: InboxProblem): ResponseEntity<Map<String, String?>> {
		// Older mobile clients discard a queued alert on HTTP 400.
		val status = if (error.code == "SMS_IMPORT_DISABLED") HttpStatus.SERVICE_UNAVAILABLE else HttpStatus.BAD_REQUEST
		return ResponseEntity.status(status).body(mapOf("code" to error.code, "message" to error.message))
	}

	@ExceptionHandler(SetupRequired::class)
	fun setupRequired() = ResponseEntity.status(HttpStatus.CONFLICT).body(mapOf(
		"code" to "SETUP_REQUIRED",
		"message" to "Finish account setup on the web or update AccountPal to continue.",
	))

	@ExceptionHandler(AccountConflict::class)
	fun conflict(error: AccountConflict) = ResponseEntity.status(HttpStatus.CONFLICT)
		.body(mapOf("code" to "ACCOUNT_CONFLICT", "message" to error.message))

	@ExceptionHandler(IllegalArgumentException::class)
	fun invalidInput(error: IllegalArgumentException) = ResponseEntity.badRequest()
		.body(mapOf("message" to error.message))
}
