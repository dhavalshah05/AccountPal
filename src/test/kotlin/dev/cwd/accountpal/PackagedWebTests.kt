package dev.cwd.accountpal

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.io.TempDir
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import tools.jackson.databind.ObjectMapper
import java.io.File
import java.net.CookieManager
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.jar.JarFile
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PackagedWebTests {
	companion object {
		@Container @JvmStatic val database = PostgreSQLContainer("postgres:17-alpine")
	}

	private val dist = File(System.getProperty("release.webDist"))
	private val port = ServerSocket(0).use { it.localPort }
	private val origin = "http://127.0.0.1:$port"
	private val provider = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
	private var server: Process? = null
	private val http = HttpClient.newBuilder().cookieHandler(CookieManager()).build()

	private fun stub(path: String, json: String) {
		provider.createContext(path) { request ->
			val bytes = json.toByteArray()
			request.responseHeaders.set("Content-Type", "application/json")
			request.sendResponseHeaders(200, bytes.size.toLong())
			request.responseBody.use { it.write(bytes) }
		}
	}

	@BeforeAll
	fun start(@TempDir directory: File) {
		stub("/token", """{"access_token":"test","token_type":"Bearer","expires_in":300}""")
		stub("/user", """{"sub":"test-owner","email":"owner@example.test"}""")
		provider.start()
		val stubUrl = "http://127.0.0.1:${provider.address.port}"
		val log = directory.resolve("server.log")
		val process = ProcessBuilder(
			"${System.getProperty("java.home")}/bin/java", "-jar", System.getProperty("release.jar"),
			"--server.address=127.0.0.1", "--server.port=$port",
			"--spring.datasource.url=${database.jdbcUrl}", "--spring.datasource.username=${database.username}",
			"--spring.datasource.password=${database.password}", "--accountpal.sms.enabled=false",
			"--spring.security.oauth2.client.registration.google.client-id=test",
			"--spring.security.oauth2.client.registration.google.client-secret=test",
			"--spring.security.oauth2.client.registration.google.scope=email,profile",
			"--spring.security.oauth2.client.provider.google.token-uri=$stubUrl/token",
			"--spring.security.oauth2.client.provider.google.user-info-uri=$stubUrl/user",
		).directory(directory).redirectErrorStream(true).redirectOutput(log).start()
		server = process
		repeat(300) {
			check(process.isAlive) { log.readText() }
			if (log.readText().contains("Started AccountpalApplicationKt")) return
			Thread.sleep(100)
		}
		error("Server did not start. ${log.readText()}")
	}

	@AfterAll
	fun stop() {
		provider.stop(0)
		server?.let {
			it.destroy()
			if (!it.waitFor(5, TimeUnit.SECONDS)) it.destroyForcibly()
		}
	}

	private fun request(path: String) = HttpRequest.newBuilder(URI.create(origin + path))
		.timeout(Duration.ofSeconds(10))

	private fun get(path: String, status: Int = 200): HttpResponse<String> {
		val response = http.send(request(path).build(), HttpResponse.BodyHandlers.ofString())
		assertEquals(status, response.statusCode(), path)
		return response
	}

	@Test
	fun `release packages the real expense extractor and excludes the test fixture`() {
		JarFile(System.getProperty("release.jar")).use { jar ->
			val imports = "BOOT-INF/classes/dev/cwd/accountpal/imports"
			assertNotNull(jar.getEntry("$imports/ExpenseExtractor.class"))
			assertNull(jar.getEntry("$imports/FixtureExtractor.class"))
		}
	}

	@Test
	fun `anonymous visitors can load React and all production assets`() {
		val index = dist.resolve("index.html").readText()
		assertContains(index, "src=\"/assets/")
		assertContains(index, "href=\"/assets/")
		assertEquals(index, get("/").body())
		assertEquals(index, get("/login?error").body())
		for (reference in Regex("""(?:src|href)="(/[^"]+)"""").findAll(index)) {
			get(reference.groupValues[1])
		}
		get("/wallet.svg")
		get("/google-sign-in.png")
		val head = request("/").method("HEAD", HttpRequest.BodyPublishers.noBody()).build()
		assertEquals(200, http.send(head, HttpResponse.BodyHandlers.discarding()).statusCode())
		for (file in dist.walk().filter { it.isFile }) {
			val path = "/" + file.relativeTo(dist).invariantSeparatorsPath
			val response = http.send(request(path).build(), HttpResponse.BodyHandlers.ofByteArray())
			assertEquals(200, response.statusCode(), path)
			assertContentEquals(file.readBytes(), response.body(), path)
		}
		get("/assets/missing.js", 404)
	}

	@Test
	fun `browser OAuth callback opens a session that survives reload and ends on logout`() {
		get("/api/mobile/profile", 401)
		val login = get("/oauth2/authorization/google", 302).headers().firstValue("Location").get()
		assertEquals("accounts.google.com", URI.create(login).host)
		val state = URI.create(login).rawQuery.split("&").single { it.startsWith("state=") }
		val callback = get("/login/oauth2/code/google?code=test&$state", 302)
		assertEquals("/", URI.create(callback.headers().firstValue("Location").get()).path)
		val json = ObjectMapper()
		repeat(2) {
			get("/")
			val profile = json.readTree(get("/api/mobile/profile").body())
			assertEquals("test-owner", profile["googleId"].asString())
		}
		val csrf = json.readTree(get("/api/mobile/csrf").body())
		assertTrue(csrf["authenticated"].asBoolean())
		val logout = request("/api/mobile/logout").header("X-CSRF-TOKEN", csrf["token"].asString())
			.POST(HttpRequest.BodyPublishers.noBody()).build()
		assertEquals(204, http.send(logout, HttpResponse.BodyHandlers.discarding()).statusCode())
		get("/api/mobile/profile", 401)
	}
}
