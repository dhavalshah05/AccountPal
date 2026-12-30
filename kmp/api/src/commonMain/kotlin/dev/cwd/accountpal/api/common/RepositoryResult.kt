package dev.cwd.accountpal.api.common

sealed interface RepositoryResult<out T, out E> {
    data class Success<T>(val data: T) : RepositoryResult<T, Nothing>

    data class Failure<E>(val error: E) : RepositoryResult<Nothing, E>

    data class CommonFailure(val error: CommonError) : RepositoryResult<Nothing, Nothing>
}
