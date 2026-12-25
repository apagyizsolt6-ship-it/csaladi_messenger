package hu.csalad.messenger

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File

/** Ha az app váratlanul bezárult, a következő indításkor el lehet küldeni az okát. */
object CrashLog {
    private fun file(context: Context) = File(context.filesDir, "hiba.txt")

    private fun header() =
        "Családi Messenger ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, " +
            "Android ${Build.VERSION.RELEASE}\n"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file(context).writeText(header() + error.stackTraceToString().take(6000))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** A legutóbbi hiba leírása, vagy null. A natív összeomlást a rendszertől kérdezi le. */
    fun read(context: Context): String? {
        val saved = file(context)
        if (saved.exists()) return saved.readText()
        if (Build.VERSION.SDK_INT < 30) return null

        val prefs = context.getSharedPreferences("hibanaplo", Context.MODE_PRIVATE)
        val exit = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 10)
            .firstOrNull {
                it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    it.reason == ApplicationExitInfo.REASON_ANR
            } ?: return null
        if (exit.timestamp <= prefs.getLong("latott", 0)) return null
        // Lefagyásnál a rendszer elmenti, hol állt a képernyő szála
        val stack = runCatching {
            exit.traceInputStream?.bufferedReader()?.use { it.readText() }
                ?.substringAfter("\n\"main\"", "")
                ?.substringBefore("\n\n")
                ?.take(4000)
        }.getOrNull().orEmpty()
        val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(exit.timestamp))
        return header() + "Natív hiba vagy lefagyás ($time): ${exit.reason}, ${exit.description}\n$stack"
    }

    fun clear(context: Context) {
        file(context).delete()
        context.getSharedPreferences("hibanaplo", Context.MODE_PRIVATE)
            .edit().putLong("latott", System.currentTimeMillis()).apply()
    }
}
