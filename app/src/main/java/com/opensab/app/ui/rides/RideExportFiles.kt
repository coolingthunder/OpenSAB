package com.opensab.app.ui.rides

import java.io.File

/** Where an export is written before it is handed to another app: `cache/rides/`. */
interface RideExportFiles {
    fun file(name: String): File

    /** Every exported copy goes: a deleted ride leaves nothing behind in the cache. */
    fun clear()
}

/**
 * [RideExportFiles] in one folder. **Owner of `cache/rides/`**: the graph makes one, the screens
 * write and clear through it, and the activity [sweep]s it when the rider comes back.
 */
class CachedRideExports(private val dir: File) : RideExportFiles {

    override fun file(name: String): File = File(dir.apply { mkdirs() }, name)

    override fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    /** Drops what is older than [maxAgeMillis]; younger files may still be read by the app they went to. */
    fun sweep(nowMillis: Long, maxAgeMillis: Long = MAX_AGE_MILLIS) {
        dir.listFiles()?.filter { nowMillis - it.lastModified() > maxAgeMillis }?.forEach { it.delete() }
    }

    companion object {
        const val MAX_AGE_MILLIS = 3_600_000L
    }
}
