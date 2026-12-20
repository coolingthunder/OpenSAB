package com.opensab.sab.session.projection

import com.opensab.logging.Log
import com.opensab.sab.protocol.ble.SabGattUuids
import com.opensab.sab.protocol.projection.CommandId
import com.opensab.sab.protocol.projection.Receipt
import com.opensab.sab.protocol.projection.ReceiptParser
import com.opensab.sab.session.ble.GattTransport
import com.opensab.sab.session.coroutines.isCancellationOfTheCaller
import com.opensab.sab.session.coroutines.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.ArrayDeque
import java.util.Deque
import kotlin.time.Duration.Companion.seconds

/**
 * Single owner of the Data Communication ControlPoint write path.
 *
 * One writer (FIFO queue + Mutex), because the BTU takes one command in flight at a time; one
 * subscription to ControlPoint notifications for the whole session; and each write waits for the
 * Receipt matching its commandId and requestId, with a 2000 ms watchdog.
 */
interface ControlPointGateway {
    suspend fun start(transport: GattTransport, scope: CoroutineScope)
    fun stop()

    suspend fun dispatch(
        transport: GattTransport,
        commandId: CommandId,
        requestId: Int,
        payload: ByteArray
    ): Receipt

    fun clear()
}

class DefaultControlPointGateway : ControlPointGateway {

    private class Pending(val commandId: CommandId, val requestId: Int)

    private val pendingCommands: Deque<Pending> = ArrayDeque()
    private val commandMutex = Mutex()
    private class Waiter(val command: CommandId, val id: Int) {
        val result = CompletableDeferred<Receipt>()
    }

    @Volatile
    private var waiter: Waiter? = null
    private var subscriptionJob: Job? = null

    override suspend fun start(transport: GattTransport, scope: CoroutineScope) {
        if (subscriptionJob?.isActive == true) return
        stop()

        val armed = CompletableDeferred<Unit>()
        val job = scope.launch {
            try {
                transport.observeNotifications(
                    serviceUuid = SabGattUuids.SERVICE_DATA_COMM,
                    characteristicUuid = SabGattUuids.CHAR_DATA_COMM_CONTROL_POINT,
                    onSubscriptionArmed = { armed.complete(Unit) }
                ).collect { raw ->
                    val receipt = runCatchingCancellable { ReceiptParser.parse(raw) }.getOrNull()
                    if (receipt != null) {
                        val target = waiter
                        if (target != null && target.command == receipt.commandId && target.id == receipt.requestId) {
                            target.result.complete(receipt)
                        }
                    }
                }
            } catch (e: Throwable) {
                if (e.isCancellationOfTheCaller()) {
                    Log.d("ControlPoint notifications subscription cancelled")
                    throw e
                }
                Log.w(e, "ControlPoint notifications subscription terminated with error")
                if (!armed.isCompleted) {
                    armed.completeExceptionally(e)
                }
            }
        }
        job.invokeOnCompletion { cause ->
            if (cause != null && !armed.isCompleted) {
                armed.completeExceptionally(cause)
            }
        }
        subscriptionJob = job
        try {
            withTimeout(2.seconds) { armed.await() }
        } catch (e: Throwable) {
            subscriptionJob?.cancel()
            subscriptionJob = null
            throw e
        }
    }

    override fun stop() {
        subscriptionJob?.cancel()
        subscriptionJob = null
        waiter?.result?.cancel()
        clear()
    }

    override suspend fun dispatch(
        transport: GattTransport,
        commandId: CommandId,
        requestId: Int,
        payload: ByteArray
    ): Receipt {
        val pending = Pending(commandId, requestId)
        synchronized(pendingCommands) { pendingCommands.addLast(pending) }
        Log.d("Enqueued commandId=0x%02X requestId=%d bytes=%d", commandId.value, requestId, payload.size)
        try {
            commandMutex.lock()
        } catch (cancelled: CancellationException) {
            val replacement = synchronized(pendingCommands) {
                pendingCommands.asSequence().dropWhile { it !== pending }.drop(1)
                    .firstOrNull { it.commandId == commandId }
            }
            if (replacement != null) {
                Log.d(
                    "Superseded in queue commandId=0x%02X requestId=%d cancelled with newer requestId=%d waiting",
                    commandId.value, requestId, replacement.requestId
                )
            } else {
                Log.d("Cancelled in queue commandId=0x%02X requestId=%d", commandId.value, requestId)
            }
            throw cancelled
        } finally {
            synchronized(pendingCommands) { pendingCommands.remove(pending) }
        }
        return try {
            sendFrameAndWaitForReceipt(
                transport = transport,
                commandId = commandId,
                requestId = requestId,
                payload = payload
            )
        } finally {
            commandMutex.unlock()
        }
    }

    override fun clear() {
        synchronized(pendingCommands) { pendingCommands.clear() }
    }

    private suspend fun sendFrameAndWaitForReceipt(
        transport: GattTransport,
        commandId: CommandId,
        requestId: Int,
        payload: ByteArray
    ): Receipt {
        check(subscriptionJob?.isActive == true) {
            "ControlPointGateway must be started with a session CoroutineScope before dispatching frames"
        }

        Log.d("Writing to wire commandId=0x%02X requestId=%d bytes=%d", commandId.value, requestId, payload.size)
        val target = Waiter(commandId, requestId)
        waiter = target
        val receipt = try {
            transport.writeCharacteristic(
                serviceUuid = SabGattUuids.SERVICE_DATA_COMM,
                characteristicUuid = SabGattUuids.CHAR_DATA_COMM_CONTROL_POINT,
                payload = payload,
                withResponse = false
            ).getOrThrow()
            withTimeoutOrNull(2.seconds) { target.result.await() } ?: throw ProjectionTimeoutException(
                "Watchdog expired waiting for Receipt on command 0x%02X (requestId=$requestId)".format(commandId.value)
            )
        } finally {
            waiter = null
        }

        if (commandId == CommandId.REQUEST_SAB_MODE) {
            Log.i(
                "BTU answered SAB_MODE request: requestId=%d, status=0x%02X",
                receipt.requestId,
                receipt.status.code
            )
        }

        if (!receipt.isSuccess) {
            Log.w(
                "BTU rejected projection frame: commandId=0x%02X, requestId=%d, status=0x%02X, errorPosition=%s",
                receipt.commandId.value,
                receipt.requestId,
                receipt.status.code,
                receipt.errorPosition?.toString() ?: "none"
            )
            throw ProjectionRejectedException(
                status = receipt.status.code,
                errorPosition = receipt.errorPosition
            )
        }

        Log.i(
            "BTU acknowledged frame successfully: commandId=0x%02X, requestId=%d",
            receipt.commandId.value,
            receipt.requestId
        )
        return receipt
    }
}
