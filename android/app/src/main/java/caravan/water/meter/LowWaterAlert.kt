package caravan.water.meter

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
import caravan.water.R
import caravan.water.ui.MainActivity

/**
 * One notification when the tank drops to 25% or below. It doesn't repeat on every hourly read,
 * and arms again once the level is back above 25% (normally after a reset).
 */
object LowWaterAlert {
    private const val CHANNEL = "low_water"
    private const val NOTIFICATION_ID = 1
    private const val PREFS = "alerts"
    private const val KEY_NOTIFIED = "lowNotified"

    enum class Action { NOTIFY, REARM, NONE }

    /** Pure decision, unit tested. */
    fun decide(isLow: Boolean, alreadyNotified: Boolean): Action = when {
        isLow && !alreadyNotified -> Action.NOTIFY
        !isLow && alreadyNotified -> Action.REARM
        else -> Action.NONE
    }

    fun check(context: Context, reading: Reading) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        when (decide(reading.isLow, prefs.getBoolean(KEY_NOTIFIED, false))) {
            Action.NOTIFY -> if (post(context, reading)) prefs.edit().putBoolean(KEY_NOTIFIED, true).apply()
            Action.REARM -> {
                prefs.edit().putBoolean(KEY_NOTIFIED, false).apply()
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            }
            Action.NONE -> Unit
        }
    }

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Low water", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "When the fresh tank is at 25% or less"
        }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    /** Returns false if notifications aren't allowed, so it tries again on the next read. */
    private fun post(context: Context, reading: Reading): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_drop)
            .setContentTitle("Low water: ${reading.remaining} ${reading.unit} left")
            .setContentText("${reading.percent}% of your ${reading.capacity} ${reading.unit} tank. Time to find water.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        return try {
            manager.notify(NOTIFICATION_ID, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
