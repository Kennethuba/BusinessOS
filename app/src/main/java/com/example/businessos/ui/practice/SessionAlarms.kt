package com.example.businessos.ui.practice

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.businessos.data.local.entity.AppointmentEntity

/** A reminder when a session's time is up, so it gets invoiced. It never names the client. */
object SessionAlarms {
    private const val PREFS = "practice_alarms"

    private fun pending(context: Context, id: String) = PendingIntent.getBroadcast(
        context, id.hashCode(), Intent(context, SessionEndReceiver::class.java).setAction(id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Makes the phone's reminders match the diary of one practice. */
    fun sync(context: Context, businessId: String, appointments: List<AppointmentEntity>) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val wanted = appointments.filter { it.businessId == businessId && !it.isBlock && it.status == "BOOKED" && it.endAt > now }
        val ids = wanted.map { it.id }.toSet()
        prefs.getStringSet(businessId, emptySet()).orEmpty().filter { it !in ids }.forEach { alarms.cancel(pending(context, it)) }
        wanted.forEach { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it.endAt, pending(context, it.id)) }
        prefs.edit().putStringSet(businessId, ids).apply()
    }
}

class SessionEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel("sessions", "Session reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val note = Notification.Builder(context, "sessions")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("A session has ended")
            .setContentText("Open the app to invoice it, or mark it cancelled or postponed.")
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        // Fails quietly if notifications are not allowed: the app still asks when it is opened.
        runCatching { manager.notify(intent.action.hashCode(), note) }
    }
}
