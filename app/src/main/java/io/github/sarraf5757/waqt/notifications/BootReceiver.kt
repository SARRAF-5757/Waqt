// Restores prayer alarms after the device reboots (alarms do not survive a reboot)

package io.github.sarraf5757.waqt.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    /** Rebuilds the alarm set from the core once boot completes */
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        NotificationScheduler.refresh(context).invokeOnCompletion { pendingResult.finish() }
    }
}
