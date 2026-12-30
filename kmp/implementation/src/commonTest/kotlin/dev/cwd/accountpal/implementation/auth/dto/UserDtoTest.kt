package dev.cwd.accountpal.implementation.auth.dto

import dev.cwd.accountpal.api.auth.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserDtoTest {
    @Test
    fun mapsGoogleIdAndEmail() {
        val profile = UserDto("123", "user@example.test", setupRequired = false)
        assertEquals(User("123", "user@example.test"), profile.toDomain())
    }

    @Test
    fun acceptsMissingEmail() {
        val profile = UserDto("123", setupRequired = false)
        assertEquals(User("123", null), profile.toDomain())
    }

    @Test
    fun rejectsBlankGoogleId() {
        assertNull(UserDto("  ", setupRequired = false).toDomain())
    }
}
