package com.hypergrapher.flove.feature.devtools

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import java.io.File
import java.time.Instant

/**
 * Dev builds only: the last crash stays on the phone and opens at the next start, to copy or share (no adb needed).
 * The report holds the stack trace, the app version and the phone model; it leaves the phone only when Burak shares it.
 */
internal object CrashCatcher {
    private const val FILE = "dev-last-crash.txt"

    fun file(context: Context) = File(context.filesDir, FILE)

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(app).writeText(report(app, thread, error)) }
            previous?.uncaughtException(thread, error)
        }
        if (file(app).exists()) app.registerActivityLifecycleCallbacks(ShowReport(app))
    }

    fun report(
        context: Context,
        thread: Thread,
        error: Throwable,
    ): String =
        buildString {
            val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            appendLine("Flove ${info?.versionName.orEmpty()} (${context.packageName})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("At ${Instant.now()}, thread ${thread.name}")
            appendLine()
            append(error.stackTraceToString())
        }

    /** Opens the report once, over the first screen of the next start. */
    private class ShowReport(
        private val app: Application,
    ) : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (activity is CrashReportActivity) return
            app.unregisterActivityLifecycleCallbacks(this)
            if (file(app).exists()) activity.startActivity(Intent(activity, CrashReportActivity::class.java))
        }

        override fun onActivityCreated(
            activity: Activity,
            savedInstanceState: Bundle?,
        ) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(
            activity: Activity,
            outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}

/** Installs [CrashCatcher] when the app process starts; only the dev builds have this module, so only they catch. */
class CrashCatcherProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        (context?.applicationContext as? Application)?.let(CrashCatcher::install)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
