package com.opensab.app.source.ai

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import com.opensab.domain.ai.LocalAiEngine
import com.opensab.logging.Log

/**
 * Releases the local LLM from RAM whenever Android signals memory pressure.
 *
 * **Owner:** [com.opensab.app.OpenSabApplication], which registers it for the process lifetime.
 * Calls [LocalAiEngine.requestUnload] (non-blocking) so `onTrimMemory` never stalls the main thread.
 */
class MemoryPressureObserver(
    private val engine: LocalAiEngine,
) : ComponentCallbacks2 {

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        val isRealPressure = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE
        if (isRealPressure) {
            Log.i("Trim memory level $level; requesting local AI unload")
            engine.requestUnload()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Required by ComponentCallbacks2")
    override fun onLowMemory() {
        Log.i("System low memory; requesting local AI unload")
        engine.requestUnload()
    }
}
