package dev.cwd.accountpal

import dev.cwd.accountpal.imports.ExpenseExtractor
import dev.cwd.accountpal.imports.FixtureExtractor
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@ActiveProfiles("inbox-fixture")
@SpringBootTest(
	properties = [
		"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
		"spring.flyway.enabled=false",
		"ACCOUNTPAL_GOOGLE_CLIENT_ID=test-client",
		"ACCOUNTPAL_GOOGLE_CLIENT_SECRET=test-secret",
	],
)
class AccountpalApplicationTests {

	@MockitoBean
	private lateinit var jdbcClient: JdbcClient

	@Test
	fun `legacy fixture profile cannot replace the expense extractor`(@Autowired context: ApplicationContext) {
		assertEquals(1, context.getBeansOfType(ExpenseExtractor::class.java).size)
		assertTrue(context.getBeansOfType(FixtureExtractor::class.java).isEmpty())
	}

}
