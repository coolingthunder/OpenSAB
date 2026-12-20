package com.opensab.cluster.ai

import com.opensab.domain.message.MessageInfo

/**
 * Synchronous bridge read by [com.opensab.cluster.message.MessagePageProvider] at mount time.
 *
 * Returning `null` means no summary is ready yet (or none was requested); the caller immediately
 * reads the original message body with zero blocking.
 */
interface MessageSummaryLookup {
    fun consumeSummaryOrCancel(message: MessageInfo): String?
}

object NoOpMessageSummaryLookup : MessageSummaryLookup {
    override fun consumeSummaryOrCancel(message: MessageInfo): String? = null
}
