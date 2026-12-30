package dev.cwd.accountpal.implementation.auth.dto

import dev.cwd.accountpal.api.auth.User
import kotlinx.serialization.Serializable

@Serializable
internal data class UserDto(
    val googleId: String,
    val email: String? = null,
    val setupRequired: Boolean,
)

internal fun UserDto.toDomain(): User? {
    if (googleId.isBlank()) return null
    return User(googleId, email)
}
