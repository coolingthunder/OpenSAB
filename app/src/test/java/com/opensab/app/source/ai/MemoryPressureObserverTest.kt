package com.opensab.app.source.ai

import android.content.ComponentCallbacks2
import com.opensab.domain.ai.FakeLocalAiEngine
import org.junit.Assert.assertEquals
import org.junit.Test

@Suppress("DEPRECATION")
class MemoryPressureObserverTest {

    @Test
    fun unloadsOnRealMemoryPressureOnly() {
        val engine = FakeLocalAiEngine()
        val observer = MemoryPressureObserver(engine)

        observer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        observer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        observer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_MODERATE)
        observer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)

        assertEquals(4, engine.unloadRequests)
    }

    @Test
    fun ignoresUiHiddenBackgroundAndRunningModerate() {
        val engine = FakeLocalAiEngine()
        val observer = MemoryPressureObserver(engine)

        observer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
        observer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        observer.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)

        assertEquals(0, engine.unloadRequests)
    }

    @Test
    fun unloadsOnLowMemory() {
        val engine = FakeLocalAiEngine()
        val observer = MemoryPressureObserver(engine)

        @Suppress("DEPRECATION")
        observer.onLowMemory()

        assertEquals(1, engine.unloadRequests)
    }
}
