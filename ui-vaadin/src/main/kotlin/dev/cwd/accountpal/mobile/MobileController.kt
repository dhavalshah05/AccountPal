package dev.cwd.accountpal.mobile

import com.fasterxml.jackson.annotation.JsonProperty
import dev.cwd.accountpal.accounts.AccountService
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.oauth2.jwt.BadJwtException
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/mobile")
class MobileController(
	private val accounts: AccountService,
	private val googleMobileTokens: JwtDecoder,
	private val logins: MobileLogins,
	private val mobileSessions: HttpSessionSecurityContextRepository,
) {
	@GetMapping("/csrf")
	fun csrf(token: CsrfToken, principal: java.security.Principal?) =
		mapOf("token" to token.token, "authenticated" to (principal != null))

	@PostMapping("/login")
	fun login(@RequestBody login: GoogleLogin, request: HttpServletRequest, response: HttpServletResponse): ResponseEntity<Void> {
		val jwt = try {
			googleMobileTokens.decode(login.idToken)
		} catch (invalid: BadJwtException) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
		} catch (unavailable: JwtException) {
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
		}
		revokeCurrentLogin(request)
		val device = logins.create(requireNotNull(jwt.subject), jwt.getClaimAsString("email"))
		return startSession(device, request, response)
	}

	@PostMapping("/refresh")
	fun refresh(
		@RequestHeader("Authorization", defaultValue = "") authorization: String,
		request: HttpServletRequest,
		response: HttpServletResponse,
	): ResponseEntity<Void> {
		if (!authorization.startsWith("Bearer ")) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
		val login = logins.renew(authorization.removePrefix("Bearer "))
			?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
		return startSession(login, request, response)
	}

	private fun startSession(
		login: MobileLogin, request: HttpServletRequest, response: HttpServletResponse,
	): ResponseEntity<Void> {
		val claims = mutableMapOf<String, Any>("sub" to login.subject)
		login.email?.let { claims["email"] = it }
		val user = DefaultOAuth2User(emptyList(), claims, "sub")
		val context = SecurityContextHolder.createEmptyContext()
		context.authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities)
		request.getSession(false)?.invalidate()
		request.getSession(true).setAttribute("mobileLoginId", login.id)
		mobileSessions.saveContext(context, request, response)
		return ResponseEntity.noContent().header("X-AccountPal-Refresh", login.token).build()
	}

	private fun revokeCurrentLogin(request: HttpServletRequest) {
		val id = request.getSession(false)?.getAttribute("mobileLoginId") as? UUID ?: return
		logins.revoke(id)
	}

	@GetMapping("/accounts")
	fun listAccounts() = accounts.listAccounts()

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun logout(request: HttpServletRequest) {
		revokeCurrentLogin(request)
		request.getSession(false)?.invalidate()
		SecurityContextHolder.clearContext()
	}
}

data class GoogleLogin(@param:JsonProperty("idToken") val idToken: String)
