package com.example.bugtracker.data

import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

/**
 * Generic result wrapper: the same type works for any API call
 * (Outcome<List<IssueDto>>, Outcome<Unit>, ...) while staying type-safe.
 */
sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>
    data class Failure(val error: SyncError) : Outcome<Nothing>
}

/** Classifies failures so the sync layer knows whether retrying can help. */
sealed class SyncError(val message: String, val retryable: Boolean) {
    /** No connection, DNS failure, timeout: retry later. */
    class Network(cause: IOException) :
        SyncError("Network unavailable (${cause.javaClass.simpleName})", retryable = true)

    /** 5xx, 408 or 429: the server is struggling, retry with backoff. */
    class Server(val code: Int) : SyncError("Server error $code", retryable = true)

    /** Other 4xx: the request itself is wrong, retrying will not help. */
    class Rejected(val code: Int, detail: String) :
        SyncError("Rejected by server ($code) $detail".trim(), retryable = false)

    /** Anything else, e.g. a malformed response body. */
    class Unexpected(cause: Throwable) :
        SyncError(cause.message ?: cause.javaClass.simpleName, retryable = false)
}

suspend fun <T> safeApiCall(block: suspend () -> T): Outcome<T> =
    try {
        Outcome.Success(block())
    } catch (e: CancellationException) {
        throw e // never swallow coroutine cancellation
    } catch (e: IOException) {
        Outcome.Failure(SyncError.Network(e))
    } catch (e: HttpException) {
        val code = e.code()
        val retryable = code >= 500 || code == 408 || code == 429
        Outcome.Failure(if (retryable) SyncError.Server(code) else SyncError.Rejected(code, e.message()))
    } catch (e: Exception) {
        Outcome.Failure(SyncError.Unexpected(e))
    }
