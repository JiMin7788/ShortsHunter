package com.shortshunter.app.detect

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Debug dump of a target app's view tree (moved from the stage-1 `ScreenDumpService`), used to confirm the
 * Shorts/Reels marker IDs. Must only be called when debug dump mode is on (D7 / P2 — the service checks
 * debug build + `settings.debugDump`; this android-tier class does not).
 *
 * Output (unchanged from the old service):
 *  - Logcat tag "SH-Dump": header + one line per node
 *  - Files: <externalFilesDir>/dumps/<pkg-suffix>_<HHmmss_SSS>.txt, newest [MAX_FILES] kept
 *    `adb pull /sdcard/Android/data/com.shortshunter.app/files/dumps`
 *
 * Tree walk on the calling (main) thread; file writes on a single-thread executor. Call [shutdown] when done.
 */
class ScreenDumper(private val context: Context) {

    private val io: ExecutorService = Executors.newSingleThreadExecutor()

    /** Structural signature of the last dump, per package (identical trees are skipped). */
    private val lastSignature = HashMap<String, Int>()

    /** Dumps the tree under [root] for [pkg]. [windowClass] is the last TYPE_WINDOW_STATE_CHANGED class. */
    fun dump(root: AccessibilityNodeInfo, pkg: String, windowClass: String?) {
        val lines = ArrayList<String>(512)
        val ids = LinkedHashSet<String>()
        val markers = LinkedHashSet<String>()
        var count = 0
        var sig = 17

        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (count >= MAX_NODES || depth > MAX_DEPTH) return
            count++

            val cls = node.className?.toString()?.substringAfterLast('.').orEmpty()
            val id = node.viewIdResourceName
            val text = node.text?.toString()?.oneLine()
            val desc = node.contentDescription?.toString()?.oneLine()
            val bounds = Rect().also { node.getBoundsInScreen(it) }

            sig = 31 * sig + cls.hashCode()
            sig = 31 * sig + (id?.hashCode() ?: 0)
            sig = 31 * sig + depth
            if (id != null) ids += id
            listOfNotNull(id, desc).firstOrNull { MARKER.containsMatchIn(it) }
                ?.let { markers += it }

            val sb = StringBuilder()
            sb.append("  ".repeat(depth)).append(cls)
            if (id != null) sb.append(" id=").append(id.substringAfter(":id/"))
            if (!text.isNullOrEmpty()) sb.append(" text=\"").append(text).append('"')
            if (!desc.isNullOrEmpty()) sb.append(" desc=\"").append(desc).append('"')
            sb.append(' ').append(bounds.toShortString())
            if (node.isScrollable) sb.append(" [scroll]")
            if (node.isClickable) sb.append(" [click]")
            if (node.isSelected) sb.append(" [sel]")
            if (!node.isVisibleToUser) sb.append(" [hidden]")
            lines += sb.toString()

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
                child.recycleCompat()
            }
        }

        walk(root, 0) // root is owned by the caller; not recycled here.

        if (lastSignature[pkg] == sig) return // same structure as last dump
        lastSignature[pkg] = sig

        val time = SimpleDateFormat("HHmmss_SSS", Locale.US).format(Date())
        val header = buildString {
            appendLine("=== $pkg @ $time ===")
            appendLine("window=$windowClass")
            appendLine("nodes=$count${if (count >= MAX_NODES) " (truncated)" else ""}")
            appendLine("markers=$markers")
            appendLine("ids(${ids.size})=${ids.joinToString { it.substringAfter(":id/") }}")
        }

        Log.i(TAG_DUMP, header)
        lines.forEach { Log.v(TAG_DUMP, it) }

        val body = header + lines.joinToString("\n", postfix = "\n")
        val name = "${pkg.substringAfterLast('.')}_$time.txt"
        try {
            io.execute { writeDump(name, body) }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            Log.w(TAG_DUMP, "dumper already shut down", e)
        }
    }

    /** Stops the writer thread; pending writes still finish. */
    fun shutdown() {
        io.shutdown()
    }

    private fun writeDump(name: String, body: String) {
        val dir = dumpDir() ?: return
        runCatching {
            dir.mkdirs()
            File(dir, name).writeText(body)
            dir.listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.drop(MAX_FILES)
                ?.forEach { it.delete() }
        }.onFailure { Log.w(TAG_DUMP, "write failed", it) }
    }

    private fun dumpDir(): File? = context.getExternalFilesDir(null)?.let { File(it, "dumps") }

    private fun String.oneLine(): String =
        replace('\n', ' ').let { if (it.length > MAX_TEXT) it.take(MAX_TEXT) + "…" else it }

    @Suppress("DEPRECATION")
    private fun AccessibilityNodeInfo.recycleCompat() {
        if (Build.VERSION.SDK_INT < 33) recycle()
    }

    private companion object {
        const val TAG_DUMP = "SH-Dump"
        const val MAX_NODES = 3000
        const val MAX_DEPTH = 80
        const val MAX_TEXT = 60
        const val MAX_FILES = 300

        /** Candidate keywords surfaced in the header. */
        val MARKER = Regex("reel|short|clips", RegexOption.IGNORE_CASE)
    }
}
