package com.opensab.app.source.update

import com.opensab.domain.update.AppUpdateError
import com.opensab.domain.update.AppUpdateException
import com.opensab.domain.update.AppVersion
import com.opensab.domain.update.GitHubReleaseParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class GitHubAppUpdateRepositoryTest {

    @Test
    fun callTimeoutCompletesWithNetworkFailure() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setHeadersDelay(4, TimeUnit.SECONDS).setBody("{}"))
            val url = server.url("/")
            val client = OkHttpClient.Builder()
                .callTimeout(300, TimeUnit.MILLISECONDS)
                .addInterceptor { it.proceed(it.request().newBuilder().url(url).build()) }
                .build()
            val repo = GitHubAppUpdateRepository(AppVersion(1, 0, 2), client)
            val result = withTimeout(2000) { repo.checkForUpdate() }
            assertEquals(1, server.requestCount)
            assertEquals(AppUpdateError.Network, (result.exceptionOrNull() as AppUpdateException).error)
        }
    }

    private fun releaseJson(tag: String): String = """
        {
          "tag_name": "$tag",
          "draft": false,
          "prerelease": false,
          "html_url": "${GitHubReleaseParser.RELEASES_HTML_URL}/tag/$tag",
          "body": "Release notes for $tag",
          "assets": [
            {
              "name": "OpenSAB-$tag.apk",
              "size": 12000000,
              "browser_download_url": "${GitHubReleaseParser.ALLOWED_APK_URL_PREFIX}$tag/OpenSAB-$tag.apk"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun returnsNewerReleaseAndSendsGitHubJsonAcceptHeader() = runBlocking {
        var capturedAccept: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                capturedAccept = chain.request().header("Accept")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(releaseJson("v1.0.3").toResponseBody())
                    .build()
            }
            .build()

        val repo = GitHubAppUpdateRepository(
            currentVersion = AppVersion(1, 0, 2),
            client = client,
        )

        val result = repo.checkForUpdate()

        assertEquals("application/vnd.github+json", capturedAccept)
        assertTrue(result.isSuccess)
        assertEquals(AppVersion(1, 0, 3), result.getOrNull()?.version)
    }

    @Test
    fun returnsNullWhenInstalledVersionIsSameOrNewer() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(releaseJson("v1.0.2").toResponseBody())
                    .build()
            }
            .build()

        val sameVersionRepo = GitHubAppUpdateRepository(AppVersion(1, 0, 2), client)
        val newerLocalRepo = GitHubAppUpdateRepository(AppVersion(1, 1, 0), client)

        assertNull(sameVersionRepo.checkForUpdate().getOrThrow())
        assertNull(newerLocalRepo.checkForUpdate().getOrThrow())
    }

    @Test
    fun returnsNullOn404WhenNoReleaseExistsYet() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("".toResponseBody())
                    .build()
            }
            .build()

        val repo = GitHubAppUpdateRepository(AppVersion(1, 0, 2), client)

        assertNull(repo.checkForUpdate().getOrThrow())
    }

    @Test
    fun returnsHttpStatusFailureOnRateLimitOrServerError() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(403)
                    .message("Forbidden")
                    .body("rate limited".toResponseBody())
                    .build()
            }
            .build()

        val repo = GitHubAppUpdateRepository(AppVersion(1, 0, 2), client)

        val result = repo.checkForUpdate()

        assertTrue(result.isFailure)
        val err = result.exceptionOrNull() as AppUpdateException
        assertEquals(AppUpdateError.HttpStatus(403), err.error)
    }

    @Test
    fun returnsNetworkFailureOnIoException() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { throw IOException("offline") }
            .build()

        val repo = GitHubAppUpdateRepository(AppVersion(1, 0, 2), client)

        val result = repo.checkForUpdate()

        assertTrue(result.isFailure)
        val err = result.exceptionOrNull() as AppUpdateException
        assertEquals(AppUpdateError.Network, err.error)
    }

    @Test
    fun returnsFailureOnMalformedOrUnparseableJsonSoCheckIsNotThrottled() = runBlocking {
        val badBodies = listOf(
            "{truncated json",
            "",
            "{}",
            "<html><body>Captive portal</body></html>",
        )
        for (body in badBodies) {
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body.toResponseBody())
                        .build()
                }
                .build()

            val repo = GitHubAppUpdateRepository(AppVersion(1, 0, 2), client)
            val result = repo.checkForUpdate()

            assertTrue("Expected failure for malformed body '$body'", result.isFailure)
            assertTrue(result.exceptionOrNull() is AppUpdateException)
        }
    }

    @Test
    fun cancelsInFlightOkHttpCallWhenCoroutineIsCancelled() = runBlocking {
        val started = CountDownLatch(1)
        val canceled = CountDownLatch(1)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                started.countDown()
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (!chain.call().isCanceled() && System.nanoTime() < deadline) {
                    Thread.sleep(10)
                }
                if (chain.call().isCanceled()) {
                    canceled.countDown()
                }
                throw IOException("Canceled")
            }
            .build()

        val repo = GitHubAppUpdateRepository(AppVersion(1, 0, 2), client)
        var caughtCancel = false
        val job = async(Dispatchers.Default) {
            try {
                repo.checkForUpdate()
            } catch (ce: CancellationException) {
                caughtCancel = true
                throw ce
            }
        }

        assertTrue("Request must enter interceptor", started.await(3, TimeUnit.SECONDS))
        job.cancel()
        runCatching { job.await() }

        assertTrue("Cancelling coroutine must cancel underlying OkHttp call", canceled.await(3, TimeUnit.SECONDS))
        assertTrue("CancellationException must propagate", caughtCancel)
    }

    @Test
    fun defaultClientDisablesSslDowngradeRedirectsAndUsesTimeouts() {
        val client = GitHubAppUpdateRepository.defaultClient()

        assertEquals(false, client.followSslRedirects)
        assertEquals(8_000, client.connectTimeoutMillis)
        assertEquals(8_000, client.readTimeoutMillis)
        assertEquals(15_000, client.callTimeoutMillis)
    }
}
