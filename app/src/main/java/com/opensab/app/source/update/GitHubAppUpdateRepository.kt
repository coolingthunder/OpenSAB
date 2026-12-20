package com.opensab.app.source.update

import com.opensab.domain.update.AppReleaseInfo
import com.opensab.domain.update.AppUpdateError
import com.opensab.domain.update.AppUpdateException
import com.opensab.domain.update.AppUpdateRepository
import com.opensab.domain.update.AppVersion
import com.opensab.domain.update.GitHubReleaseParseResult
import com.opensab.domain.update.GitHubReleaseParser
import com.opensab.logging.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Fetches the latest stable OpenSAB release from GitHub Releases and compares its SemVer against
 * the installed [currentVersion].
 */
class GitHubAppUpdateRepository(
    private val currentVersion: AppVersion,
    private val client: OkHttpClient,
    private val endpointUrl: String = GitHubReleaseParser.RELEASES_LATEST_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppUpdateRepository {

    override suspend fun checkForUpdate(): Result<AppReleaseInfo?> = withContext(ioDispatcher) {
        val request = Request.Builder()
            .url(endpointUrl)
            .header("Accept", GITHUB_JSON_ACCEPT)
            .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
            .header("User-Agent", "OpenSAB-Android/$currentVersion")
            .get()
            .build()

        client.newCall(request).awaitResult { response ->
            if (response.code == 404) {
                return@awaitResult Result.success(null)
            }
            if (!response.isSuccessful) {
                Log.w("Update check HTTP %d", response.code)
                return@awaitResult Result.failure(
                    AppUpdateException(
                        error = AppUpdateError.HttpStatus(response.code),
                        message = "HTTP ${response.code}",
                    )
                )
            }
            val rawBody = response.body?.string().orEmpty()
            when (val parsed = GitHubReleaseParser.parseResult(rawBody)) {
                is GitHubReleaseParseResult.Release -> {
                    if (parsed.info.version > currentVersion) {
                        Result.success(parsed.info)
                    } else {
                        Result.success(null)
                    }
                }
                GitHubReleaseParseResult.NoEligibleRelease -> Result.success(null)
                is GitHubReleaseParseResult.MalformedPayload -> {
                    Log.w("Update check malformed payload: %s", parsed.reason)
                    Result.failure(
                        AppUpdateException(
                            error = AppUpdateError.Unknown,
                            message = "Malformed release payload: ${parsed.reason}",
                        )
                    )
                }
            }
        }
    }

    private suspend fun Call.awaitResult(
        onHttpResponse: (Response) -> Result<AppReleaseInfo?>,
    ): Result<AppReleaseInfo?> = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isActive) return
                Log.w("Update check network error: %s", e.javaClass.simpleName)
                cont.resume(Result.failure(AppUpdateException(AppUpdateError.Network, "Network error", e)))
            }

            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use(onHttpResponse)
                } catch (e: IOException) {
                    if (!cont.isActive) return
                    Log.w("Update check network error: %s", e.javaClass.simpleName)
                    Result.failure(AppUpdateException(AppUpdateError.Network, "Network error", e))
                } catch (e: Exception) {
                    if (!cont.isActive) return
                    Log.w("Update check unexpected error: %s", e.javaClass.simpleName)
                    Result.failure(AppUpdateException(AppUpdateError.Unknown, "Unexpected error", e))
                }
                if (cont.isActive) {
                    cont.resume(result)
                }
            }
        })
    }

    companion object {
        private const val GITHUB_JSON_ACCEPT = "application/vnd.github+json"
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val TIMEOUT_SECONDS = 8L
        private const val CALL_TIMEOUT_SECONDS = 15L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }
}
