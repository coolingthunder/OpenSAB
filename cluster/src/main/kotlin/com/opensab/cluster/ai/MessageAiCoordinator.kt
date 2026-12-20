package com.opensab.cluster.ai

import com.opensab.domain.ai.AiLimits
import com.opensab.domain.ai.AiSettings
import com.opensab.domain.ai.LocalAiEngine
import com.opensab.domain.message.MessageInfo
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Sole owner of per-message local AI inference jobs during a BLE session.
 *
 * - Immediately publishes the rider's fixed quick replies (0 ms) on every new message.
 * - Preloads the model when the session starts with local AI enabled.
 * - Prioritizes quick replies ahead of long-message summarization so quick replies do not starve
 *   behind summary generation.
 * - Freezes quick-reply updates as soon as the rider opens `ReplyState.Choosing` so the list never
 *   shifts under the handlebar cursor, and restores/publishes the active message's replies on
 *   unfreeze so suggestions from a previous message are never offered for a new one.
 */
class MessageAiCoordinator(
    private val engine: LocalAiEngine,
    private val settings: Flow<AiSettings>,
    private val currentMessage: StateFlow<MessageInfo?>,
    private val canReply: StateFlow<Boolean>,
    private val fixedQuickReplies: StateFlow<List<String>>,
) : MessageSummaryLookup {

    private val _contextualQuickReplies = MutableStateFlow(fixedQuickReplies.value)
    val contextualQuickReplies: StateFlow<List<String>> = _contextualQuickReplies.asStateFlow()

    @Volatile
    private var latestSettings: AiSettings = AiSettings()

    @Volatile
    private var choosingFrozen: Boolean = false

    @Volatile
    private var activeMessage: MessageInfo? = null

    @Volatile
    private var publishedForMessage: MessageInfo? = null

    private val cachedSummary = AtomicReference<Pair<MessageInfo, String>?>(null)

    private val pendingReplies = AtomicReference<Pair<MessageInfo, List<String>>?>(null)

    private val lock = Any()

    private var sessionJob: CompletableJob? = null

    @Volatile
    private var summaryJob: Job? = null

    @Volatile
    private var repliesJob: Job? = null

    @Volatile
    private var hasContextualRepliesForActive: Boolean = false

    fun start(scope: CoroutineScope) {
        val previousJob: CompletableJob?
        val previousSummary: Job?
        val previousReplies: Job?
        val nextSessionJob = SupervisorJob(scope.coroutineContext[Job])
        synchronized(lock) {
            previousJob = sessionJob
            sessionJob = nextSessionJob
            previousSummary = summaryJob
            summaryJob = null
            previousReplies = repliesJob
            repliesJob = null
            clearStateLocked()
        }
        previousJob?.cancel()
        previousSummary?.cancel()
        previousReplies?.cancel()

        val collectorScope = CoroutineScope(scope.coroutineContext + nextSessionJob)
        collectorScope.launch {
            // Per session, not per instance: this coordinator is a singleton that outlives sessions,
            // so the first settings value of every session counts as "just enabled".
            var enabledInThisSession = false
            settings.collect { next ->
                latestSettings = next
                if (next.enabled && !enabledInThisSession) {
                    engine.requestPreload()
                }
                enabledInThisSession = next.enabled
            }
        }
        collectorScope.launch {
            fixedQuickReplies.collect { fixed ->
                if (!hasContextualRepliesForActive && !choosingFrozen) {
                    _contextualQuickReplies.value = fixed
                }
            }
        }
        collectorScope.launch {
            currentMessage.collectLatest { message ->
                onMessageChanged(collectorScope, message)
            }
        }
    }

    fun setChoosingFrozen(frozen: Boolean) {
        choosingFrozen = frozen
        if (!frozen) {
            val active = activeMessage
            val pending = pendingReplies.getAndSet(null)
            if (active != null && pending != null && pending.first == active) {
                hasContextualRepliesForActive = true
                publishedForMessage = active
                _contextualQuickReplies.value = pending.second
            } else if (publishedForMessage != active) {
                hasContextualRepliesForActive = false
                publishedForMessage = active
                _contextualQuickReplies.value = fixedQuickReplies.value
            }
        }
    }

    override fun consumeSummaryOrCancel(message: MessageInfo): String? {
        val current = cachedSummary.get()
        if (current != null && current.first == message && cachedSummary.compareAndSet(current, null)) {
            return current.second
        }
        if (activeMessage == message) {
            summaryJob?.cancel()
            summaryJob = null
        }
        return null
    }

    fun reset() {
        val jobToCancel: CompletableJob?
        val summaryToCancel: Job?
        val repliesToCancel: Job?
        synchronized(lock) {
            jobToCancel = sessionJob
            sessionJob = null
            summaryToCancel = summaryJob
            summaryJob = null
            repliesToCancel = repliesJob
            repliesJob = null
            clearStateLocked()
        }
        jobToCancel?.cancel()
        summaryToCancel?.cancel()
        repliesToCancel?.cancel()
    }

    private fun clearStateLocked() {
        activeMessage = null
        publishedForMessage = null
        cachedSummary.set(null)
        pendingReplies.set(null)
        choosingFrozen = false
        hasContextualRepliesForActive = false
        _contextualQuickReplies.value = fixedQuickReplies.value
    }

    private fun onMessageChanged(scope: CoroutineScope, message: MessageInfo?) {
        summaryJob?.cancel()
        summaryJob = null
        repliesJob?.cancel()
        repliesJob = null
        activeMessage = message
        cachedSummary.set(null)
        pendingReplies.set(null)
        hasContextualRepliesForActive = false
        if (!choosingFrozen) {
            publishedForMessage = message
            _contextualQuickReplies.value = fixedQuickReplies.value
        }

        val currentSettings = latestSettings
        if (message == null || !currentSettings.enabled) return

        // Launch quick replies first so they acquire the serialized engine ahead of summary.
        if (currentSettings.contextualQuickReplies && canReply.value && message.body.isNotBlank()) {
            repliesJob = scope.launch {
                val suggested = engine.suggestQuickReplies(message.sender, message.body)
                if (
                    suggested != null &&
                    suggested.size >= AiLimits.MIN_QUICK_REPLIES &&
                    activeMessage == message
                ) {
                    if (choosingFrozen) {
                        pendingReplies.set(message to suggested)
                    } else {
                        hasContextualRepliesForActive = true
                        publishedForMessage = message
                        _contextualQuickReplies.value = suggested
                    }
                }
            }
        }

        if (currentSettings.summarizeLongMessages && message.body.length >= AiLimits.MIN_SUMMARY_CHARS) {
            summaryJob = scope.launch {
                val summary = engine.summarizeMessage(message.sender, message.body)
                if (summary != null && activeMessage == message) {
                    cachedSummary.set(message to summary)
                }
            }
        }
    }
}
