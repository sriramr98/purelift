package com.purelift.wear.crash

import android.app.Application
import android.content.Context
import android.os.Build
import com.purelift.wear.BuildConfig
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WearCrashTracker {
    private const val PREFS_NAME = "purelift_wear_crash_prefs"
    private const val KEY_SENTRY_DSN = "sentry_dsn"
    private const val CRASH_DIR = "crashes"
    private const val LAST_CRASH_FILE = "last_crash.txt"

    @Volatile
    private var installed = false

    @Volatile
    private var sentryEnabled = false

    fun install(application: Application, buildConfigDsn: String = BuildConfig.SENTRY_DSN) {
        if (installed) return
        installed = true

        val saved = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SENTRY_DSN, "")
            .orEmpty()
            .trim()
        val effective = saved.ifBlank { buildConfigDsn.trim() }
        if (effective.isNotBlank()) {
            initSentry(application, effective)
        }

        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            writeLocalCrash(application, thread, throwable)
            if (sentryEnabled) {
                runCatching {
                    Sentry.captureException(throwable)
                    Sentry.flush(2000L)
                }
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    fun updateSyncedDsn(context: Context, dsnFromPhone: String) {
        val trimmed = dsnFromPhone.trim()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getString(KEY_SENTRY_DSN, "").orEmpty()
        if (trimmed == current) return
        prefs.edit().putString(KEY_SENTRY_DSN, trimmed).apply()
        val effective = trimmed.ifBlank { BuildConfig.SENTRY_DSN.trim() }
        if (effective.isNotBlank()) {
            initSentry(context.applicationContext, effective)
        }
    }

    private fun initSentry(context: Context, dsn: String) {
        runCatching {
            SentryAndroid.init(context) { options ->
                options.dsn = dsn
                options.release = "com.purelift.wear@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
                options.environment = "wear"
                options.isAnrEnabled = true
                options.isAttachStacktrace = true
                options.tracesSampleRate = 0.0
            }
            sentryEnabled = true
        }.onFailure {
            sentryEnabled = false
        }
    }

    fun captureException(throwable: Throwable, area: String) {
        if (sentryEnabled) {
            runCatching {
                Sentry.withScope { scope ->
                    scope.setTag("purelift_area", area)
                    Sentry.captureException(throwable)
                }
            }
        }
    }

    private fun writeLocalCrash(context: Context, thread: Thread, throwable: Throwable) {
        runCatching {
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
            val report = buildString {
                appendLine("PureLift Wear Crash Report")
                appendLine("Time: $ts")
                appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("Thread: ${thread.name}")
                appendLine()
                append(throwable.stackTraceToString())
            }
            val dir = File(context.applicationContext.filesDir, CRASH_DIR).apply { mkdirs() }
            File(dir, LAST_CRASH_FILE).writeText(report)
        }
    }
}
