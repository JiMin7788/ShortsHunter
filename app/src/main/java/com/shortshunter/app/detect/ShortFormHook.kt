package com.shortshunter.app.detect

import android.content.Context

/**
 * Extension point for the personal build (`src/personal`): told when a short-form session starts. Store builds never
 * set anything here, so it does nothing for them. Set once in `Application.onCreate`; read on the main thread.
 */
object ShortFormHook {
    /** Called with the accessibility service when Shorts / Reels / TikTok becomes visible. */
    var onEntered: ((Context) -> Unit)? = null

    /** Our own full-screen activities besides MainActivity: opening one means Shorts is no longer in front. */
    var ownScreens: Set<String> = emptySet()
}
