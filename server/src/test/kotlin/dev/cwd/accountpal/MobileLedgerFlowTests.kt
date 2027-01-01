package dev.cwd.accountpal

import com.sun.net.httpserver.HttpServer
import dev.cwd.accountpal.imports.SmsWorker
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import java.net.InetSocketAddress
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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
import kotlin.test.assertNotEquals

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
	"accountpal.sms.enabled=true", "accountpal.sms.delay=3600000", "ACCOUNTPAL_AI_API_KEY=test",
	"ACCOUNTPAL_SMS_KEY=0000000000000000000000000000000000000000000000000000000000000000",
	"ACCOUNTPAL_GOOGLE_CLIENT_ID=test-client", "ACCOUNTPAL_GOOGLE_CLIENT_SECRET=test-secret",
])
class MobileLedgerFlowTests {
	companion object {
		private val proxy = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
		@AfterAll @JvmStatic fun close() = proxy.stop(0)
		@Container @JvmStatic val database = PostgreSQLContainer("postgres:17-alpine")
		@DynamicPropertySource @JvmStatic fun datasource(properties: DynamicPropertyRegistry) {
			properties.add("ACCOUNTPAL_AI_URL") { "http://127.0.0.1:" + proxy.address.port + "/completion" }
			properties.add("spring.datasource.url", database::getJdbcUrl)
			properties.add("spring.datasource.username", database::getUsername)
			properties.add("spring.datasource.password", database::getPassword)
		}
	}
	@Autowired lateinit var worker: SmsWorker
	@Autowired lateinit var db: JdbcClient
	@LocalServerPort var port = 0
	@MockitoBean(name = "googleMobileTokens") lateinit var decoder: JwtDecoder
	val json = ObjectMapper()

