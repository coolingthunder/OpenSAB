package com.opensab.domain.music

/**
 * Whether a new session tells the favourite player to play. Never without a favourite: the setting
 * is about that player, and the generic media key would wake whatever app Android picks.
 */
fun shouldAutoResume(enabled: Boolean, favoritePackage: String?, status: PlaybackStatus): Boolean =
    enabled && !favoritePackage.isNullOrBlank() && status != PlaybackStatus.PLAYING

/**
 * Whether closing a session pauses playback. Unlike [shouldAutoResume], this does not require a
 * configured favourite: the rider wants whatever is playing through the helmet to stop when the
 * motorcycle disconnects.
 */
fun shouldAutoPause(enabled: Boolean, status: PlaybackStatus): Boolean =
    enabled && status == PlaybackStatus.PLAYING
