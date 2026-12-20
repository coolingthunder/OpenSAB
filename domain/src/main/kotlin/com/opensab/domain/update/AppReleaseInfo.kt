package com.opensab.domain.update

/** Verified metadata for an installable OpenSAB release published on GitHub Releases. */
data class AppReleaseInfo(
    val tagName: String,
    val version: AppVersion,
    val releaseNotes: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val apkSha256: String?,
    val htmlUrl: String,
)
