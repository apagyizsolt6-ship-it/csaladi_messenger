package hu.csalad.messenger.data

import java.time.Instant
import java.time.ZoneId

/** A címzett válasza egy neki szóló üzenetre. */
object Answer {
    const val SEEN = "seen"
    const val YES = "yes"
    const val LATER = "later"
    const val NO = "no"
    const val DONE = "done"
}

data class Reply(val state: String, val at: Long)

/** A közös csevegésben valakinek külön szóló üzenet adatai. */
data class Request(
    val to: List<String>,
    val urgent: Boolean = false,
    /** Határidő; 0, ha nincs. */
    val due: Long = 0,
    /** Ha [ASK_WHERE], a címzett helyét kéri. */
    val ask: String = "",
    /** Ennyi perc után szól újra, ha nincs válasz; 0, ha nem. */
    val remind: Int = 0,
    val answers: Map<String, Reply> = emptyMap()
) {
    /** Még várunk tőle valamit. */
    fun isOpenFor(uid: String): Boolean =
        uid in to && answers[uid]?.state.let { it != Answer.DONE && it != Answer.NO }

    val isAllDone: Boolean get() = to.isNotEmpty() && to.all { answers[it]?.state == Answer.DONE }
}

const val ASK_WHERE = "where"

/** Ennyi ideig figyeljük a kéréseket. */
const val REQUEST_WINDOW_MS = 72 * 3_600_000L

fun replyLabel(state: String): String = when (state) {
    Answer.SEEN -> "👍 látta"
    Answer.YES -> "✅ megcsinálja"
    Answer.LATER -> "⏳ később"
    Answer.NO -> "❌ nem tudja"
    Answer.DONE -> "☑️ elintézte"
    else -> state
}

/** A választható határidők; ami már elmúlt, kimarad. */
fun dueOptions(now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, Long>> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    fun at(days: Long, hour: Int) =
        today.plusDays(days).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    return listOf(
        "1 órán belül" to now + 3_600_000L,
        "17:00-ig" to at(0, 17),
        "Ma estig" to at(0, 21),
        "Holnap estig" to at(1, 20)
    ).filter { it.second > now }
}

/** Például: „még 4 óra 20 perc”. */
fun leftLabel(due: Long, now: Long): String {
    val minutes = (due - now + 59_999) / 60_000
    return when {
        due <= now -> "lejárt"
        minutes < 60 -> "még $minutes perc"
        minutes % 60 == 0L -> "még ${minutes / 60} óra"
        else -> "még ${minutes / 60} óra ${minutes % 60} perc"
    }
}
