package dev.cwd.accountpal

import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountType
import dev.cwd.accountpal.accounts.AccountUsage
import dev.cwd.accountpal.security.CurrentLedgerUser
import dev.cwd.accountpal.mobile.MobileLogin
import dev.cwd.accountpal.mobile.MobileLogins
import jakarta.servlet.Filter
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.oauth2.jwt.BadJwtException
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.Instant
import java.util.UUID
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@SpringBootTest(properties = [
	"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
	"spring.flyway.enabled=false", "ACCOUNTPAL_GOOGLE_CLIENT_ID=test-client", "ACCOUNTPAL_GOOGLE_CLIENT_SECRET=test-secret",
])
class MobileSessionTests {
	@Autowired lateinit var web: WebApplicationContext
	@Autowired @Qualifier("springSecurityFilterChain") lateinit var security: Filter
	@Autowired lateinit var owner: CurrentLedgerUser
	@MockitoBean lateinit var logins: MobileLogins
	@MockitoBean lateinit var jdbc: JdbcClient
	@MockitoBean lateinit var accounts: AccountService
	@MockitoBean(name = "googleMobileTokens") lateinit var decoder: JwtDecoder
	lateinit var mvc: MockMvc

	@BeforeEach
	fun setup() {
		mvc = MockMvcBuilders.webAppContextSetup(web).addFilters<DefaultMockMvcBuilder>(security).build()
		Mockito.`when`(accounts.listAccounts()).thenAnswer {
			listOf(Account(UUID.randomUUID(), owner.googleId(), true, AccountUsage.CREDIT_AND_DEBIT, AccountType.ASSET))
		}
	}

	private fun csrf(session: MockHttpSession): String {
		val response = mvc.perform(get("/api/mobile/csrf").session(session))
			.andExpect(status().isOk).andReturn().response
		return ObjectMapper().readTree(response.contentAsString).get("token").asString()
	}

	private fun login(subject: String): MockHttpSession {
		val old = MockHttpSession()
		val now = Instant.now()
		val token = Jwt.withTokenValue(subject).header("alg", "RS256").subject(subject)
			.issuedAt(now).expiresAt(now.plusSeconds(300)).build()
		Mockito.`when`(decoder.decode(subject)).thenReturn(token)
		Mockito.`when`(logins.create(subject, null)).thenReturn(MobileLogin(UUID.randomUUID(), subject, null, "test-token"))
		val result = mvc.perform(post("/api/mobile/login").session(old).header("X-CSRF-TOKEN", csrf(old))
			.contentType(MediaType.APPLICATION_JSON).content("""{"idToken":"$subject"}"""))
			.andExpect(status().isNoContent).andReturn()
		val session = result.request.getSession(false) as MockHttpSession
		assertNotEquals(old.id, session.id)
		return session
	}

	@Test
	fun `each session uses its Google subject and signs out independently`() {
		val alice = login("alice")
		val bob = login("bob")
		mvc.perform(get("/api/mobile/accounts").session(alice))
			.andExpect(status().isOk).andExpect(jsonPath("$[0].name").value("alice"))
		mvc.perform(post("/api/mobile/logout").session(alice)).andExpect(status().isForbidden)
		mvc.perform(post("/api/mobile/logout").session(alice).header("X-CSRF-TOKEN", csrf(alice)))
			.andExpect(status().isNoContent)
		assertTrue(alice.isInvalid)
		mvc.perform(get("/api/mobile/accounts").session(bob))
			.andExpect(status().isOk).andExpect(jsonPath("$[0].name").value("bob"))
	}

	@Test
	fun `anonymous requests and invalid ID tokens cannot open a ledger`() {
		mvc.perform(get("/api/mobile/accounts")).andExpect(status().isUnauthorized)
		Mockito.`when`(decoder.decode("invalid")).thenThrow(BadJwtException("Invalid token"))
		val session = MockHttpSession()
		mvc.perform(post("/api/mobile/login").session(session).header("X-CSRF-TOKEN", csrf(session))
			.contentType(MediaType.APPLICATION_JSON).content("""{"idToken":"invalid"}"""))
			.andExpect(status().isUnauthorized)
		mvc.perform(get("/api/mobile/accounts").session(session)).andExpect(status().isUnauthorized)
	}
}
