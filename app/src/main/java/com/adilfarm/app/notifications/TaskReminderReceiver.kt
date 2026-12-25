package com.adilfarm.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.adilfarm.app.MainActivity
import com.adilfarm.app.R
import com.adilfarm.app.ui.i18n.LanguageManager

class TaskReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val strings = LanguageManager.getStrings(context)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: strings.secPlanner
        val plotName = intent.getStringExtra(EXTRA_PLOT_NAME).orEmpty()
        val note = intent.getStringExtra(EXTRA_NOTE).orEmpty()

        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            taskId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = buildString {
            if (plotName.isNotBlank()) append("$plotName • ")
            append("${strings.notificationTomorrowPrefix} $title")
            if (note.isNotBlank()) append(" — $note")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(strings.notificationTitle)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(taskId.hashCode(), notification)
    }

    companion object {
        const val CHANNEL_ID = "adil_farm_planner"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PLOT_NAME = "extra_plot_name"
        const val EXTRA_NOTE = "extra_note"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        LanguageManager.getStrings(context).notificationChannelName,
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Уведомления о задачах за 1 день до выполнения"
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}
