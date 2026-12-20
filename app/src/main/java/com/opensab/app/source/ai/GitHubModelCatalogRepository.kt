package com.opensab.app.source.ai

import com.opensab.domain.ai.AiModelCatalog
import com.opensab.domain.ai.AiModelCatalogEntry
import com.opensab.domain.ai.ModelCatalogRepository
import com.opensab.domain.ai.ModelManifestParser
import com.opensab.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Fetches the versioned `manifest.json` from the official OpenSAB GitHub Releases endpoint so
 * newer model builds become available without reinstalling the APK.
 *
 * Falls back to [AiModelCatalog.ASSIST_MODEL] whenever offline, timed out, or if the manifest
 * fails origin, SHA-256, or runtime-version validation.
 */
class GitHubModelCatalogRepository(
    client: OkHttpClient,
    private val manifestUrl: String = AiModelCatalog.MANIFEST_URL,
) : ModelCatalogRepository {

    private val manifestClient: OkHttpClient = client.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    override suspend fun resolveLatest(): AiModelCatalogEntry = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(manifestUrl)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .build()
            manifestClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.d("AI manifest fetch returned HTTP %d; using built-in catalog", response.code)
                    return@withContext AiModelCatalog.ASSIST_MODEL
                }
                val raw = response.body?.string().orEmpty()
                val parsed = ModelManifestParser.parse(raw)
                if (parsed == null) {
                    Log.w("AI manifest failed validation; using built-in catalog")
                    AiModelCatalog.ASSIST_MODEL
                } else {
                    Log.i("Resolved remote AI model manifest: %s (%d bytes)", parsed.id, parsed.sizeBytes)
                    parsed
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("AI manifest unavailable (%s); using built-in catalog", e.javaClass.simpleName)
            AiModelCatalog.ASSIST_MODEL
        }
    }
}
