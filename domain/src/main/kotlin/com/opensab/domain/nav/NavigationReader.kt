package com.opensab.domain.nav

/**
 * Reads the guidance notification of one navigation app. One implementation per app, each with
 * vectors from a real dump of that app's notification; [NavigationReaders] owns the list.
 */
interface NavigationReader {
    val packageName: String

    /**
     * Whether a notification of this app, with this [category] and foreground-service flag, is a
     * candidate for guidance at all. The default is what Google Maps does: `category=navigation`.
     * An app that sets no category overrides it.
     */
    fun accepts(category: String?, isForegroundService: Boolean): Boolean = category == CATEGORY_NAVIGATION

    /** `null` when the notification is not guidance (an empty title, say). */
    fun read(notification: NavigationNotification): NavInstruction?

    companion object {
        const val CATEGORY_NAVIGATION = "navigation"
    }
}
