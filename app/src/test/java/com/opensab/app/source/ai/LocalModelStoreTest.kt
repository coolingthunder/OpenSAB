package com.opensab.app.source.ai

import com.opensab.domain.ai.AiModelState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream

class LocalModelStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun startsNotInstalledWhenDirectoryIsEmpty() {
        val store = LocalModelStore(tempFolder.newFolder("ai"), minValidBytes = 16L)
        assertEquals(AiModelState.NotInstalled, store.state.value)
        assertNull(store.activeModelFile())
    }

    private fun validTaskPayload(size: Int = 32): ByteArray = ByteArray(size) { 0x42 }.apply {
        this[0] = 0x50
        this[1] = 0x4B
        this[2] = 0x03
        this[3] = 0x04
    }

    @Test
    fun importsAtomicallyAndDeletesCleanly() = runTest {
        val dir = tempFolder.newFolder("ai")
        val store = LocalModelStore(dir, minValidBytes = 16L)
        val payload = validTaskPayload(32)
        val initialGen = store.currentGeneration()

        val imported = store.importFrom("gemma-3-1b.task") { ByteArrayInputStream(payload) }
        assertTrue(imported.isSuccess)
        assertEquals(AiModelState.Installed("gemma-3-1b.task", 32L), store.state.value)
        assertNotNull(store.activeModelFile())
        assertTrue(store.currentGeneration() > initialGen)

        assertTrue(store.delete())
        assertEquals(AiModelState.NotInstalled, store.state.value)
        assertNull(store.activeModelFile())
    }

    @Test
    fun rejectsNonZipArchiveHeaderWithoutInstalling() = runTest {
        val dir = tempFolder.newFolder("ai")
        val store = LocalModelStore(dir, minValidBytes = 16L)
        val corrupt = ByteArray(64) { 0x42 }

        val result = store.importFrom("fake.task") { ByteArrayInputStream(corrupt) }
        assertTrue(result.isFailure)
        assertEquals(AiModelState.NotInstalled, store.state.value)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun cleansUpOrphanPartFilesOnStartup() {
        val dir = tempFolder.newFolder("ai")
        java.io.File(dir, "model.orphan.part").writeBytes(ByteArray(32))

        LocalModelStore(dir, minValidBytes = 16L)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun rejectsTooSmallFileWithoutLeavingPartBehind() = runTest {
        val dir = tempFolder.newFolder("ai")
        val store = LocalModelStore(dir, minValidBytes = 64L)

        val result = store.importFrom("tiny.task") { ByteArrayInputStream(ByteArray(8)) }
        assertTrue(result.isFailure)
        assertEquals(AiModelState.NotInstalled, store.state.value)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun promoteStagedFilePersistsCatalogIdAcrossStoreRestart() = runTest {
        val dir = tempFolder.newFolder("ai")
        val store = LocalModelStore(dir, minValidBytes = 16L)
        val staged = store.createStagingFile()
        staged.writeBytes(validTaskPayload(64))

        val result = store.promoteStagedFile(staged, "OpenSAB Assist v1", catalogId = "opensab-assist-v1")
        assertTrue(result.isSuccess)
        assertEquals("opensab-assist-v1", store.activeModelDescriptor()?.catalogId)

        val reloaded = LocalModelStore(dir, minValidBytes = 16L)
        val descriptor = reloaded.activeModelDescriptor()
        assertNotNull(descriptor)
        assertEquals("OpenSAB Assist v1", descriptor!!.displayName)
        assertEquals("opensab-assist-v1", descriptor.catalogId)
    }

    @Test
    fun safImportLeavesCatalogIdNull() = runTest {
        val dir = tempFolder.newFolder("ai")
        val store = LocalModelStore(dir, minValidBytes = 16L)

        val imported = store.importFrom("custom.task") { ByteArrayInputStream(validTaskPayload(32)) }
        assertTrue(imported.isSuccess)
        assertNull(store.activeModelDescriptor()?.catalogId)
    }

    @Test
    fun readsLegacyPlainTextMetaFileWithNullCatalogId() {
        val dir = tempFolder.newFolder("ai")
        java.io.File(dir, LocalModelStore.MODEL_FILE_NAME).writeBytes(validTaskPayload(48))
        java.io.File(dir, LocalModelStore.META_FILE_NAME).writeText("Qwen 2.5 0.5B Instruct")

        val store = LocalModelStore(dir, minValidBytes = 16L)
        val descriptor = store.activeModelDescriptor()
        assertNotNull(descriptor)
        assertEquals("Qwen 2.5 0.5B Instruct", descriptor!!.displayName)
        assertNull(descriptor.catalogId)
    }

    @Test
    fun acceptsLiteRtLmMagicHeader() = runTest {
        val dir = tempFolder.newFolder("ai")
        val store = LocalModelStore(dir, minValidBytes = 16L)
        val payload = ByteArray(64) { 0x11 }.apply {
            "LITERTLM".toByteArray(Charsets.US_ASCII).copyInto(this)
        }

        val imported = store.importFrom("opensab-assist.litertlm") { ByteArrayInputStream(payload) }
        assertTrue(imported.isSuccess)
        assertEquals(AiModelState.Installed("opensab-assist.litertlm", 64L), store.state.value)
        assertEquals("opensab-assist-saf", store.activeModelDescriptor()?.catalogId)
        assertEquals(LocalModelStore.MODEL_LITERTLM_FILE_NAME, store.activeModelFile()?.name)
    }

    @Test
    fun migratesPreviouslySavedLiteRtLmFileFromDotTaskToDotLiteRtLm() {
        val dir = tempFolder.newFolder("ai")
        val payload = ByteArray(64) { 0x11 }.apply {
            "LITERTLM".toByteArray(Charsets.US_ASCII).copyInto(this)
        }
        java.io.File(dir, LocalModelStore.MODEL_FILE_NAME).writeBytes(payload)

        val store = LocalModelStore(dir, minValidBytes = 16L)
        assertEquals(LocalModelStore.MODEL_LITERTLM_FILE_NAME, store.activeModelFile()?.name)
        assertFalse(java.io.File(dir, LocalModelStore.MODEL_FILE_NAME).exists())
    }

    @Test
    fun deleteAndPromoteClearDedicatedRuntimeCacheDirectory() = runTest {
        val dir = tempFolder.newFolder("ai")
        val cacheDir = tempFolder.newFolder("litertlm-cache")
        val cachedWeights = java.io.File(cacheDir, "xnnpack_weights.bin").apply { writeBytes(ByteArray(32)) }
        val store = LocalModelStore(dir, minValidBytes = 16L, cacheDirectory = cacheDir)
        val payload = ByteArray(64) { 0x11 }.apply {
            "LITERTLM".toByteArray(Charsets.US_ASCII).copyInto(this)
        }

        assertTrue(store.importFrom("opensab-assist.litertlm") { ByteArrayInputStream(payload) }.isSuccess)
        assertFalse(cachedWeights.exists())

        cacheDir.mkdirs()
        val cachedAfterLoad = java.io.File(cacheDir, "xnnpack_weights.bin").apply { writeBytes(ByteArray(32)) }
        assertTrue(store.delete())
        assertFalse(cachedAfterLoad.exists())
    }
}
