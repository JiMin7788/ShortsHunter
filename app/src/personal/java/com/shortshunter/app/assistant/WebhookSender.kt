package com.shortshunter.app.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Outcome of one send. */
enum class SendResult {
    OK,
    /** URL or token missing / not an Apps Script web app URL. */
    NOT_CONFIGURED,
    /** No connection after every retry. */
    NETWORK,
    /** The web app answered, but not with `{"ok":true}` (wrong token, script error, not deployed for "Anyone"). */
    REJECTED,
}

/**
 * Posts mails to the Apps Script web app on one background thread, in order. A network failure is retried after
 * [RETRY_DELAYS_MS]; then the mail is dropped (nothing is ever written to disk). At most [QUEUE_LIMIT] mails wait;
 * beyond that the oldest waiting one is dropped.
 */
object WebhookSender {

    private val RETRY_DELAYS_MS = longArrayOf(5_000L, 30_000L)
    private const val QUEUE_LIMIT = 50

    private val executor = ThreadPoolExecutor(
        1, 1, 30L, TimeUnit.SECONDS, LinkedBlockingQueue(QUEUE_LIMIT), ThreadPoolExecutor.DiscardOldestPolicy(),
    ).apply { allowCoreThreadTimeOut(true) }
    private val main = Handler(Looper.getMainLooper())

    /** Queues [mail]; [onResult] (optional) runs on the main thread. [retry] = false tries once (test button). */
    fun send(
        context: Context,
        config: AssistantConfig,
        mail: Mail,
        retry: Boolean = true,
        onResult: ((SendResult) -> Unit)? = null,
    ) {
        val store = AssistantStore(context)
        executor.execute {
            val result = if (config.canSend) post(config, mail, retry) else SendResult.NOT_CONFIGURED
            store.saveLastResult(System.currentTimeMillis(), result)
            if (onResult != null) main.post { onResult(result) }
        }
    }

    private fun post(config: AssistantConfig, mail: Mail, retry: Boolean): SendResult {
        val body = payload(config.token, mail).toByteArray(Charsets.UTF_8)
        var attempt = 0
        while (true) {
            try {
                return if (postOnce(config.webhookUrl, body)) SendResult.OK else SendResult.REJECTED
            } catch (e: IOException) {
                if (!retry || attempt >= RETRY_DELAYS_MS.size) return SendResult.NETWORK
                try {
                    Thread.sleep(RETRY_DELAYS_MS[attempt++])
                } catch (ie: InterruptedException) {
                    return SendResult.NETWORK
                }
            }
        }
    }

    /**
     * One POST. Apps Script runs `doPost` and answers 302 to the output; the redirect is followed (as a GET) to
     * read it.
     */
    @Throws(IOException::class)
    private fun postOnce(url: String, body: ByteArray): Boolean {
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
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { r ->
                val buf = CharArray(2000)
                val n = r.read(buf)
                if (n > 0) String(buf, 0, n) else ""
            }.orEmpty()
            return isOkResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }
}
