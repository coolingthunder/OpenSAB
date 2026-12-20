package com.opensab.app.source.ai

import com.opensab.domain.ai.AiModelState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/** Snapshot of the currently installed model file and its monotonic replacement generation. */
data class ActiveModelDescriptor(
    val file: File,
    val displayName: String,
    val sizeBytes: Long,
    val generation: Long,
    val catalogId: String? = null,
)

@Serializable
private data class StoredModelMeta(
    val displayName: String,
    val catalogId: String? = null,
)

/**
 * Sole owner of the local LLM model file and staging directory inside private app storage
 * (`<root>/model.litertlm` or `<root>/model.task`).
 *
 * All writes, promotions and deletions are serialized under [storeMutex] using unique per-operation
 * staging files (`*.part`), and every candidate is validated for minimum size and either LiteRT-LM
 * (`LITERTLM`) or MediaPipe `.task` ZIP (`PK\x03\x04`) magic before atomically replacing the active
 * model and clearing any stale runtime weight cache.
 */
class LocalModelStore(
    private val directory: File,
    private val minValidBytes: Long = DEFAULT_MIN_MODEL_BYTES,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val requireZipHeader: Boolean = true,
    private val cacheDirectory: File? = null,
) {
    private val modelFile: File get() = File(directory, MODEL_FILE_NAME)
    private val liteRtLmFile: File get() = File(directory, MODEL_LITERTLM_FILE_NAME)
    private val metaFile: File get() = File(directory, META_FILE_NAME)

    private val storeMutex = Mutex()
    private val generationCounter = AtomicLong(1L)

    private val _state = MutableStateFlow<AiModelState>(AiModelState.NotInstalled)
    val state: StateFlow<AiModelState> = _state.asStateFlow()

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    init {
        cleanupOrphanPartFiles()
        migrateMisnamedLiteRtLmBundle()
        _state.value = readCurrentState()
    }

    fun currentGeneration(): Long = generationCounter.get()

    fun activeModelFile(): File? =
        liteRtLmFile.takeIf { it.isFile && it.length() >= minValidBytes }
            ?: modelFile.takeIf { it.isFile && it.length() >= minValidBytes }

    fun activeModelDescriptor(): ActiveModelDescriptor? {
        val file = activeModelFile() ?: return null
        val meta = readSavedMeta(file)
        return ActiveModelDescriptor(
            file = file,
            displayName = meta.displayName,
            sizeBytes = file.length(),
            generation = generationCounter.get(),
            catalogId = meta.catalogId,
        )
    }

    /** Allocates a unique staging file inside [directory] for an in-progress download or import. */
    fun createStagingFile(): File {
        directory.mkdirs()
        return File(directory, "model.${UUID.randomUUID()}.part")
    }

    /** Returns available bytes on the filesystem holding [directory], or `0L` if unknown. */
    fun usableSpaceBytes(): Long {
        directory.mkdirs()
        return directory.usableSpace
    }

    suspend fun promoteStagedFile(
        staged: File,
        displayName: String,
        catalogId: String? = null,
    ): Result<File> =
        withContext(ioDispatcher) {
            storeMutex.withLock {
                promoteLocked(staged, displayName, catalogId)
            }
        }

    fun refresh() {
        _state.value = readCurrentState()
    }

    suspend fun importFrom(
        displayName: String,
        expectedSizeBytes: Long? = null,
        openInput: () -> InputStream?,
    ): Result<File> = withContext(ioDispatcher) {
        storeMutex.withLock {
            _importing.value = true
            val staged = createStagingFile()
            try {
                if (expectedSizeBytes != null && expectedSizeBytes > 0L) {
                    val freeBytes = directory.usableSpace
                    if (freeBytes > 0L && freeBytes < expectedSizeBytes + FREE_SPACE_MARGIN_BYTES) {
                        return@withLock Result.failure(IOException("Not enough free storage space"))
                    }
                }
                val input = openInput()
                    ?: return@withLock Result.failure(IOException("Could not open model stream"))
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                input.use { stream ->
                    staged.outputStream().buffered().use { out ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = stream.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                val inferredCatalogId = displayName
                    .takeIf { it.contains("opensab-assist", ignoreCase = true) }
                    ?.let { "opensab-assist-saf" }
                promoteLocked(staged, displayName, catalogId = inferredCatalogId)
            } catch (ce: CancellationException) {
                staged.delete()
                throw ce
            } catch (e: Exception) {
                staged.delete()
                Result.failure(e)
            } finally {
                _importing.value = false
            }
        }
    }

    suspend fun delete(): Boolean = withContext(ioDispatcher) {
        storeMutex.withLock {
            cleanupOrphanPartFiles()
            clearRuntimeCache()
            metaFile.delete()
            val deletedTask = !modelFile.exists() || modelFile.delete()
            val deletedLiteRtLm = !liteRtLmFile.exists() || liteRtLmFile.delete()
            generationCounter.incrementAndGet()
            _state.value = readCurrentState()
            deletedTask && deletedLiteRtLm
        }
    }

    private fun promoteLocked(
        staged: File,
        displayName: String,
        catalogId: String?,
    ): Result<File> {
        var deletedExisting = false
        return try {
            val size = staged.length()
            if (!staged.isFile || size < minValidBytes) {
                staged.delete()
                return Result.failure(IllegalArgumentException("Model file is too small ($size bytes)"))
            }
            if (requireZipHeader && !hasSupportedModelHeader(staged)) {
                staged.delete()
                return Result.failure(IllegalArgumentException("Invalid .task or .litertlm bundle header"))
            }
            val targetFile = if (isLiteRtLmHeader(staged)) liteRtLmFile else modelFile
            for (existing in listOf(modelFile, liteRtLmFile)) {
                if (existing.exists()) {
                    if (!existing.delete()) {
                        staged.delete()
                        if (deletedExisting) _state.value = readCurrentState()
                        return Result.failure(IOException("Could not replace existing model file"))
                    }
                    deletedExisting = true
                }
            }
            if (!staged.renameTo(targetFile)) {
                staged.delete()
                if (deletedExisting) _state.value = readCurrentState()
                return Result.failure(IOException("Could not finalize model file"))
            }
            clearRuntimeCache()
            val cleanName = displayName.ifBlank { targetFile.name }
            val cleanCatalogId = catalogId?.trim()?.takeIf { it.isNotEmpty() }
            writeMetaQuietly(StoredModelMeta(displayName = cleanName, catalogId = cleanCatalogId))
            generationCounter.incrementAndGet()
            _state.value = AiModelState.Installed(cleanName, size)
            Result.success(targetFile)
        } catch (e: Exception) {
            staged.delete()
            if (deletedExisting) _state.value = readCurrentState()
            Result.failure(e)
        }
    }

    private fun clearRuntimeCache() {
        cacheDirectory?.takeIf { it.exists() }?.deleteRecursively()
    }

    private fun writeMetaQuietly(meta: StoredModelMeta) {
        try {
            metaFile.writeText(metaJson.encodeToString(StoredModelMeta.serializer(), meta))
        } catch (_: IOException) {
            // Metadata write failure is non-fatal; model file stays usable as generic.
        }
    }

    private fun cleanupOrphanPartFiles() {
        directory.listFiles { _, name -> name.endsWith(".part") }?.forEach { it.delete() }
    }

    private fun migrateMisnamedLiteRtLmBundle() {
        if (modelFile.isFile && !liteRtLmFile.exists() && isLiteRtLmHeader(modelFile)) {
            modelFile.renameTo(liteRtLmFile)
        }
    }

    private fun isLiteRtLmHeader(file: File): Boolean {
        if (file.length() < LITERTLM_MAGIC.size) return false
        val header = ByteArray(LITERTLM_MAGIC.size)
        val read = try {
            file.inputStream().use { it.read(header) }
        } catch (_: IOException) {
            return false
        }
        return read == LITERTLM_MAGIC.size && header.contentEquals(LITERTLM_MAGIC)
    }

    private fun hasSupportedModelHeader(file: File): Boolean {
        if (file.length() < ZIP_MAGIC.size) return false
        val header = ByteArray(LITERTLM_MAGIC.size)
        val read = file.inputStream().use { it.read(header) }
        if (read < ZIP_MAGIC.size) return false
        val isZip = ZIP_MAGIC.indices.all { header[it] == ZIP_MAGIC[it] }
        val isLiteRtLm = read == LITERTLM_MAGIC.size && header.contentEquals(LITERTLM_MAGIC)
        return isZip || isLiteRtLm
    }

    private fun readSavedMeta(file: File): StoredModelMeta {
        val raw = try {
            metaFile.takeIf { it.isFile }?.readText()?.trim()
        } catch (_: IOException) {
            null
        }
        if (raw.isNullOrEmpty()) return StoredModelMeta(displayName = file.name, catalogId = null)
        if (raw.startsWith("{")) {
            try {
                val parsed = metaJson.decodeFromString(StoredModelMeta.serializer(), raw)
                val name = parsed.displayName.trim().ifEmpty { file.name }
                val id = parsed.catalogId?.trim()?.takeIf { it.isNotEmpty() }
                return StoredModelMeta(displayName = name, catalogId = id)
            } catch (_: Exception) {
                // Fall through to legacy plain-text handling.
            }
        }
        return StoredModelMeta(displayName = raw, catalogId = null)
    }

    private fun readCurrentState(): AiModelState {
        val file = activeModelFile() ?: return AiModelState.NotInstalled
        return AiModelState.Installed(readSavedMeta(file).displayName, file.length())
    }

    companion object {
        const val MODEL_FILE_NAME: String = "model.task"
        const val MODEL_LITERTLM_FILE_NAME: String = "model.litertlm"
        const val LITERTLM_CACHE_DIR_NAME: String = "litertlm"
        const val META_FILE_NAME: String = "model.meta"
        const val DEFAULT_MIN_MODEL_BYTES: Long = 1024L * 1024L
        private const val COPY_BUFFER_SIZE = 64 * 1024
        private const val FREE_SPACE_MARGIN_BYTES = 64L * 1024L * 1024L
        private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        private val LITERTLM_MAGIC = "LITERTLM".toByteArray(Charsets.US_ASCII)
        private val metaJson = Json { ignoreUnknownKeys = true }
    }
}
