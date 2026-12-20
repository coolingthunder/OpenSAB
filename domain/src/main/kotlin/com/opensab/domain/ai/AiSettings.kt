package com.opensab.domain.ai

import kotlinx.serialization.Serializable

/**
 * Local on-device AI toggles. Off by default so the app allocates no model memory until the rider
 * imports a model file and explicitly enables it.
 */
@Serializable
data class AiSettings(
    val enabled: Boolean = false,
    val summarizeLongMessages: Boolean = true,
    val contextualQuickReplies: Boolean = true,
    val rideSummaries: Boolean = true,
)
