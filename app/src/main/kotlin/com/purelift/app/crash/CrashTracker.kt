package com.purelift.app.crash

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import com.purelift.app.BuildConfig
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.sentry.android.core.SentryAndroid
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

object CrashTracker {
    private const val PREFS_NAME = "purelift_crash_prefs"
    private const val KEY_SENTRY_DSN = "sentry_dsn"
    private const val KEY_LAST_LAUNCH_MS = "last_crash_screen_ms"
    private const val CRASH_DIR = "crashes"
    private const val LAST_CRASH_FILE = "last_crash.txt"
    private const val HISTORY_FILE = "crash_history.log"
    private const val MAX_HISTORY_ENTRIES = 10
    private const val DEBOUNCE_MS = 3000L

    @Volatile
    private var installed = false

    @Volatile
    private var sentryEnabled = false

    fun isCrashProcess(context: Context): Boolean {
        val processName = runCatching { Application.getProcessName() }.getOrDefault("")
        return processName.endsWith(":crash")
    }

    fun getConfiguredDsn(context: Context, buildConfigDsn: String = BuildConfig.SENTRY_DSN): String {
        val saved = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SENTRY_DSN, "")
            .orEmpty()
            .trim()
        return saved.ifBlank { buildConfigDsn.trim() }
    }

    fun isSentryActive(): Boolean = sentryEnabled

    fun install(application: Application, buildConfigDsn: String = BuildConfig.SENTRY_DSN) {
        if (installed) return
        installed = true

        val dsn = getConfiguredDsn(application, buildConfigDsn)
        if (dsn.isNotBlank()) {
            initSentry(application, dsn)
        }

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = formatReport(thread, throwable)
            writeLocalCrash(application, report)

            if (sentryEnabled) {
                runCatching {
                    Sentry.captureException(throwable)
                    Sentry.flush(2000L)
                }
            }

            val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastLaunch = prefs.getLong(KEY_LAST_LAUNCH_MS, 0L)
            if (now - lastLaunch > DEBOUNCE_MS) {
                prefs.edit().putLong(KEY_LAST_LAUNCH_MS, now).commit()
                runCatching {
                    val intent = Intent(application, CrashReportActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        putExtra(CrashReportActivity.EXTRA_REPORT, report)
                    }
                    application.startActivity(intent)
                }
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } else {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun saveUserDsn(context: Context, dsn: String): Boolean {
        val app = context.applicationContext
        val trimmed = dsn.trim()
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SENTRY_DSN, trimmed)
            .apply()

        val effective = trimmed.ifBlank { BuildConfig.SENTRY_DSN.trim() }
        return if (effective.isNotBlank()) {
            initSentry(app, effective)
        } else {
            runCatching { Sentry.close() }
            sentryEnabled = false
            false
        }
    }

    private fun initSentry(context: Context, dsn: String): Boolean {
        return runCatching {
            SentryAndroid.init(context) { options ->
                options.dsn = dsn
                options.release = "com.purelift@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
                options.environment = "phone"
                options.isAnrEnabled = true
                options.isAttachStacktrace = true
                options.tracesSampleRate = 0.0
            }
            sentryEnabled = true
            true
        }.getOrElse {
            sentryEnabled = false
            false
        }
    }

    fun captureException(throwable: Throwable, tag: String, context: Context? = null) {
        val report = formatReport(Thread.currentThread(), throwable, tag)
        if (context != null) {
            writeLocalCrash(context, report)
        }
        if (sentryEnabled) {
            runCatching {
                Sentry.withScope { scope ->
                    scope.setTag("purelift_area", tag)
                    Sentry.captureException(throwable)
                }
            }
        }
    }

    fun sendTestError(): Boolean {
        if (!sentryEnabled) return false
        return runCatching {
            Sentry.captureMessage("PureLift phone Sentry test event", SentryLevel.INFO)
            Sentry.flush(2000L)
            true
        }.getOrDefault(false)
    }

    fun readLastCrash(context: Context): String? {
        val file = File(File(context.applicationContext.filesDir, CRASH_DIR), LAST_CRASH_FILE)
        return if (file.exists()) runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() } else null
    }

    fun clearCrashLogs(context: Context) {
        val dir = File(context.applicationContext.filesDir, CRASH_DIR)
        runCatching {
            File(dir, LAST_CRASH_FILE).delete()
            File(dir, HISTORY_FILE).delete()
        }
    }

    private fun writeLocalCrash(context: Context, report: String) {
        runCatching {
            val dir = File(context.applicationContext.filesDir, CRASH_DIR).apply { mkdirs() }
            File(dir, LAST_CRASH_FILE).writeText(report)
            val historyFile = File(dir, HISTORY_FILE)
            val separator = "\n====================\n"
            val existing = if (historyFile.exists()) historyFile.readText() else ""
            val entries = (existing.split(separator).filter { it.isNotBlank() } + report)
                .takeLast(MAX_HISTORY_ENTRIES)
            historyFile.writeText(entries.joinToString(separator))
        }
    }

    private fun formatReport(thread: Thread, throwable: Throwable, area: String? = null): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        return buildString {
            appendLine("PureLift Crash Report")
            appendLine("Time: $ts")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            area?.let { appendLine("Area: $it") }
            appendLine()
            append(throwable.stackTraceToString())
        }
    }
}
