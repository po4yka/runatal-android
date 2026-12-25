package com.po4yka.runatal.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.po4yka.runatal.RunatalApplication

/** Realign reminders on clock changes even when no widget is installed. */
class NotificationClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_CHANGED && intent.action != Intent.ACTION_TIMEZONE_CHANGED) return
        val application = context.applicationContext as RunatalApplication
        val pending = goAsync()
        application.rescheduleNotifications().invokeOnCompletion { pending.finish() }
    }
}
