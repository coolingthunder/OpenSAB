package com.opensab.app.source.ride

import com.opensab.domain.ride.store.RideDocument
import kotlinx.coroutines.CancellationException
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.opensab.app.MainActivity
import com.opensab.app.R
import com.opensab.app.ui.rides.RideSavedText
import com.opensab.domain.ride.store.RideLibrary
import com.opensab.domain.settings.SettingsRepository
import com.opensab.logging.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * **Owner of the saved-ride notice and its channel.** Started once by the application; one notice
 * per ride, replaced as the ride grows, opening the ride's detail.
 */
class RideSavedNotifier(
    private val context: Context,
    private val library: RideLibrary,
    private val settingsRepository: SettingsRepository,
    private val scope: CoroutineScope,
) {

    fun start() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.rides_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = context.getString(R.string.rides_channel_desc)
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        scope.launch {
            library.saved.collect { ride ->
                // One notice that cannot be posted never silences the next ones.
                try {
                    notify(ride)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Log.e(failure, "Ride saved notice failed")
                }
            }
        }
    }

    suspend fun notify(ride: RideDocument) {
        val settings = settingsRepository.getSettings().rides
        if (!settings.notifyOnSave) return
        val text = RideSavedText.of(ride, settings.distanceUnit, Locale.getDefault()) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.i("Ride saved, no notice: notifications not allowed")
            return
        }
        val open = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_RIDE_ID, ride.id)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            ride.id.hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = ride.title?.takeIf { it.isNotBlank() } ?: context.getString(R.string.rides_saved_title)
        val summary = ride.notes.trim()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mapmode)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
        if (summary.isNotEmpty()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText("$text\n$summary"))
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG, ride.id.hashCode(), builder.build())
    }

    companion object {
        const val CHANNEL_ID = "rides_saved"
        const val EXTRA_RIDE_ID = "com.opensab.extra.RIDE_ID"
        private const val NOTIFICATION_TAG = "ride"
    }
}
