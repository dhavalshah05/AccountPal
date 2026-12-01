package dev.cwd.accountpal

import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.context.bean.override.mockito.MockitoBean

@SpringBootTest(
	properties = [
		"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
		"spring.flyway.enabled=false",
	],
)
class AccountpalApplicationTests {

	@MockitoBean
	private lateinit var jdbcClient: JdbcClient

	@Test
	fun contextLoads() {
	}

}
