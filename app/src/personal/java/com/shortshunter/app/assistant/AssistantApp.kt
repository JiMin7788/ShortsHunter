package com.shortshunter.app.assistant

import android.app.Application
import com.shortshunter.app.detect.ShortFormHook

/** Personal build only: connects the checklist to the Shorts detection and starts the Duet sync. */
class AssistantApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ShortFormHook.ownScreens = setOf(
            ChecklistPopupActivity::class.java.name,
            AssistantActivity::class.java.name,
            VoiceAddActivity::class.java.name,
        )
        ShortFormHook.onEntered = ShortsReminder::onShortsEntered
        DuetSync.schedule(this)
    }
}
