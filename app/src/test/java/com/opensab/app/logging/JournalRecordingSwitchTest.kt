package com.opensab.app.logging

import com.opensab.domain.settings.AppSettings
import com.opensab.domain.settings.FakeSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JournalRecordingSwitchTest {

    @Test
    fun deliversDistinctSettingChangesToTheJournal() = runTest {
        val settings = FakeSettingsRepository(AppSettings(sessionJournalEnabled = true))
        val observed = mutableListOf<Boolean>()
        val switch = JournalRecordingSwitch(settings, backgroundScope)

        switch.start { observed += it }
        runCurrent()
        assertEquals(listOf(true), observed)

        // Unrelated setting change does not re-notify.
        settings.updateSettings { it.copy(sessionLogLimitMb = 100) }
        runCurrent()
        assertEquals(listOf(true), observed)

        settings.updateSettings { it.copy(sessionJournalEnabled = false) }
        runCurrent()
        assertEquals(listOf(true, false), observed)

        settings.updateSettings { it.copy(sessionJournalEnabled = true) }
        runCurrent()
        assertEquals(listOf(true, false, true), observed)
    }
}
