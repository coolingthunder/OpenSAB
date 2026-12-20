package com.opensab.app.source.ai

import com.opensab.domain.ai.AiModelCatalogEntry
import com.opensab.domain.ai.AiModelState
import com.opensab.domain.ai.HardwareAiTier
import com.opensab.domain.ai.PromptFormat
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class LocalModelDownloaderTest {

    private lateinit var rootDir: File
    private lateinit var store: LocalModelStore

    @Before
    fun setUp() {
        rootDir = Files.createTempDirectory("opensab-dl-test").toFile()
        store = LocalModelStore(rootDir, minValidBytes = 16L)
    }

    @After
    fun tearDown() {
        rootDir.deleteRecursively()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun downloadsVerifiesSha256AndInstallsModelAtomically() = runBlocking {
        val payload = ByteArray(128) { (it % 251).toByte() }.apply {
            this[0] = 0x50
            this[1] = 0x4B
            this[2] = 0x03
            this[3] = 0x04
        }
        val entry = AiModelCatalogEntry(
            id = "test-model",
            displayName = "Test Model",
            fileName = "test.task",
            sizeBytes = payload.size.toLong(),
            minRamGb = 4,
            minTier = HardwareAiTier.LIGHT,
            license = "Apache 2.0",
            directDownloadUrl = "https://models.example/test.task",
            sha256 = sha256Hex(payload),
            browserPageUrl = "https://models.example",
            promptFormat = PromptFormat.GENERIC_V1,
        )
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody())
                    .build()
            }
            .build()

        val downloader = LocalModelDownloader(store, client)
        val result = downloader.download(entry)

        assertTrue(result.isSuccess)
        assertEquals(ModelDownloadState.Idle, downloader.state.value)
        assertTrue(store.state.value is AiModelState.Installed)
        assertEquals(payload.size.toLong(), store.activeModelFile()?.length())
    }

    @Test
    fun checksumMismatchDeletesStagedFileAndEmitsFailed() = runBlocking {
        val payload = ByteArray(128) { 9 }
        val entry = AiModelCatalogEntry(
            id = "corrupt-model",
            displayName = "Corrupt",
            fileName = "corrupt.task",
            sizeBytes = payload.size.toLong(),
            minRamGb = 4,
            minTier = HardwareAiTier.LIGHT,
            license = "Apache 2.0",
            directDownloadUrl = "https://models.example/corrupt.task",
            sha256 = "0".repeat(64),
            browserPageUrl = "https://models.example",
            promptFormat = PromptFormat.GENERIC_V1,
        )
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody())
                    .build()
            }
            .build()

        val downloader = LocalModelDownloader(store, client)
        val result = downloader.download(entry)

        assertTrue(result.isFailure)
        assertTrue(downloader.state.value is ModelDownloadState.Failed)
        assertNull(store.activeModelFile())
        assertEquals(AiModelState.NotInstalled, store.state.value)
    }

    @Test
    fun httpErrorEmitsFailedWithoutInstallingModel() = runBlocking {
        val entry = AiModelCatalogEntry(
            id = "missing",
            displayName = "Missing",
            fileName = "missing.task",
            sizeBytes = 64L,
            minRamGb = 4,
            minTier = HardwareAiTier.LIGHT,
            license = "Apache 2.0",
            directDownloadUrl = "https://models.example/missing.task",
            sha256 = "0".repeat(64),
            browserPageUrl = "https://models.example",
            promptFormat = PromptFormat.GENERIC_V1,
        )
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

        val downloader = LocalModelDownloader(store, client)
        val result = downloader.download(entry)

        assertTrue(result.isFailure)
        assertEquals(ModelDownloadState.Failed("missing", "HTTP 404"), downloader.state.value)
        assertNull(store.activeModelFile())
    }
}
