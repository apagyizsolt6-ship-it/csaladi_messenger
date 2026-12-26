package hu.csalad.messenger.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class ScheduledText(
    val id: String,
    val sender: String,
    val chatId: String,
    val text: String,
    val at: Long
)

/** Az időzített üzenetek; ezen a telefonon várnak, és innen mennek el. */
object Scheduled {
    var items by mutableStateOf(emptyList<ScheduledText>())
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("idozitett", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val array = JSONArray(prefs(context).getString("lista", "[]"))
        items = List(array.length()) {
            val o = array.getJSONObject(it)
            ScheduledText(
                o.getString("id"), o.getString("sender"), o.getString("chat"),
                o.getString("text"), o.getLong("at")
            )
        }
    }

    private fun save(context: Context, list: List<ScheduledText>) {
        items = list
        val array = JSONArray()
        list.forEach {
            array.put(
                JSONObject().put("id", it.id).put("sender", it.sender).put("chat", it.chatId)
                    .put("text", it.text).put("at", it.at)
            )
        }
        prefs(context).edit().putString("lista", array.toString()).apply()
    }

    @Synchronized
    fun add(context: Context, item: ScheduledText) = save(context, items + item)

    @Synchronized
    fun remove(context: Context, id: String) = save(context, items.filter { it.id != id })
}
