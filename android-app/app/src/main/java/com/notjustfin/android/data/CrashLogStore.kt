package com.notjustfin.android.data

import android.content.Context
import android.os.Build
import com.notjustfin.android.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight local crash log capture so users can copy/share the last fatal stack trace
 * directly from Sources & Account without needing adb logcat.
 * Never sends data anywhere automatically.
 */
object CrashLogStore {
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_BYTES = 32 * 1024
    private val installed = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { saveCrash(appContext, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun saveCrash(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val report = buildString {
            appendLine("NotJustFin v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Time: $stamp")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine("---")
            append(sw.toString())
        }.take(MAX_BYTES)
        File(context.filesDir, FILE_NAME).writeText(report, Charsets.UTF_8)
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return@runCatching null
        file.readText(Charsets.UTF_8).trim().takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) file.delete()
        }
    }
}
