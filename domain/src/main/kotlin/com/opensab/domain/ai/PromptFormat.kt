package com.opensab.domain.ai

/** Versioned prompt wire format expected by an on-device local LLM. */
enum class PromptFormat {
    /** Verbose instruction prompts for general-purpose models. */
    GENERIC_V1,

    /** Compact tag-only prompts for the specialised OpenSAB Assist model. */
    ASSIST_V1,
}
