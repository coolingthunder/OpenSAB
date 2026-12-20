package com.opensab.app.ui.rides.map

import com.opensab.logging.Log
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Cache-first (stale-while-revalidate) loader for the street map style JSON.
 *
 * When a saved copy already exists on disk, [load] returns it immediately without waiting for the
 * network and schedules at most one background refresh per theme and process so the next session
 * picks up style updates. Only the very first launch (no disk copy) waits for HTTP.
 */
class StreetStyleStore(
    private val cache: StyleFileCache,
    private val fetch: suspend (Boolean) -> String?,
) {
    private val memory = ConcurrentHashMap<Boolean, String>()
    private val refreshed = ConcurrentHashMap.newKeySet<Boolean>()

    /** Synchronous in-memory read: non-null once warmed or loaded, so UI renders MapLibre on frame 0. */
    fun peek(dark: Boolean): String? = memory[dark]

    suspend fun load(
        dark: Boolean,
        launchRefresh: (suspend () -> Unit) -> Unit = {},
    ): String? {
        memory[dark]?.let { return it }
        val name = StreetMap.cacheName(dark)
        val cached = cache.read(name)?.takeIf(StreetMap::isStyle)
        if (cached != null) {
            memory[dark] = cached
            if (refreshed.add(dark)) {
                launchRefresh { refresh(dark) }
            }
            return cached
        }
        refreshed.add(dark)
        return refresh(dark)
    }

    suspend fun refresh(dark: Boolean): String? {
        val name = StreetMap.cacheName(dark)
        val fresh = fetch(dark)?.takeIf { body ->
            // A captive portal answers 200 with its own page: it never replaces the saved style.
            StreetMap.isStyle(body).also { if (!it) Log.w("Street map style answer is not a style, ignored") }
        }
        if (fresh != null) {
            memory[dark] = fresh
            try {
                cache.write(name, fresh)
            } catch (unwritable: IOException) {
                Log.w("Street map style not saved: %s", unwritable.javaClass.simpleName)
            }
        }
        return fresh ?: memory[dark] ?: cache.read(name)?.takeIf(StreetMap::isStyle)
    }
}
