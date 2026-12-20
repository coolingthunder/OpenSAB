package com.opensab.app.logging

import com.opensab.domain.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sole owner of forwarding [com.opensab.domain.settings.AppSettings.sessionJournalEnabled] changes
 * to the process-wide [com.opensab.logging.journal.SessionJournal].
 */
@Singleton
class JournalRecordingSwitch @Inject constructor(
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val lock = Any()
    private var started = false

    fun start(onChanged: (Boolean) -> Unit) {
        synchronized(lock) {
            if (started) return
            started = true
        }
        scope.launch {
            settings.settingsFlow
                .map { it.sessionJournalEnabled }
                .distinctUntilChanged()
                .collect(onChanged)
        }
    }
}
