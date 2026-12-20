package com.opensab.app.ui.rides

/** What the ride log still needs from the rider before it can record. */
enum class PreciseLocationNeed {
    NONE,
    /** No location at all: ask for precise. */
    ASK,
    /** Only approximate, the usual case for a rider who granted it for the weather: ask to upgrade. */
    UPGRADE,
    /** Android no longer shows the dialog: only the app's settings page can grant it. */
    OPEN_SETTINGS,
}

object PreciseLocationPrompt {

    fun need(rideLogOn: Boolean, fine: Boolean, coarse: Boolean, blocked: Boolean): PreciseLocationNeed = when {
        !rideLogOn || fine -> PreciseLocationNeed.NONE
        blocked -> PreciseLocationNeed.OPEN_SETTINGS
        coarse -> PreciseLocationNeed.UPGRADE
        else -> PreciseLocationNeed.ASK
    }

    /**
     * Android shows no rationale both before the first request and after a final denial; only
     * having asked tells them apart.
     */
    fun blocked(askedBefore: Boolean, fine: Boolean, rationale: Boolean): Boolean = askedBefore && !fine && !rationale

    /** Once, to a rider who updated past the intro that now asks for it. */
    fun showUpdateNotice(need: PreciseLocationNeed, introSeen: Boolean, noticeShown: Boolean): Boolean =
        need != PreciseLocationNeed.NONE && introSeen && !noticeShown
}
