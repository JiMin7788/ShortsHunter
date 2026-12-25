package com.shortshunter.app.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Outcome of one send. */
enum class SendResult {
    OK,
    /** URL or token missing / not an Apps Script web app URL. */
    NOT_CONFIGURED,
    /** No connection (or a temporary server error); a forwarded mail keeps waiting. */
    NETWORK,
    /** The web app answered, but not with `{"ok":true}` (wrong token, script error, not deployed for "Anyone"). */
    REJECTED,
}

/**
 * Posts mails to the Apps Script web app on one background thread, in order. While there is no connection a mail
 * waits in memory and is retried when the network returns, for up to [MAX_AGE_MS]; nothing is written to disk, so
 * waiting mails are lost if the process dies. At most [QUEUE_LIMIT] mails wait; beyond that the oldest is dropped.
 */
object WebhookSender {

    private const val QUEUE_LIMIT = 500
    private const val MAX_AGE_MS = 24 * 60 * 60 * 1000L

    private val executor = ThreadPoolExecutor(
        1, 1, 30L, TimeUnit.SECONDS, LinkedBlockingQueue(QUEUE_LIMIT), ThreadPoolExecutor.DiscardOldestPolicy(),
    ).apply { allowCoreThreadTimeOut(true) }
    private val main = Handler(Looper.getMainLooper())

    /** Queues [mail] for a notification that arrived at [receivedAt]. */
    fun send(context: Context, mail: Mail, receivedAt: Long) {
        val app = context.applicationContext
        val item = Outgoing(mail, UUID.randomUUID().toString(), receivedAt)
        executor.execute { deliver(app, item) }
    }

    /** Sends [mail] once, now, past the queue (test button); [onResult] runs on the main thread. */
    fun sendTest(context: Context, config: AssistantConfig, mail: Mail, onResult: (SendResult) -> Unit) {
        val store = AssistantStore(context)
        thread(name = "assistant-test") {
            val now = System.currentTimeMillis()
            val result = post(config, Outgoing(mail, UUID.randomUUID().toString(), now))
            store.saveLastResult(System.currentTimeMillis(), result)
            main.post { onResult(result) }
        }
    }

    /** Settings are re-read on every attempt: a corrected URL applies, and switching the assistant off stops it. */
    private fun deliver(context: Context, item: Outgoing) {
        val store = AssistantStore(context)
        var attempt = 0
        while (System.currentTimeMillis() - item.receivedAt < MAX_AGE_MS) {
            val config = store.load()
            if (!config.enabled) return
            val result = post(config, item)
            store.saveLastResult(System.currentTimeMillis(), result)
            if (result != SendResult.NETWORK) return
            awaitRetry(context, retryDelayMs(attempt++))
        }
    }

    /** Waits [delayMs]; when offline, wakes early as soon as a usable network is back (never before 5 s). */
    private fun awaitRetry(context: Context, delayMs: Long) {
        val minimum = retryDelayMs(0)
        Thread.sleep(minimum)
        val rest = delayMs - minimum
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm.activeNetwork != null) {
            if (rest > 0) Thread.sleep(rest)
            return
        }
        val back = CountDownLatch(1)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // API 29+ reports right after this whether the app may use it (Doze, data saver).
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) back.countDown()
            }

            override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
                if (!blocked) back.countDown()
            }
        }
        cm.registerDefaultNetworkCallback(callback)
        try {
            back.await(retryDelayMs(Int.MAX_VALUE), TimeUnit.MILLISECONDS)
        } finally {
            cm.unregisterNetworkCallback(callback)
        }
    }

    private fun post(config: AssistantConfig, item: Outgoing): SendResult {
        if (!config.canSend) return SendResult.NOT_CONFIGURED
        return request(config.webhookUrl, payload(config.token, item)).first
    }

    /** Posts [json] and returns the outcome with the reply text (cut to [maxReply] characters). Blocking. */
    internal fun request(url: String, json: String, maxReply: Int = 2000): Pair<SendResult, String> = try {
        postOnce(url, json.toByteArray(Charsets.UTF_8), maxReply)
    } catch (e: IOException) {
        SendResult.NETWORK to ""
    }

    /**
     * One POST. Apps Script runs `doPost` and answers 302 to the output; the redirect is followed (as a GET) to
     * read it.
     */
    @Throws(IOException::class)
    private fun postOnce(url: String, body: ByteArray, maxReply: Int): Pair<SendResult, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            if (code == 429 || code >= 500) return SendResult.NETWORK to ""
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { r ->
                val buf = CharArray(4096)
                buildString {
                    while (length < maxReply) {
                        val n = r.read(buf)
                        if (n < 0) break
                        append(buf, 0, n)
                    }
                }
            }.orEmpty()
            return (if (isOkResponse(code, text)) SendResult.OK else SendResult.REJECTED) to text
        } finally {
            conn.disconnect()
        }
    }
}
