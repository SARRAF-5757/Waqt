// Owns the notification channel and keeps AlarmManager in sync with the core's schedule

package io.github.sarraf5757.waqt.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.sarraf5757.waqt.bridge.WaqtNativeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** `object` = a singleton; all functions are called as NotificationScheduler.xxx() */
object NotificationScheduler {
    const val CHANNEL_ID = "default"

    const val EXTRA_PRAYER_ID = "PRAYER_ID"
    const val EXTRA_IS_END_WARNING = "IS_END_WARNING"
    const val EXTRA_OFFSET_MINUTES = "OFFSET_MINUTES"
    const val EXTRA_REQUEST_CODE = "REQUEST_CODE"

    private const val MAX_ALARMS = 50
    private const val PREFS_NAME = "notification_prefs"
    private const val KEY_SCHEDULED_COUNT = "scheduled_count"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val refreshLock = Mutex()

    /** Registers the notification channel (safe to call repeatedly) */
    fun createNotificationChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "default", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "Waqt Prayer Reminders"
        channel.enableVibration(true)
        channel.vibrationPattern = longArrayOf(0, 250, 250, 250)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    /** Re-schedules alarms whenever the bridge reports a change that affects them */
    fun startObserving(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            // collectLatest: if another update arrives while a refresh is running, that refresh is
            // cancelled (join() is interrupted) and a fresh one starts
            WaqtNativeBridge.scheduleUpdates.collectLatest { refresh(appContext).join() }
        }
    }

    /** Rebuilds all alarms from the core's schedule on a background thread */
    fun refresh(context: Context): Job {
        val appContext = context.applicationContext
        return scope.launch {
            refreshLock.withLock { rebuildAlarms(appContext) }
        }
    }

    private fun rebuildAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Cancel everything scheduled last time; request codes are 0 until previousCount
        val previousCount = prefs.getInt(KEY_SCHEDULED_COUNT, 0)
        for (requestCode in 0 until previousCount) {
            alarmManager.cancel(pendingIntentFor(context, requestCode, Intent(context, AlarmReceiver::class.java)))
        }

        val schedule = WaqtNativeBridge.getNotificationSchedule().take(MAX_ALARMS)
        val canUseExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

        for (requestCode in schedule.indices) {
            val item = schedule[requestCode]
            val intent = Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_PRAYER_ID, item.prayerId)
                .putExtra(EXTRA_IS_END_WARNING, item.isEndWarning)
                .putExtra(EXTRA_OFFSET_MINUTES, item.offsetMinutes)
                .putExtra(EXTRA_REQUEST_CODE, requestCode)
            val pendingIntent = pendingIntentFor(context, requestCode, intent)
            val triggerMillis = item.triggerTimestampSec * 1000L
            if (canUseExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        }

        // SharedPreferences.Editor.apply() = save asynchronously (not Kotlin's scope function)
        prefs.edit().putInt(KEY_SCHEDULED_COUNT, schedule.size).apply()
    }

    private fun pendingIntentFor(context: Context, requestCode: Int, intent: Intent): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
