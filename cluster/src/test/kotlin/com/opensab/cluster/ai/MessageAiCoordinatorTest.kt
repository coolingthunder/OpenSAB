package com.opensab.cluster.ai

import com.opensab.domain.ai.AiLimits
import com.opensab.domain.ai.AiSettings
import com.opensab.domain.ai.FakeLocalAiEngine
import com.opensab.domain.message.MessageInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MessageAiCoordinatorTest {

    private val fixed = listOf("Voy en moto", "Luego llamo", "En camino", "Ok")

    private fun message(body: String, sender: String = "Marta") = MessageInfo(
        sender = sender,
        body = body,
        appName = "WhatsApp",
    )

    @Test
    fun staysSilentWhenDisabled() = runTest {
        val engine = FakeLocalAiEngine().apply {
            summaryResult = "Resumen"
            quickRepliesResult = listOf("En 5 min", "Ya salgo")
        }
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = false)),
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        val msg = message("A".repeat(200))
        current.value = msg
        runCurrent()

        assertEquals(0, engine.summarizeMessageCalls)
        assertEquals(0, engine.suggestQuickRepliesCalls)
        assertNull(coordinator.consumeSummaryOrCancel(msg))
        assertEquals(fixed, coordinator.contextualQuickReplies.value)
    }

    @Test
    fun summarizesLongMessagesAndSkipsShortOnes() = runTest {
        val engine = FakeLocalAiEngine().apply { summaryResult = "Marta pregunta si llegas a cenar." }
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true, contextualQuickReplies = false)),
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        val shortMsg = message("Llegas ya?")
        current.value = shortMsg
        runCurrent()
        assertEquals(0, engine.summarizeMessageCalls)
        assertNull(coordinator.consumeSummaryOrCancel(shortMsg))

        val longMsg = message("Hola! ".repeat(60))
        current.value = longMsg
        runCurrent()
        assertEquals(1, engine.summarizeMessageCalls)
        assertEquals("Marta pregunta si llegas a cenar.", coordinator.consumeSummaryOrCancel(longMsg))
        assertNull(coordinator.consumeSummaryOrCancel(longMsg))
    }

    @Test
    fun consumeBeforeCompletionReturnsNullImmediatelyAndCancelsPendingSummary() = runTest {
        val engine = FakeLocalAiEngine().apply {
            summaryResult = "Resumen tardio"
            summaryDelayMs = 1_000L
        }
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true, contextualQuickReplies = false)),
            currentMessage = current,
            canReply = MutableStateFlow(false),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        val longMsg = message("Texto largo ".repeat(30))
        current.value = longMsg
        runCurrent()
        assertNull(coordinator.consumeSummaryOrCancel(longMsg))

        advanceTimeBy(1_500L)
        runCurrent()
        assertNull(coordinator.consumeSummaryOrCancel(longMsg))
    }

    @Test
    fun publishesFixedRepliesAtZeroMsThenContextualRepliesWithinTimeout() = runTest {
        val contextual = listOf("En 10 min", "Saliendo", "Ya llegue", "Luego llamo")
        val engine = FakeLocalAiEngine().apply {
            quickRepliesResult = contextual
            quickRepliesDelayMs = 400L
        }
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true, summarizeLongMessages = false)),
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        current.value = message("Cuanto te falta?")
        runCurrent()
        assertEquals(fixed, coordinator.contextualQuickReplies.value)

        advanceTimeBy(500L)
        runCurrent()
        assertEquals(contextual, coordinator.contextualQuickReplies.value)
    }

    @Test
    fun dropsLateContextualRepliesWhenCursorIsFrozenInChoosing() = runTest {
        val engine = FakeLocalAiEngine().apply {
            quickRepliesResult = listOf("Si", "No")
            quickRepliesDelayMs = 500L
        }
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true, summarizeLongMessages = false)),
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        current.value = message("Vienes?")
        runCurrent()
        coordinator.setChoosingFrozen(true)

        advanceTimeBy(600L)
        runCurrent()
        assertEquals(fixed, coordinator.contextualQuickReplies.value)
    }

    @Test
    fun newMessageWhileChoosingFrozenNeverOffersStaleSuggestionsAfterUnfreeze() = runTest {
        val repliesForA = listOf("Para A1", "Para A2")
        val engine = FakeLocalAiEngine().apply {
            quickRepliesResult = repliesForA
        }
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true, summarizeLongMessages = false)),
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        val msgA = message("Mensaje A", sender = "Ana")
        current.value = msgA
        runCurrent()
        assertEquals(repliesForA, coordinator.contextualQuickReplies.value)

        // Rider opens Choosing on message A, then message B arrives while frozen (and B yields no AI replies).
        coordinator.setChoosingFrozen(true)
        engine.quickRepliesResult = null
        val msgB = message("Mensaje B", sender = "Luis")
        current.value = msgB
        runCurrent()
        // While still frozen on A's list, cursor does not shift.
        assertEquals(repliesForA, coordinator.contextualQuickReplies.value)

        // When unfreezing, A's stale replies MUST be replaced with fixed replies for B.
        coordinator.setChoosingFrozen(false)
        assertEquals(fixed, coordinator.contextualQuickReplies.value)
    }

    @Test
    fun preloadsModelWhenSessionStartsWithAiEnabled() = runTest {
        val engine = FakeLocalAiEngine()
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true)),
            currentMessage = MutableStateFlow(null),
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        assertEquals(1, engine.preloadRequests)
    }

    @Test
    fun preloadsAgainOnEverySessionOfTheSameSingletonCoordinator() = runTest {
        val engine = FakeLocalAiEngine()
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true)),
            currentMessage = MutableStateFlow(null),
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )

        val firstSession = CoroutineScope(backgroundScope.coroutineContext + Job())
        coordinator.start(firstSession)
        runCurrent()
        firstSession.cancel()
        coordinator.reset()

        coordinator.start(backgroundScope)
        runCurrent()

        assertEquals(2, engine.preloadRequests)
    }

    @Test
    fun publishesRepliesComputedWhileFrozenForTheNewMessageOnUnfreeze() = runTest {
        val engine = FakeLocalAiEngine()
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true, summarizeLongMessages = false)),
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()

        coordinator.setChoosingFrozen(true)
        engine.quickRepliesResult = listOf("Para B1", "Para B2")
        current.value = message("Mensaje B", sender = "Luis")
        runCurrent()
        assertEquals(fixed, coordinator.contextualQuickReplies.value)

        coordinator.setChoosingFrozen(false)
        assertEquals(listOf("Para B1", "Para B2"), coordinator.contextualQuickReplies.value)
    }

    @Test
    fun resetCancelsActiveCollectorsSoLaterEmissionsDoNotTriggerInference() = runTest {
        val engine = FakeLocalAiEngine().apply {
            summaryResult = "Resumen"
            quickRepliesResult = listOf("Si", "No")
        }
        val settings = MutableStateFlow(AiSettings(enabled = true))
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = settings,
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        runCurrent()
        assertEquals(1, engine.preloadRequests)

        // Reset while the parent scope is still active (e.g. onSessionClosing before scope cancel).
        coordinator.reset()
        runCurrent()

        // Subsequent emissions must not be observed by stale collectors.
        settings.value = AiSettings(enabled = false)
        settings.value = AiSettings(enabled = true)
        current.value = message("Mensaje largo ".repeat(30))
        runCurrent()

        assertEquals(1, engine.preloadRequests)
        assertEquals(0, engine.summarizeMessageCalls)
        assertEquals(0, engine.suggestQuickRepliesCalls)
        assertEquals(fixed, coordinator.contextualQuickReplies.value)
    }

    @Test
    fun callingStartTwiceOnSameScopeCancelsPreviousCollectorsInsteadOfDuplicating() = runTest {
        val engine = FakeLocalAiEngine().apply {
            quickRepliesResult = listOf("Si", "No")
        }
        val current = MutableStateFlow<MessageInfo?>(null)
        val coordinator = MessageAiCoordinator(
            engine = engine,
            settings = MutableStateFlow(AiSettings(enabled = true, summarizeLongMessages = false)),
            currentMessage = current,
            canReply = MutableStateFlow(true),
            fixedQuickReplies = MutableStateFlow(fixed),
        )
        coordinator.start(backgroundScope)
        coordinator.start(backgroundScope)
        runCurrent()

        current.value = message("Vienes hoy?")
        runCurrent()

        assertEquals(1, engine.suggestQuickRepliesCalls)
    }
}
