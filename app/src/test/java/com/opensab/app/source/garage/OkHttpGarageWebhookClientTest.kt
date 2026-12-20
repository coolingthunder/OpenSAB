package com.opensab.app.source.garage

import com.opensab.domain.garage.GarageAction
import com.opensab.domain.garage.GarageHttpMethod
import com.opensab.domain.garage.GarageTriggerResult
import com.opensab.logging.Log
import com.opensab.logging.LogSink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class OkHttpGarageWebhookClientTest {

    @Test
    fun rejectsNonHttpSchemesBeforeMakingNetworkCall() = runBlocking {
        var called = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                called = true
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody())
                    .build()
            }
            .build()
        val webhookClient = OkHttpGarageWebhookClient(client)

        val result = webhookClient.trigger(
            GarageAction(id = "1", name = "Bad", url = "file:///etc/passwd"),
            bearerToken = null,
        )

        assertTrue(result is GarageTriggerResult.Failure)
        assertEquals(false, called)
    }

    @Test
    fun sendsPostWithBearerHeaderAndReturnsSuccessOn2xx() = runBlocking {
        var capturedAuth: String? = null
        var capturedMethod: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedAuth = req.header("Authorization")
                capturedMethod = req.method
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(202)
                    .message("Accepted")
                    .body("ok".toResponseBody())
                    .build()
            }
            .build()
        val webhookClient = OkHttpGarageWebhookClient(client)

        val result = webhookClient.trigger(
            GarageAction(
                id = "home",
                name = "Garage",
                url = "https://ha.local/api/webhook/open",
                method = GarageHttpMethod.POST,
                body = """{"door":"main"}""",
            ),
            bearerToken = "super-secret",
        )

        assertEquals(GarageTriggerResult.Success(202), result)
        assertEquals("Bearer super-secret", capturedAuth)
        assertEquals("POST", capturedMethod)
    }

    @Test
    fun sendsGetWithoutAuthHeaderWhenTokenIsNullAndReportsNon2xxAsFailure() = runBlocking {
        var capturedAuth: String? = "sentinel"
        var capturedMethod: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedAuth = req.header("Authorization")
                capturedMethod = req.method
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body("".toResponseBody())
                    .build()
            }
            .build()
        val webhookClient = OkHttpGarageWebhookClient(client)

        val result = webhookClient.trigger(
            GarageAction(
                id = "gate",
                name = "Gate",
                url = "http://garage.example/trigger",
                method = GarageHttpMethod.GET,
            ),
            bearerToken = null,
        )

        assertNull(capturedAuth)
        assertEquals("GET", capturedMethod)
        assertEquals(GarageTriggerResult.Failure("HTTP 401", httpCode = 401), result)
    }

    @Test
    fun cancellingCoroutineCancelsUnderlyingOkHttpCall() = runBlocking {
        val enteredInterceptor = CountDownLatch(1)
        val cancelObserved = CountDownLatch(1)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                enteredInterceptor.countDown()
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
                while (System.nanoTime() < deadline) {
                    if (chain.call().isCanceled()) {
                        cancelObserved.countDown()
                        throw IOException("Canceled")
                    }
                    Thread.sleep(10)
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody())
                    .build()
            }
            .build()
        val webhookClient = OkHttpGarageWebhookClient(client)
        val caughtCancellation = AtomicBoolean(false)

        val job = launch(Dispatchers.Default) {
            try {
                webhookClient.trigger(
                    GarageAction(id = "slow", name = "Slow", url = "http://garage.example/slow"),
                    bearerToken = null,
                )
            } catch (_: CancellationException) {
                caughtCancellation.set(true)
            }
        }

        assertTrue("Interceptor never started", enteredInterceptor.await(2, TimeUnit.SECONDS))
        job.cancel()
        job.join()

        assertTrue(
            "Coroutine cancellation must cancel the OkHttp call",
            cancelObserved.await(2, TimeUnit.SECONDS),
        )
        assertTrue("CancellationException must propagate rather than turning into Failure", caughtCancellation.get())
    }

    @Test
    fun logsActualMessageInsteadOfSwallowingItBehindTag() = runBlocking {
        val logged = mutableListOf<String>()
        val sink = LogSink { _, _, message, _ -> if (message != null) logged += message }
        Log.install(sink)
        try {
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("".toResponseBody())
                        .build()
                }
                .build()
            OkHttpGarageWebhookClient(client).trigger(
                GarageAction(id = "home", name = "Garage", url = "https://ha.local/webhook"),
                bearerToken = "never-log-this-token",
            )

            assertTrue("Expected garage action message in logs, got $logged", logged.any { it.contains("garage", ignoreCase = true) })
            assertFalse("Log message must not be a bare class tag", logged.any { it == "OkHttpGarageWebhookClient" })
            assertFalse("Bearer token must never be logged", logged.any { it.contains("never-log-this-token") })
        } finally {
            Log.uninstall(sink)
        }
    }

    @Test
    fun rejectsNonAsciiAndControlCharTokensAsFailureWithoutThrowingOrLeaking() = runBlocking {
        var networkCalls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                networkCalls++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody())
                    .build()
            }
            .build()
        val webhookClient = OkHttpGarageWebhookClient(client)
        val logged = mutableListOf<String>()
        val sink = LogSink { _, _, message, _ -> if (message != null) logged += message }
        Log.install(sink)
        try {
            val invalidTokens = listOf(
                "secret-tokén-non-ascii",
                "secret-crlf\r\nX-Injected: true",
                "secret-nul\u0000value",
                "secret-tab\tvalue",
                "secret-del\u007Fvalue",
            )
            for (badToken in invalidTokens) {
                val result = webhookClient.trigger(
                    GarageAction(id = "home", name = "Garage", url = "https://ha.local/webhook"),
                    bearerToken = badToken,
                )
                assertTrue("Expected Failure for invalid token, got $result", result is GarageTriggerResult.Failure)
                val reason = (result as GarageTriggerResult.Failure).reason
                assertFalse("Failure reason must not leak bearer token", reason.contains("secret-"))
            }
            assertEquals("Invalid tokens must never reach the network", 0, networkCalls)
            assertFalse("Logs must never leak invalid bearer tokens", logged.any { it.contains("secret-") })
        } finally {
            Log.uninstall(sink)
        }
    }
}
