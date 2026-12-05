package dev.cwd.accountpal.mobile

import com.fasterxml.jackson.annotation.JsonProperty
import dev.cwd.accountpal.accounts.AccountService
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.oauth2.jwt.BadJwtException
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/mobile")
class MobileController(
	private val accounts: AccountService,
	private val googleMobileTokens: JwtDecoder,
	private val mobileSessions: HttpSessionSecurityContextRepository,
) {
	@GetMapping("/csrf")
	fun csrf(token: CsrfToken) = mapOf("token" to token.token)

	@PostMapping("/login")
	fun login(@RequestBody login: GoogleLogin, request: HttpServletRequest, response: HttpServletResponse): ResponseEntity<Void> {
		val jwt = try {
			googleMobileTokens.decode(login.idToken)
		} catch (invalid: BadJwtException) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
		} catch (unavailable: JwtException) {
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
		}
		val token = OidcIdToken(jwt.tokenValue, jwt.issuedAt, jwt.expiresAt, jwt.claims)
		val user = DefaultOidcUser(emptyList(), token)
		val context = SecurityContextHolder.createEmptyContext()
		context.authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities)
		request.getSession(false)?.invalidate()
		mobileSessions.saveContext(context, request, response)
		return ResponseEntity.noContent().build()
	}

	@GetMapping("/accounts")
	fun listAccounts() = accounts.listAccounts()

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun logout(request: HttpServletRequest) {
		request.getSession(false)?.invalidate()
		SecurityContextHolder.clearContext()
	}
}

data class GoogleLogin(@param:JsonProperty("idToken") val idToken: String)
