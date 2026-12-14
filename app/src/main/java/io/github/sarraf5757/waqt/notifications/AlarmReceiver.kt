// Posts the prayer notification when an alarm fires, then rolls the schedule forward

package io.github.sarraf5757.waqt.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.sarraf5757.waqt.MainActivity
import io.github.sarraf5757.waqt.R
import io.github.sarraf5757.waqt.ui.PrayerFormat

class AlarmReceiver : BroadcastReceiver() {

    /** Builds the localized title from the alarm extras and shows it */
    override fun onReceive(context: Context, intent: Intent) {
        val prayerId = intent.getStringExtra(NotificationScheduler.EXTRA_PRAYER_ID)
        if (prayerId == null) return
        val isEndWarning = intent.getBooleanExtra(NotificationScheduler.EXTRA_IS_END_WARNING, false)
        val offsetMinutes = intent.getIntExtra(NotificationScheduler.EXTRA_OFFSET_MINUTES, 0)
        val notificationId = intent.getIntExtra(NotificationScheduler.EXTRA_REQUEST_CODE, 0)

        val prayerName = PrayerFormat.prayerName(context, prayerId)
        val title = if (isEndWarning) {
            context.getString(R.string.notif_end_title, prayerName, offsetMinutes)
        } else {
            context.getString(R.string.notif_start_title, prayerName)
        }

        val launchIntent = Intent(context, MainActivity::class.java)
        launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        val openApp = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, NotificationScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // Notification permission was revoked; nothing to show
        }

        // Keep the rolling horizon full even if the app is never opened
        val pendingResult = goAsync()
        NotificationScheduler.refresh(context).invokeOnCompletion { pendingResult.finish() }
    }
}
