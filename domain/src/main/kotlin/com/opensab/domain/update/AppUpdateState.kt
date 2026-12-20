package com.opensab.domain.update

import java.io.File

/** Categorized failure reason so UI layers localize messages cleanly without raw exception text. */
sealed interface AppUpdateError {
    data object Network : AppUpdateError
    data class HttpStatus(val code: Int) : AppUpdateError
    data object InvalidApk : AppUpdateError
    data object ChecksumMismatch : AppUpdateError
    data object InsufficientStorage : AppUpdateError
    data object Unknown : AppUpdateError
}

/** Typed exception carrying an [AppUpdateError] across repository and downloader boundaries. */
class AppUpdateException(
    val error: AppUpdateError,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Lifecycle of an in-app OpenSAB release check and APK download. */
sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState

    data class Available(
        val release: AppReleaseInfo,
        val dismissed: Boolean = false,
    ) : AppUpdateState

    data class Downloading(
        val release: AppReleaseInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : AppUpdateState {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class Verifying(val release: AppReleaseInfo) : AppUpdateState

    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkPath: String,
        val sha256Verified: Boolean = release.apkSha256 != null,
        val dismissed: Boolean = false,
    ) : AppUpdateState

    data class Error(
        val reason: AppUpdateError,
        val release: AppReleaseInfo? = null,
    ) : AppUpdateState
}

/** Queries the remote release feed for a release newer than the installed app. */
interface AppUpdateRepository {
    suspend fun checkForUpdate(): Result<AppReleaseInfo?>
}

/** Streams, verifies, and stages a release APK into local cache storage. */
interface AppUpdateDownloader {
    suspend fun download(
        release: AppReleaseInfo,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
        onVerifying: () -> Unit,
    ): Result<File>
}
