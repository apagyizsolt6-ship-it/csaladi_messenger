package hu.csalad.messenger.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** Saját becenevek a családtagoknak; csak ezen a telefonon érvényesek. */
object Nicknames {
    /** Tag azonosítója → becenév. */
    val all = MutableStateFlow<Map<String, String>>(emptyMap())

    private fun prefs(context: Context) = context.getSharedPreferences("becenevek", Context.MODE_PRIVATE)

    fun load(context: Context) {
        all.value = prefs(context).all.mapNotNull { (uid, name) -> (name as? String)?.let { uid to it } }.toMap()
    }

    /** Üres név esetén visszaáll az eredeti. */
    fun set(context: Context, uid: String, name: String) {
        val clean = name.replace('\n', ' ').trim().take(30)
        val editor = prefs(context).edit()
        if (clean.isEmpty()) {
            editor.remove(uid)
            all.value = all.value - uid
        } else {
            editor.putString(uid, clean)
            all.value = all.value + (uid to clean)
        }
        editor.apply()
    }
}
