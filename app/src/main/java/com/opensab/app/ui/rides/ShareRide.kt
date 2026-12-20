package com.opensab.app.ui.rides

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.opensab.app.ui.sessions.ShareZip
import com.opensab.domain.ride.export.RideExportFormat
import java.io.File

/**
 * Hands an exported ride to another app through the provider the session zip already uses. The
 * files live in [cacheDir], owned by [CachedRideExports].
 */
object ShareRide {
    const val CACHE_FOLDER = "rides"
    const val ZIP_MIME = "application/zip"

    enum class Action { SEND, VIEW }

    data class Spec(val authority: String, val mime: String, val action: Action)

    fun spec(applicationId: String, format: RideExportFormat, action: Action): Spec =
        Spec(applicationId + ShareZip.AUTHORITY_SUFFIX, format.mimeType, action)

    fun cacheDir(context: Context): File = File(context.cacheDir, CACHE_FOLDER)

    fun launch(context: Context, file: File, mime: String, action: Action) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ShareZip.AUTHORITY_SUFFIX, file)
        val intent = when (action) {
            Action.SEND -> Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
            }
            Action.VIEW -> Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
        }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
