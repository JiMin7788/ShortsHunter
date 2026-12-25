package com.shortshunter.app.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.ZonedDateTime

/** Arms one exact alarm (`setAlarmClock`: fires in Doze) for the next checklist time. */
object ChecklistAlarms {
    private const val CATCH_UP_MS = 5_000L

    fun canSchedule(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /**
     * Arms the next alarm. With [catchUp], an alarm that was missed (phone off) or cut off while ringing (reboot,
     * update, process death) rings again in a few seconds if something is still unchecked. [ringNow]: ring in a few
     * seconds. A ring that close is never replaced by a later one.
     */
    fun arm(context: Context, catchUp: Boolean = false, ringNow: Boolean = false) {
        val store = ChecklistStore.get(context)
        val now = System.currentTimeMillis()
        val list = store.state.value
        val cutOff = catchUp && !ChecklistAlarmService.running && (store.ringing || store.armedAt in 1..now) &&
            list.ringing(LocalDateTime.now()).isNotEmpty()
        val soon = store.armedAt.takeIf { it - now in 1..CATCH_UP_MS }
        val at = soon ?: if (cutOff || (ringNow && !ChecklistAlarmService.running)) now + CATCH_UP_MS else list.nextAlarm(ZonedDateTime.now())?.toInstant()?.toEpochMilli()
        val manager = context.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(
            context, 0, Intent(context, ChecklistAlarmReceiver::class.java).setAction(ChecklistAlarmReceiver.FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null || !canSchedule(context)) {
            manager.cancel(fire)
            store.armedAt = 0L
            return
        }
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, AssistantActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fire)
        store.armedAt = at
    }
}

/** The alarm itself, plus re-arming after a reboot, an app update or a clock change. */
class ChecklistAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FIRE -> {
                ContextCompat.startForegroundService(context, Intent(context, ChecklistAlarmService::class.java))
                ChecklistAlarms.arm(context)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> ChecklistAlarms.arm(context, catchUp = true)
        }
    }

    companion object {
        const val FIRE = "com.shortshunter.app.assistant.CHECKLIST_ALARM"
    }
}
