package com.opensab.domain.safety

import kotlinx.serialization.Serializable

/** Impact G-force threshold presets for inertial crash detection. */
@Serializable
enum class CrashSensitivity(val impactThresholdG: Double) {
    LOW(6.0),
    NORMAL(4.5),
    HIGH(3.5),
}

/** Persistent user settings for active crash detection / community eCall. */
@Serializable
data class CrashAlertSettings(
    val enabled: Boolean = false,
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val countdownSeconds: Int = DEFAULT_COUNTDOWN_SECONDS,
    val sensitivity: CrashSensitivity = CrashSensitivity.NORMAL,
) {
    fun normalizedCountdownSeconds(): Int =
        countdownSeconds.coerceIn(MIN_COUNTDOWN_SECONDS, MAX_COUNTDOWN_SECONDS)

    companion object {
        const val MIN_COUNTDOWN_SECONDS = 15
        const val MAX_COUNTDOWN_SECONDS = 60
        const val DEFAULT_COUNTDOWN_SECONDS = 30
    }
}
