package hu.csalad.messenger.service

import android.content.Context
import hu.csalad.messenger.data.isQuiet
import java.time.LocalTime

/** A hangok és a csendes idő beállításai; csak ezen a telefonon érvényesek. */
object AlertPrefs {
    private fun prefs(context: Context) = context.getSharedPreferences("hangok", Context.MODE_PRIVATE)

    /** null: a telefon alap csengőhangja, üres szöveg: néma. */
    fun ringtone(context: Context): String? = prefs(context).getString("csengo", null)

    fun setRingtone(context: Context, uri: String?) {
        prefs(context).edit().putString("csengo", uri).apply()
    }

    fun quietOn(context: Context) = prefs(context).getBoolean("csend", false)
    fun quietFrom(context: Context) = prefs(context).getInt("csendTol", 22 * 60)
    fun quietTo(context: Context) = prefs(context).getInt("csendIg", 7 * 60)

    fun setQuiet(context: Context, on: Boolean, from: Int, to: Int) {
        prefs(context).edit()
            .putBoolean("csend", on).putInt("csendTol", from).putInt("csendIg", to)
            .apply()
    }

    fun isQuietNow(context: Context): Boolean {
        val now = LocalTime.now()
        return quietOn(context) &&
            isQuiet(now.hour * 60 + now.minute, quietFrom(context), quietTo(context))
    }
}
