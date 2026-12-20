package com.opensab.app.ui.update

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.opensab.app.R
import com.opensab.app.theme.OpenSABTheme
import com.opensab.app.ui.common.OpenSabCard
import com.opensab.app.ui.common.OpenSabShapes
import com.opensab.app.ui.common.signalGreen
import com.opensab.domain.update.AppReleaseInfo
import com.opensab.domain.update.AppUpdateState
import com.opensab.domain.update.AppVersion
import com.opensab.domain.update.GitHubReleaseParser

/**
 * Compact Material 3 update card shown on the home/dashboard screen when an update is available,
 * downloading, verifying, or ready to install (and never while actively connected to the bike).
 */
@Composable
fun AppUpdateBanner(
    state: AppUpdateState,
    onOpenSheet: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentBorderColor = when (state) {
        is AppUpdateState.ReadyToInstall -> MaterialTheme.colorScheme.signalGreen.copy(alpha = 0.45f)
        is AppUpdateState.Error -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
    }

    OpenSabCard(
        modifier = modifier,
        elevated = true,
        border = BorderStroke(1.dp, accentBorderColor),
        onClick = onOpenSheet,
    ) {
        when (state) {
            is AppUpdateState.Available -> AvailableBannerContent(
                release = state.release,
                onStartDownload = onStartDownload,
                onDismiss = onDismiss,
            )
            is AppUpdateState.Downloading -> DownloadingBannerContent(
                state = state,
                onCancelDownload = onCancelDownload,
            )
            is AppUpdateState.Verifying -> VerifyingBannerContent(release = state.release)
            is AppUpdateState.ReadyToInstall -> ReadyBannerContent(
                state = state,
                onInstall = onInstall,
                onDismiss = onDismiss,
            )
            is AppUpdateState.Error -> if (state.release != null) {
                ErrorBannerContent(
                    state = state,
                    onRetry = onStartDownload,
                    onDismiss = onDismiss,
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun AvailableBannerContent(
    release: AppReleaseInfo,
    onStartDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.update_banner_available_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    VersionPill(text = release.version.tagName)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.update_banner_available_subtitle,
                        formatMegabytes(release.apkSizeBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDismiss,
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_dismiss),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onStartDownload,
                shape = OpenSabShapes.Control,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.update_action_update),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DownloadingBannerContent(
    state: AppUpdateState.Downloading,
    onCancelDownload: () -> Unit,
) {
    Column(modifier = Modifier.padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.update_banner_downloading_title, state.release.version.tagName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val progressSubtitle = if (state.totalBytes > 0L) {
                    stringResource(
                        R.string.update_download_bytes_of_total,
                        formatMegabytes(state.bytesDownloaded),
                        formatMegabytes(state.totalBytes),
                    )
                } else {
                    formatMegabytes(state.bytesDownloaded)
                }
                Text(
                    text = progressSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onCancelDownload) {
                Text(stringResource(R.string.dialog_action_cancel))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val progress = state.progress
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                strokeCap = StrokeCap.Round,
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun VerifyingBannerContent(release: AppReleaseInfo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.update_banner_verifying_title, release.version.tagName),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.update_verifying_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReadyBannerContent(
    state: AppUpdateState.ReadyToInstall,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val green = MaterialTheme.colorScheme.signalGreen
    val release = state.release
    val subtitleRes = if (state.sha256Verified && release.apkSha256 != null) {
        R.string.update_banner_ready_subtitle
    } else {
        R.string.update_banner_ready_subtitle_archive
    }
    Column(modifier = Modifier.padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(green.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = green,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.update_banner_ready_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    VersionPill(text = release.version.tagName, highlightGreen = true)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_dismiss),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onInstall,
                shape = OpenSabShapes.Control,
                colors = ButtonDefaults.buttonColors(
                    containerColor = green,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.update_action_install),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ErrorBannerContent(
    state: AppUpdateState.Error,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.update_sheet_title_error),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = errorTextFor(state.reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_dismiss),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onRetry,
                shape = OpenSabShapes.Control,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.update_action_retry_download),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun VersionPill(
    text: String,
    modifier: Modifier = Modifier,
    highlightGreen: Boolean = false,
    muted: Boolean = false,
) {
    val green = MaterialTheme.colorScheme.signalGreen
    val container = when {
        highlightGreen -> green.copy(alpha = 0.18f)
        muted -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val content = when {
        highlightGreen -> green
        muted -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = container,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

private val previewRelease = AppReleaseInfo(
    tagName = "v1.0.3",
    version = AppVersion(1, 0, 3),
    releaseNotes = "## What's New\n- Built-in self-updater",
    apkUrl = "${GitHubReleaseParser.ALLOWED_APK_URL_PREFIX}v1.0.3/OpenSAB-v1.0.3.apk",
    apkSizeBytes = 19_200_000L,
    apkSha256 = "a".repeat(64),
    htmlUrl = "${GitHubReleaseParser.RELEASES_HTML_URL}/tag/v1.0.3",
)

@Preview(name = "Available - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun AppUpdateBannerAvailablePreview() {
    OpenSABTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            AppUpdateBanner(
                state = AppUpdateState.Available(previewRelease),
                onOpenSheet = {},
                onStartDownload = {},
                onCancelDownload = {},
                onInstall = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "Downloading - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun AppUpdateBannerDownloadingPreview() {
    OpenSABTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            AppUpdateBanner(
                state = AppUpdateState.Downloading(previewRelease, 8_400_000L, 19_200_000L),
                onOpenSheet = {},
                onStartDownload = {},
                onCancelDownload = {},
                onInstall = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "Ready - Light", showBackground = true)
@Composable
private fun AppUpdateBannerReadyPreview() {
    OpenSABTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            AppUpdateBanner(
                state = AppUpdateState.ReadyToInstall(previewRelease, "/cache/updates/opensab-1.0.3.apk"),
                onOpenSheet = {},
                onStartDownload = {},
                onCancelDownload = {},
                onInstall = {},
                onDismiss = {},
            )
        }
    }
}
