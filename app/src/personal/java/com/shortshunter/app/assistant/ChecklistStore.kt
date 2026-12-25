package com.shortshunter.app.assistant

import android.content.Context
import androidx.core.content.edit
import com.shortshunter.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime

/** The checklist in app-private SharedPreferences (file `checklist`), shared process-wide. Main thread only. */
class ChecklistStore private constructor(private val context: Context) {

    private val prefs = context.getSharedPreferences("checklist", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow(load())
    val state: StateFlow<Checklist> = flow.asStateFlow()

    /** Time (epoch ms) of the armed alarm, 0 = none. In the past and not fired = missed (phone was off). */
    var armedAt: Long
        get() = prefs.getLong(ARMED_AT, 0L)
        set(value) = prefs.edit { putLong(ARMED_AT, value) }

    /** True while the alarm rings; still true after a reboot or process death = it was cut off. */
    var ringing: Boolean
        get() = prefs.getBoolean(RINGING, false)
        set(value) = prefs.edit { putBoolean(RINGING, value) }

    /** When the alarm last rang (epoch ms, 0 = never), shown under the alarm times. */
    var lastRangAt: Long
        get() = prefs.getLong(LAST_RANG_AT, 0L)
        set(value) = prefs.edit { putLong(LAST_RANG_AT, value) }

    /** When the full-screen alarm was last on screen; before [lastRangAt] = it has not come up for that alarm. */
    var lastShownAt: Long
        get() = prefs.getLong(LAST_SHOWN_AT, 0L)
        set(value) = prefs.edit { putLong(LAST_SHOWN_AT, value) }

    /** How the alarm calls. */
    var alarmMode: AlarmMode
        get() = AlarmMode.entries.firstOrNull { it.name == prefs.getString(MODE, null) } ?: AlarmMode.SOUND_VIBRATE
        set(value) = prefs.edit { putString(MODE, value.name) }

    /** Alarm volume in percent; 0 = not chosen yet, use the Shorts siren's volume. */
    var alarmVolume: Int
        get() = prefs.getInt(VOLUME, 0)
        set(value) = prefs.edit { putInt(VOLUME, value) }

    /** Vibrations per round. */
    var alarmPulses: Int
        get() = prefs.getInt(PULSES, 3)
        set(value) = prefs.edit { putInt(PULSES, value) }

    /** Content URI of the alarm sound; null = the app's siren. */
    var alarmTone: String?
        get() = prefs.getString(TONE, null)
        set(value) = prefs.edit { putString(TONE, value) }

    /** After this many minutes an unanswered alarm goes on as screen only; 0 = never. */
    var autoSilenceMin: Int
        get() = prefs.getInt(AUTO_SILENCE, 0)
        set(value) = prefs.edit { putInt(AUTO_SILENCE, value) }

    /** Stores the change and re-arms the next alarm. */
    fun update(transform: (Checklist) -> Checklist) {
        val next = transform(flow.value)
        val late = next.hasLateAlarm(flow.value, LocalDateTime.now())
        prefs.edit {
            putString(ITEMS, encodeItems(next.items))
            putString(TODOS, encodeTodos(next.todos))
            putBoolean(BEFORE_SHORTS, next.showBeforeShorts)
        }
        flow.value = next
        ChecklistAlarms.arm(context, ringNow = late)
    }

    private fun load() = Checklist(
        items = prefs.getString(ITEMS, null)?.let(::decodeItems) ?: defaults(),
        todos = prefs.getString(TODOS, null)?.let(::decodeTodos).orEmpty(),
        showBeforeShorts = prefs.getBoolean(BEFORE_SHORTS, true),
    )

    private fun defaults() = listOf(
        DailyItem("workout", context.getString(R.string.checklist_item_workout), 17 * 60 + 30),
        DailyItem("recovery", context.getString(R.string.checklist_item_recovery), 18 * 60 + 30),
        DailyItem("supplements", context.getString(R.string.checklist_item_supplements), 19 * 60),
    )

    companion object {
        private const val ITEMS = "items"
        private const val TODOS = "todos"
        private const val BEFORE_SHORTS = "show_before_shorts"
        private const val ARMED_AT = "armed_at"
        private const val RINGING = "ringing"
        private const val MODE = "alarm_mode"
        private const val VOLUME = "alarm_volume"
        private const val PULSES = "alarm_pulses"
        private const val TONE = "alarm_tone"
        private const val AUTO_SILENCE = "auto_silence_min"
        private const val LAST_RANG_AT = "last_rang_at"
        private const val LAST_SHOWN_AT = "last_shown_at"
        private var instance: ChecklistStore? = null

        fun get(context: Context): ChecklistStore =
            instance ?: ChecklistStore(context.applicationContext).also { instance = it }
    }
}
