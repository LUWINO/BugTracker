package com.example.bugtracker

import com.example.bugtracker.data.Outcome
import com.example.bugtracker.data.SyncError
import com.example.bugtracker.data.safeApiCall
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class SafeApiCallTest {

    private fun httpError(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    private fun errorOf(outcome: Outcome<*>): SyncError = (outcome as Outcome.Failure).error

    @Test
    fun success_isWrapped() = runBlocking {
        assertEquals(Outcome.Success(42), safeApiCall { 42 })
    }

    @Test
    fun noConnection_isRetryableNetworkError() = runBlocking {
        val error = errorOf(safeApiCall<Unit> { throw IOException("offline") })
        assertTrue(error is SyncError.Network)
        assertTrue(error.retryable)
    }

    @Test
    fun serverError_isRetryable() = runBlocking {
        val error = errorOf(safeApiCall<Unit> { throw httpError(503) })
        assertTrue(error is SyncError.Server)
        assertTrue(error.retryable)
    }

    @Test
    fun badRequest_isPermanent() = runBlocking {
        val error = errorOf(safeApiCall<Unit> { throw httpError(400) })
        assertTrue(error is SyncError.Rejected)
        assertFalse(error.retryable)
    }
}
