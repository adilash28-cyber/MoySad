package com.adilfarm.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.adilfarm.app.domain.model.PlannerTask
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Планирует локальное напоминание за 1 день до даты выполнения задачи в 09:00.
 * Использует setAndAllowWhileIdle, поэтому не требует спецразрешения SCHEDULE_EXACT_ALARM.
 */
object TaskReminderScheduler {

    private val REMINDER_TIME = LocalTime.of(9, 0)

    fun schedule(context: Context, task: PlannerTask, plotName: String?) {
        cancel(context, task.id)
        if (task.isCompleted || task.id.isBlank()) return

        TaskReminderReceiver.ensureChannel(context)

        val reminderDate = LocalDate.ofEpochDay(task.dueDateEpochDay).minusDays(1)
        val triggerMillis = reminderDate
            .atTime(REMINDER_TIME)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        // Не отправляем просроченные уведомления задним числом.
        if (triggerMillis <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context, task, plotName)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerMillis,
            pendingIntent
        )
    }

    fun cancel(context: Context, taskId: String) {
        if (taskId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, TaskReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    private fun buildPendingIntent(
        context: Context,
        task: PlannerTask,
        plotName: String?
    ): PendingIntent {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(TaskReminderReceiver.EXTRA_TASK_ID, task.id)
            putExtra(TaskReminderReceiver.EXTRA_TITLE, task.title)
            putExtra(TaskReminderReceiver.EXTRA_PLOT_NAME, plotName.orEmpty())
            putExtra(TaskReminderReceiver.EXTRA_NOTE, task.note)
        }
        return PendingIntent.getBroadcast(
            context,
            task.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
