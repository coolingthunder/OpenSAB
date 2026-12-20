package com.opensab.app.source.update

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.opensab.app.ui.sessions.ShareZip
import java.io.File

/** Platform seam for checking unknown-sources permission and creating installer intents. */
interface ApkInstaller {
    fun canInstallPackages(): Boolean
    fun createUnknownSourcesIntent(): Intent
    fun createInstallIntent(apkFile: File): Intent
}

/** Pure specification for [AndroidApkInstaller], unit-testable on the JVM without Android. */
object ApkInstallerSpec {
    const val APK_MIME = "application/vnd.android.package-archive"

    fun authority(applicationId: String): String = applicationId + ShareZip.AUTHORITY_SUFFIX

    fun unknownSourcesPackageUri(applicationId: String): String = "package:$applicationId"
}

/**
 * Android package-installer bridge backed by the app's existing [FileProvider] (`updates/` cache path).
 */
class AndroidApkInstaller(
    private val context: Context,
) : ApkInstaller {

    override fun canInstallPackages(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    override fun createUnknownSourcesIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            ApkInstallerSpec.unknownSourcesPackageUri(context.packageName).toUri(),
        )

    override fun createInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            ApkInstallerSpec.authority(context.packageName),
            apkFile,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, ApkInstallerSpec.APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
