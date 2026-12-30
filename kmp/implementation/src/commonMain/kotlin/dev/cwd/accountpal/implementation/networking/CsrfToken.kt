package dev.cwd.accountpal.implementation.networking

import kotlinx.serialization.Serializable

@Serializable
internal data class CsrfToken(val token: String, val authenticated: Boolean)
