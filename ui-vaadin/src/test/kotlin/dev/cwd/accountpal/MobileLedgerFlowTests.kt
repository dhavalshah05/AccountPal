package dev.cwd.accountpal

import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import tools.jackson.databind.ObjectMapper
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import kotlin.test.assertEquals

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
	"ACCOUNTPAL_GOOGLE_CLIENT_ID=test-client", "ACCOUNTPAL_GOOGLE_CLIENT_SECRET=test-secret", "vaadin.launch-browser=false", "vaadin.productionMode=true",
])
class MobileLedgerFlowTests {
	companion object {
		@Container @JvmStatic val database = PostgreSQLContainer("postgres:17-alpine")
		@DynamicPropertySource @JvmStatic fun datasource(properties: DynamicPropertyRegistry) {
			properties.add("spring.datasource.url", database::getJdbcUrl)
			properties.add("spring.datasource.username", database::getUsername)
			properties.add("spring.datasource.password", database::getPassword)
		}
	}
	@LocalServerPort var port = 0
	@MockitoBean(name = "googleMobileTokens") lateinit var decoder: JwtDecoder
	val json = ObjectMapper()

	inner class Client {
		val http = HttpClient.newBuilder().cookieHandler(CookieManager(null, CookiePolicy.ACCEPT_ALL)).build()
		fun request(path: String) = HttpRequest.newBuilder(URI("http://localhost:$port/api/mobile/$path"))
		fun send(request: HttpRequest, expected: Int): String {
			val response = http.send(request, HttpResponse.BodyHandlers.ofString())
			assertEquals(expected, response.statusCode(), response.body())
			return response.body()
		}
		fun get(path: String) = json.readTree(send(request(path).GET().build(), 200))
		fun post(path: String, body: Any, expected: Int): String {
			val token = get("csrf")["token"].asString()
			val request = request(path).header("X-CSRF-TOKEN", token).header("Content-Type","application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build()
			return send(request, expected)
		}
	}
	fun login(id: String): Client {
		val now = Instant.now()
		val jwt = Jwt.withTokenValue(id).header("alg","RS256").subject(id).claim("email","$id@example.test")
			.issuedAt(now).expiresAt(now.plusSeconds(300)).build()
		Mockito.`when`(decoder.decode(id)).thenReturn(jwt)
		return Client().also { it.post("login", mapOf("idToken" to id), 204) }
	}

	@Test
	fun `React Native round trips exact integer strings for amounts and transaction snapshots`() {
		val client = login("native-integer-test")
		client.post("accounts", mapOf("name" to "Cash", "enabled" to true, "usage" to "CREDIT_AND_DEBIT"), 201)
		val accountId = client.get("accounts")[0]["id"].asString()
		val amount = Long.MAX_VALUE.toString()
		val changes = mapOf("date" to "2026-12-01", "amountInPaisa" to amount, "creditAccountId" to accountId,
			"debitAccountId" to accountId, "description" to "Exact paisa")
		client.post("transactions", changes, 201)
		val row = client.get("transactions")[0]
		assertEquals(Long.MAX_VALUE, row["amountInPaisa"].asLong())
		val original = changes + mapOf("id" to row["id"].asString(), "creditAccountName" to "Cash", "debitAccountName" to "Cash")
		client.post("transactions/${row["id"].asString()}/edit", mapOf("original" to original,
			"changes" to changes + ("amountInPaisa" to "123")), 204)
		assertEquals(123L, client.get("transactions")[0]["amountInPaisa"].asLong())
	}

	@Test
	fun `web and Android rules are preserved through the mobile endpoints`() {
		val owner = login("owner")
		val other = login("other")
		assertEquals("owner", owner.get("profile")["googleId"].asString())
		val settings = mapOf("enabled" to true, "usage" to "CREDIT_AND_DEBIT")
		for (name in listOf("Bank","Wallet")) owner.post("accounts", settings + ("name" to name), 201)
		owner.post("accounts",settings + ("name" to "Bank"),400)
		val accounts = owner.get("accounts")
		val bank = accounts[0]["id"].asString()
		val wallet = accounts[1]["id"].asString()
		val entry = mapOf("creditAccountId" to bank,"debitAccountId" to wallet,"date" to "2026-12-01",
			"amountInPaisa" to 12345,"description" to "Transfer")
		owner.post("transactions",entry,201)
		val original = owner.get("transactions")[0]
		val id = original["id"].asString()
		assertEquals("2026-12-01",original["date"].asString())
		val path = "transactions/$id"
		val edits = mapOf("original" to original,"changes" to entry + ("amountInPaisa" to 23456))
		owner.post("accounts/$bank", settings + ("enabled" to false),204)
		owner.post("transactions",entry,400)
		owner.post("$path/edit",edits,204)
		owner.post("$path/edit",edits,400)
		val current = owner.get("transactions")[0]
		assertEquals(0, other.get("transactions").size())
		assertEquals(0, other.get("accounts").size())
		other.post("$path/delete",current,400)
		assertEquals(0,owner.get("transactions?start=2026-12-02").size())
		assertEquals("-23456",owner.get("balances")[0]["net"].asString())
		val ledger = owner.get("ledger?account=Wallet&start=2026-12-02&filterHistory=true")
		assertEquals("23456",ledger["opening"].asString())
		assertEquals("23456",ledger["closing"].asString())
		assertEquals(0,ledger["entries"].size())
		assertEquals(1,owner.get("ledger?account=Wallet&start=2026-12-02")["entries"].size())
		val deletion = json.readTree(owner.post("$path/delete",current,200))
		assertEquals(0,owner.get("transactions").size())
		other.post("$path/restore",deletion,400)
		owner.post("$path/restore",deletion,204)
		assertEquals(current,owner.get("transactions")[0])
	}
}
