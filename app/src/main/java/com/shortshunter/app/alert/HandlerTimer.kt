package com.shortshunter.app.alert

import android.os.Handler
import android.os.Looper

/**
 * Single-slot [TimerPort] on the main looper: [schedule] replaces any pending action, [cancel] is idempotent.
 */
class HandlerTimer(private val handler: Handler = Handler(Looper.getMainLooper())) : TimerPort {

    private var pending: Runnable? = null

    override fun schedule(delayMs: Long, action: () -> Unit) {
        cancel()
        val r = object : Runnable {
            override fun run() {
                if (pending === this) pending = null
                action()
            }
        }
        pending = r
        handler.postDelayed(r, delayMs.coerceAtLeast(0L))
    }

    override fun cancel() {
        pending?.let { handler.removeCallbacks(it) }
        pending = null
    }
}
