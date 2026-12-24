package com.adilfarm.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.adilfarm.app.data.local.LocalGardenStorage

/**
 * Восстанавливает локальные напоминания планировщика после перезагрузки телефона.
 */
class TaskReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") {
            return
        }
        val snapshot = runCatching { LocalGardenStorage(context).load() }.getOrNull() ?: return
        val plotNames = snapshot.fields.associate { it.id to it.name }
        snapshot.tasks.forEach { task ->
            val plotName = task.fieldId?.let { plotNames[it] }
            runCatching {
                TaskReminderScheduler.schedule(context, task, plotName)
            }
        }
    }
}
