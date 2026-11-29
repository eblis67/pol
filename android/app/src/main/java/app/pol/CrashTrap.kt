package app.pol

import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Last-resort crash recorder, installed before anything else in [PolApp.onCreate].
 *
 * An uncaught exception anywhere in the process appends its stack trace (timestamped, with the
 * thread's name) to `Pol-crash.txt`: in the app's external files directory, and — when the platform
 * lets an app write there — in the public Download folder, where the owner can find and send the
 * file without opening the app. Failures that were caught and survived (a guarded startup step)
 * are recorded the same way through [record]. The problem report includes the file's contents.
 *
 * Nothing here may throw: a failure to record is silently dropped.
 */
object CrashTrap {
    private const val FILE_NAME = "Pol-crash.txt"
    private const val MAX_CHARS = 200_000

    @Volatile private var appCtx: Context? = null
    private val lock = Any()
    private val seen = HashSet<String>()

    fun install(ctx: Context) {
        try {
            appCtx = ctx.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            if (previous is TrapHandler) return
            Thread.setDefaultUncaughtExceptionHandler(TrapHandler(previous))
        } catch (_: Throwable) {}
    }

    private class TrapHandler(private val previous: Thread.UncaughtExceptionHandler?) :
        Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, error: Throwable) {
            try { append("crash on thread '${thread.name}'", error) } catch (_: Throwable) {}
            previous?.uncaughtException(thread, error)
        }
    }

    /** Record a failure that was caught and survived (a guarded startup step); kept once per process per signature. */
    fun record(where: String, error: Throwable) {
        try {
            val signature = "$where:${error.javaClass.name}:${error.message}"
            synchronized(lock) { if (!seen.add(signature)) return }
            append("caught in $where", error)
        } catch (_: Throwable) {}
    }

    /** The recorded failures, newest last, or null when there are none. */
    fun read(ctx: Context): String? = try {
        val f = file(ctx)
        if (f != null && f.isFile && f.length() > 0) f.readText().takeLast(MAX_CHARS) else null
    } catch (_: Throwable) { null }

    private fun file(ctx: Context): File? =
        try { ctx.getExternalFilesDir(null)?.let { File(it, FILE_NAME) } } catch (_: Throwable) { null }

    private fun append(what: String, error: Throwable) {
        val ctx = appCtx ?: return
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = "\n===== $stamp — $what =====\n$sw"
        synchronized(lock) {
            try { file(ctx)?.let { f -> f.parentFile?.mkdirs(); f.appendText(text) } } catch (_: Throwable) {}
            try {
                @Suppress("DEPRECATION")
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (dl != null) File(dl, FILE_NAME).appendText(text)
            } catch (_: Throwable) {}
        }
        try { Log.e("Pol", "CrashTrap: $what", error) } catch (_: Throwable) {}
    }
}
