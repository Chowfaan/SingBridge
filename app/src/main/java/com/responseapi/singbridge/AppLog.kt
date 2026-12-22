package com.responseapi.singbridge

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object AppLog {
    private const val MAX_LINES = 500
    private const val MAX_FILE_BYTES = 300_000L
    private const val NOTIFY_DELAY_MS = 80L
    private val lines = ArrayDeque<String>()
    private val listeners = mutableListOf<(String) -> Unit>()
    private val format = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private var logFile: File? = null
    private var crashFile: File? = null
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "app-log").apply { isDaemon = true }
    }
    private val handler = Handler(Looper.getMainLooper())
    private var notifyScheduled = false
    private val notifyRunnable = Runnable { notifyListenersNow() }

    @Synchronized
    fun init(context: Context) {
        if (logFile != null) {
            return
        }
        val file = File(context.cacheDir, "app_history.log")
        logFile = file
        crashFile = File(context.cacheDir, "last_crash.txt")
        if (file.isFile) {
            for (line in readLastLines(file, MAX_LINES)) {
                lines.addLast(line)
            }
        }
        append("进程启动 pid=${Process.myPid()}")
        if (crashFile!!.isFile) {
            val text = crashFile!!.readText().trim()
            if (text.isNotEmpty()) {
                append("上次进程崩溃记录:\n$text")
            }
            crashFile!!.delete()
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val trace = StringWriter()
                error.printStackTrace(PrintWriter(trace))
                crashFile!!.writeText("${format.format(Date())} thread=${thread.name}\n$trace")
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    @Synchronized
    fun add(message: String) {
        append("[${format.format(Date())}] $message")
    }

    private fun append(entry: String) {
        lines.addLast(entry)
        while (lines.size > MAX_LINES) {
            lines.removeFirst()
        }
        scheduleFileWrite(entry)
        scheduleNotify()
    }

    private fun scheduleFileWrite(entry: String) {
        val file = logFile ?: return
        writer.execute {
            try {
                file.appendText(entry + "\n")
                if (file.length() > MAX_FILE_BYTES) {
                    val snapshot = synchronized(this) { lines.joinToString("\n") + "\n" }
                    file.writeText(snapshot)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun scheduleNotify() {
        if (listeners.isEmpty() || notifyScheduled) {
            return
        }
        notifyScheduled = true
        handler.postDelayed(notifyRunnable, NOTIFY_DELAY_MS)
    }

    private fun notifyListenersNow() {
        val snapshot: String
        val targets: List<(String) -> Unit>
        synchronized(this) {
            notifyScheduled = false
            snapshot = snapshotLocked()
            targets = listeners.toList()
        }
        for (listener in targets) {
            listener(snapshot)
        }
    }

    private fun readLastLines(file: File, max: Int): List<String> {
        return try {
            val all = file.readLines()
            if (all.size > max) all.subList(all.size - max, all.size) else all
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun snapshot(): String = snapshotLocked()

    @Synchronized
    fun clear() {
        lines.clear()
        logFile?.let { file ->
            writer.execute {
                try {
                    file.writeText("")
                } catch (_: Exception) {
                }
            }
        }
        handler.removeCallbacks(notifyRunnable)
        notifyListenersNow()
    }

    private fun snapshotLocked(): String = lines.joinToString("\n")

    @Synchronized
    fun addListener(listener: (String) -> Unit) {
        listeners.add(listener)
        listener(snapshotLocked())
    }

    @Synchronized
    fun removeListener(listener: (String) -> Unit) {
        listeners.remove(listener)
    }
}