	inner class Client {
		var refreshToken = ""
		val http = HttpClient.newBuilder().cookieHandler(CookieManager(null, CookiePolicy.ACCEPT_ALL)).build()
		fun request(path: String) = HttpRequest.newBuilder(URI("http://localhost:$port/api/mobile/$path"))
		fun send(request: HttpRequest, expected: Int): String {
			val response = http.send(request, HttpResponse.BodyHandlers.ofString())
			assertEquals(expected, response.statusCode(), response.body())
			response.headers().firstValue("X-AccountPal-Refresh").ifPresent { refreshToken = it }
			return response.body()
		}
		fun refresh(token: String, expected: Int, csrf: Boolean = true) {
			val builder = request("refresh").header("Authorization", "Bearer $token")
			if (csrf) builder.header("X-CSRF-TOKEN", get("csrf")["token"].asString())
			send(builder.POST(HttpRequest.BodyPublishers.noBody()).build(), expected)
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
	fun `mobile API round trips exact integer strings for amounts and transaction snapshots`() {
		val client = login("native-integer-test")
		client.post("accounts", mapOf("name" to "Cash", "enabled" to true, "usage" to "CREDIT_AND_DEBIT", "accountType" to "ASSET"), 201)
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
		val settings = mapOf("enabled" to true, "usage" to "CREDIT_AND_DEBIT", "accountType" to "ASSET")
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
		owner.post("accounts/$bank", settings - "accountType" + ("enabled" to false),204)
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
	@Test
	fun `shared alert and live delivery create one private draft and only approval posts a transaction`() {
		val requests = mutableListOf<String>()
		proxy.createContext("/completion") { request ->
			requests.add(String(request.requestBody.readBytes()))
			val extracted = if (requests.size == 4) """{"expense":false}""" else
				"""{"amount":"125.50","date":"2026-12-01","bank":"Example","instrument":"CARD","last4":"1234","merchant":"Cafe"}"""
			val bytes = json.writeValueAsBytes(mapOf("choices" to listOf(mapOf("message" to mapOf("content" to extracted)))))
			request.sendResponseHeaders(if (requests.size == 1) 503 else 200, bytes.size.toLong())
			request.responseBody.use { it.write(bytes) }
		}
		proxy.start()
		val owner = login("sms-owner")
		val other = login("sms-other")
		for (name in listOf("Bank", "Dining")) {
			owner.post("accounts", mapOf("name" to name, "enabled" to true, "usage" to "CREDIT_AND_DEBIT", "accountType" to "ASSET"), 201)
		}
		val alert = "Example credit card XX1234 used at Cafe for ₹125.50 Ref 123456789012 Avl limit Rs.999.00 Due ₹245 foo@bank"
		fun sms(text: String) = mapOf("owner" to "sms-owner", "text" to text, "received" to "2026-12-01")
		fun submit(text: String) = json.readTree(owner.post("inbox", sms(text), 200))["accepted"].asBoolean()
		fun drafts() = owner.get("inbox")["drafts"]
		other.post("inbox", sms(alert), 400)
		db.sql("UPDATE accountpal.accounts SET account_type = NULL WHERE user_id = 'sms-owner' AND name = 'Dining'").update()
		assertTrue(submit(alert))
		val dining = owner.get("account-setup")["remaining"][0]["id"].asString()
		owner.send(owner.request("inbox").GET().build(), 409)
		owner.post("inbox/00000000-0000-0000-0000-000000000000/approve", emptyMap<String,String>(), 409)
		owner.post("account-setup", listOf(mapOf("id" to dining, "accountType" to "EXPENSE")), 200)
		assertFalse(submit(alert))
		assertFalse(submit("Bank: $alert"))
		assertEquals(0, other.get("inbox")["drafts"].size())
		assertFalse(drafts()[0]["readyForReview"].asBoolean())
		val id = drafts()[0]["id"].asString()
		worker.processOne()
		assertTrue(drafts()[0]["retrying"].asBoolean())
		owner.post("inbox/$id/retry", emptyMap<String,String>(), 200)
		worker.processOne()
		assertTrue(drafts()[0]["readyForReview"].asBoolean())
		assertEquals(12550, drafts()[0]["amountInPaisa"].asInt())
		assertFalse(requests.last().contains("999.00"))
		assertFalse(requests.last().contains("123456789012"))
		assertFalse(requests.last().contains("foo@bank"))
		assertEquals(0, owner.get("transactions").size())
		val accounts = owner.get("accounts")
		val entry = mapOf("creditAccountId" to accounts[0]["id"], "debitAccountId" to accounts[1]["id"],
			"amountInPaisa" to "12550", "date" to "2026-12-01", "description" to "Lunch")
		val approval = mapOf("entry" to entry, "remember" to true, "confirmDuplicate" to false)
		other.post("inbox/$id/approve", approval, 400)
		owner.post("inbox/$id/approve", approval, 200)
		assertEquals("DRAFT_UNAVAILABLE", json.readTree(owner.post("inbox/$id/approve", approval, 400))["code"].asString())
		assertEquals(1, owner.get("transactions").size())
		assertEquals("12550", owner.get("summary")["expenses"].asString())
		assertEquals(0, drafts().size())
		assertEquals(0, other.get("inbox")["mappings"].size())
		assertTrue(submit(alert.replace("123456789012", "234567890123")))
		worker.processOne()
		val second = drafts()[0]
		assertEquals(accounts[0]["id"], second["creditAccountId"])
		assertEquals(accounts[1]["id"], second["debitAccountId"])
		assertTrue(second["duplicate"].asBoolean())
		val next = second["id"].asString()
		val duplicate = owner.post("inbox/$next/approve", approval, 400)
		assertEquals("DUPLICATE_EXPENSE", json.readTree(duplicate)["code"].asString())
		val mapping = owner.get("inbox")["mappings"][0]["id"].asString()
		val change = "mappings/$mapping"
		assertEquals("MAPPING_UNAVAILABLE", json.readTree(other.post(change, mapOf("accountId" to null), 400))["code"].asString())
		owner.post(change, mapOf("accountId" to null), 200)
		assertEquals(1, owner.get("inbox")["mappings"].size())
		owner.post("inbox/$next/ignore", emptyMap<String,String>(), 200)

		assertTrue(submit("Cafe • OTP disclaimer • " + "x".repeat(2001)))
		worker.processOne()
		val incomplete = drafts()[0]
		assertTrue(incomplete["readyForReview"].asBoolean())
		assertTrue(incomplete["amountInPaisa"].isNull)
		val incompleteId = incomplete["id"].asString()
		owner.post("inbox/$incompleteId/ignore", emptyMap<String,String>(), 200)
		assertEquals(0, drafts().size())
		assertEquals(1, owner.get("transactions").size())
	}

	@Test
	fun `live SMS receipts distinguish identical payments but retries and reshares are duplicates`() {
		val user = "live-sms"
		val client = login(user)
		val text = "Paid INR 60.00 at Cafe using Example card XX1234"
		val first = 1796112000000L
		val second = first + 60000
		fun send(message: String, receipt: Long? = null): Boolean {
			val body = mutableMapOf<String, Any>("owner" to user, "text" to message, "received" to "2026-12-01")
			if (receipt != null) body["receivedAtMillis"] = receipt
			return json.readTree(client.post("inbox", body, 200))["accepted"].asBoolean()
		}

		assertTrue(send(text, first))
		assertFalse(send(text, first))
		assertTrue(send(text, second))
		assertFalse(send(text, second))
		assertFalse(send(text))
		assertTrue(send("$text Ref 123456789012", first))
		assertFalse(send("$text Ref 123456789012", second))
		assertFalse(send("Bank: $text Ref 123456789012", second))
		assertTrue(send("$text Ref 123456789013", first))
		assertTrue(send("Shared: $text"))
		assertFalse(send("Shared: $text"))

		val drafts = client.get("inbox")["drafts"]
		assertEquals(5, drafts.size())
		for (draft in drafts) {
			val id = draft["id"].asString()
			client.post("inbox/$id/ignore", emptyMap<String,String>(), 200)
		}
		assertFalse(send(text, first))
		assertFalse(send(text))
		assertEquals(0, client.get("transactions").size())
	}

	@Test
	fun `mobile renewal after cookie loss rotates credentials and sign out revokes only that device`() {
		val phone = login("renew-user")
		val tablet = login("renew-user")
		val original = phone.refreshToken
		assertEquals(64, original.length)
		assertNotEquals(original, tablet.refreshToken)

		val fresh = Client()
		assertFalse(fresh.get("csrf")["authenticated"].asBoolean())
		fresh.refresh(original, 403, csrf = false)
		fresh.refresh(original, 204)
		assertNotEquals(original, fresh.refreshToken)
		assertTrue(fresh.get("csrf")["authenticated"].asBoolean())
		assertEquals("renew-user", fresh.get("profile")["googleId"].asString())
		assertEquals("renew-user@example.test", fresh.get("profile")["email"].asString())
		Client().refresh(original, 401)
		fresh.post("accounts", mapOf("name" to "Renewed", "enabled" to true, "usage" to "CREDIT_AND_DEBIT", "accountType" to "ASSET"), 201)
		assertEquals("Renewed", tablet.get("accounts")[0]["name"].asString())
		fresh.post("logout", emptyMap<String,String>(), 204)
		Client().refresh(fresh.refreshToken, 401)
		Client().refresh(tablet.refreshToken, 204)
	}

	@Test
	fun `expired and unknown renewal tokens cannot restore login`() {
		val phone = login("expired-device")
		db.sql("UPDATE accountpal.mobile_logins SET expires_at=now()-interval '1 day' WHERE user_id=?")
			.param("expired-device").update()
		val fresh = Client()
		fresh.refresh(phone.refreshToken, 401)
		fresh.refresh("a".repeat(64), 401)
		fresh.send(fresh.request("profile").GET().build(), 401)
	}

	@Test
	fun `setup is mandatory owner scoped resumable and atomic across devices`() {
		val client = login("setup")
		val second = login("setup")
		val other = login("setup-other")
		assertFalse(client.get("profile")["setupRequired"].asBoolean())
		val legacy = mapOf("name" to "Bank", "enabled" to true, "usage" to "CREDIT_AND_DEBIT")
		client.post("accounts", legacy, 400)
		db.sql("""
			INSERT INTO accountpal.accounts(user_id, name, enabled) VALUES
			('setup', 'Bank', true), ('setup', 'Goa', false), ('setup-other', 'Other', true)
		""".trimIndent()).update()
		val pending = client.get("account-setup")["remaining"]
		assertEquals(2, pending.size())
		val bank = mapOf("id" to pending[0]["id"].asString(), "accountType" to "ASSET")
		val goa = mapOf("id" to pending[1]["id"].asString(), "accountType" to "EXPENSE")
		val foreign = other.get("account-setup")["remaining"][0]["id"].asString()
		client.post("account-setup", listOf(bank, bank), 400)
		client.post("account-setup", listOf(bank, goa + ("id" to foreign)), 409)
		assertEquals(2, client.get("account-setup")["remaining"].size())
		client.post("account-setup", listOf(bank), 200)
		assertTrue(second.get("profile")["setupRequired"].asBoolean())
		second.post("account-setup", listOf(bank + ("accountType" to "EQUITY")), 409)
		assertEquals(1, second.get("account-setup")["remaining"].size())
		for (path in listOf("summary", "accounts", "transactions", "balances", "ledger?account=Bank", "inbox")) {
			val error = client.send(client.request(path).GET().build(), 409)
			assertEquals("SETUP_REQUIRED", json.readTree(error)["code"].asString())
		}
		client.post("transactions", emptyMap<String,String>(), 409)
		other.post("logout", emptyMap<String,String>(), 204)
		second.post("account-setup", listOf(goa), 200)
		assertFalse(client.get("profile")["setupRequired"].asBoolean())
		client.post("accounts/${bank["id"]}", legacy, 204)
		assertEquals("ASSET", client.get("accounts")[0]["accountType"].asString())
	}

	@Test
	fun `summary separates activity from balances and applies corrections to past periods`() {
		val client = login("report")
		val settings = mapOf("enabled" to true, "usage" to "CREDIT_AND_DEBIT")
		val types = mapOf("ICICI" to "ASSET", "Opening" to "EQUITY", "Card" to "LIABILITY",
			"Salary" to "INCOME", "Movies" to "EXPENSE", "Goa" to "ASSET", "Food" to "EXPENSE")
		for ((name, type) in types) {
			client.post("accounts", settings + mapOf("name" to name, "accountType" to type), 201)
		}
		val ids = client.get("accounts").associate { it["name"].asString() to it["id"].asString() }
		fun post(date: String, from: String, to: String, amount: Long) {
			client.post("transactions", mapOf("date" to date, "amountInPaisa" to amount.toString(),
				"creditAccountId" to ids.getValue(from), "debitAccountId" to ids.getValue(to), "description" to from), 201)
		}
		post("2026-11-30", "Opening", "ICICI", 5000000)
		post("2026-12-01", "Salary", "ICICI", 1000000)
		post("2026-12-31", "Card", "Movies", 80000)
		post("2027-01-01", "ICICI", "Card", 80000)
		val december = "summary?start=2026-12-01&end=2026-12-31"
		val report = client.get(december)
		assertEquals("1000000", report["income"].asString())
		assertEquals("80000", report["expenses"].asString())
		assertEquals("920000", report["savings"].asString())
		assertEquals("6000000", report["assets"].asString())
		assertEquals("80000", report["liabilities"].asString())
		assertEquals("5920000", report["netWorth"].asString())
		val lastDay = client.get("summary?start=2026-12-31&end=2026-12-31")
		assertEquals("-80000", lastDay["savings"].asString())
		assertEquals(report["netWorth"], lastDay["netWorth"])
		client.send(client.request("summary?start=2027-01-02&end=2027-01-01").GET().build(), 400)
		val january = "summary?start=2027-01-01&end=2027-01-31"
		assertEquals("0", client.get(january)["expenses"].asString())
		assertEquals(report["netWorth"], client.get(january)["netWorth"])
		assertEquals(0, client.get(january)["breakdown"].size())
		val januaryBalances = client.get("balances?start=2027-01-01&end=2027-01-31")
		assertEquals(client.get(january)["balances"], januaryBalances)
		val amounts = januaryBalances.associate { it["name"].asString() to it["net"].asString() }
		assertEquals("0", amounts["Movies"])
		assertEquals("0", amounts["Salary"])
		assertEquals("5920000", amounts["ICICI"])
		assertEquals("-5000000", amounts["Opening"])
		val decemberBalances = client.get("balances?start=2026-12-01&end=2026-12-31")
		assertEquals(report["balances"], decemberBalances)
		assertEquals("-1000000", decemberBalances.single { it["name"].asString() == "Salary" }["net"].asString())
		assertEquals("-80000", decemberBalances.single { it["name"].asString() == "Card" }["net"].asString())
		post("2027-01-03", "ICICI", "Food", 500)
		post("2027-01-03", "Food", "ICICI", 500)
		val offset = client.get(january)["breakdown"].single()
		assertEquals("Food", offset["name"].asString())
		assertEquals("0", offset["amount"].asString())
		post("2026-12-02", "ICICI", "Goa", 100000)
		post("2027-01-02", "Goa", "ICICI", 60000)
		post("2026-12-03", "Movies", "Food", 1001)
		post("2026-12-03", "Food", "Food", 5000)
		val before = client.get("transactions")
		val balances = client.get("balances")
		assertEquals("80000", client.get(december)["expenses"].asString())
		val change = settings + mapOf("accountType" to "EXPENSE", "previousType" to "ASSET", "enabled" to false)
		val path = "accounts/${ids.getValue("Goa")}"
		client.post(path, change, 204)
		client.post(path, change + ("accountType" to "INCOME"), 409)
		assertEquals(before, client.get("transactions"))
		assertEquals(balances, client.get("balances"))
		assertEquals("180000", client.get(december)["expenses"].asString())
		assertEquals("-60000", client.get(january)["expenses"].asString())
		assertEquals("120000", client.get("summary")["expenses"].asString())
		val refund = before.single { it["description"].asString() == "Goa" }
		val refundPath = "transactions/${refund["id"].asString()}"
		val deletion = json.readTree(client.post("$refundPath/delete", refund, 200))
		assertEquals("180000", client.get("summary")["expenses"].asString())
		client.post("$refundPath/restore", deletion, 204)
		assertEquals("120000", client.get("summary")["expenses"].asString())
		assertEquals(180000L, client.get(december)["breakdown"].sumOf { it["amount"].asString().toLong() })
		assertEquals("0", login("empty-report").get("summary")["expenses"].asString())
		post("2027-02-01", "ICICI", "Food", Long.MAX_VALUE)
		assertEquals((Long.MAX_VALUE.toBigInteger() + 120000.toBigInteger()).toString(), client.get("summary")["expenses"].asString())
	}
}
