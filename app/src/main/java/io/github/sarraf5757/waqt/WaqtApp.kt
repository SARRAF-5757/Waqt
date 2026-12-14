// Application class: boots the native engine and the notification machinery

package io.github.sarraf5757.waqt

import android.app.Application
import io.github.sarraf5757.waqt.bridge.WaqtNativeBridge
import io.github.sarraf5757.waqt.notifications.NotificationScheduler

class WaqtApp : Application() {

    /** Opens the database, registers the channel, and starts listening for schedule changes */
    override fun onCreate() {
        super.onCreate()
        WaqtNativeBridge.initialize(this)
        NotificationScheduler.createNotificationChannel(this)
        NotificationScheduler.startObserving(this)
    }
}
