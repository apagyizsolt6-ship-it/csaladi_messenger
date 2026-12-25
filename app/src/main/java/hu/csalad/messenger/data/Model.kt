package hu.csalad.messenger.data

import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A közös családi csevegés azonosítója. */
const val FAMILY_CHAT = "csalad"

object Kind {
    const val TEXT = "text"
    const val IMAGE = "image"
    const val AUDIO = "audio"
    const val LOCATION = "location"
    const val DELETED = "deleted"
}

data class Member(val uid: String, val name: String)

data class Chat(
    val id: String,
    val members: List<String> = emptyList(),
    val lastText: String = "",
    val lastSender: String = "",
    val lastAt: Long = 0,
    val readAt: Map<String, Long> = emptyMap()
) {
    fun isUnreadFor(uid: String): Boolean =
        lastSender.isNotEmpty() && lastSender != uid && lastAt > (readAt[uid] ?: 0)
}

data class Message(
    val id: String,
    val sender: String,
    val kind: String,
    val text: String,
    val lat: Double?,
    val lng: Double?,
    val durationMs: Long,
    val createdAt: Long,
    val reactions: Map<String, String>,
    val isPending: Boolean
)

/** Két ember csevegése; mindkét oldalról ugyanaz az azonosító jön ki. */
fun directChatId(a: String, b: String): String = if (a < b) "${a}_$b" else "${b}_$a"

/** A kettes csevegés másik résztvevője, a családi csevegésnél null. */
fun otherMember(chatId: String, me: String): String? =
    if (chatId == FAMILY_CHAT) null else chatId.split('_').firstOrNull { it != me }

/** A csevegéslistában és az értesítésben látszó rövid szöveg. */
fun previewText(kind: String, text: String): String = when (kind) {
    Kind.IMAGE -> "📷 Kép"
    Kind.AUDIO -> "🎤 Hangüzenet"
    Kind.LOCATION -> "📍 Tartózkodási hely"
    Kind.DELETED -> "Törölt üzenet"
    else -> text.replace('\n', ' ').take(120)
}

// Összetéveszthető karakterek (0/O, 1/I/L) nélkül
private const val CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

fun newInviteCode(random: SecureRandom = SecureRandom()): String =
    String(CharArray(12) { CODE_CHARS[random.nextInt(CODE_CHARS.length)] })

/** A begépelt kódból elhagyja a szóközt és kötőjelet. */
fun normalizeCode(input: String): String =
    input.uppercase(Locale.ROOT).filter { it.isLetterOrDigit() }

fun displayCode(code: String): String = code.chunked(4).joinToString("-")

/** Kik látták a megadott időpontban küldött üzenetet, a küldőt nem számítva. */
fun seenBy(createdAt: Long, readAt: Map<String, Long>, sender: String): Set<String> =
    readAt.filter { (uid, at) -> uid != sender && at >= createdAt }.keys

/** Például: ["👍" to 2, "❤️" to 1] */
fun reactionCounts(reactions: Map<String, String>): List<Pair<String, Int>> =
    reactions.values.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }

private val hungarian = Locale("hu", "HU")
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", hungarian)
private val dayFormat = DateTimeFormatter.ofPattern("MMMM d., EEEE", hungarian)
private val fullDayFormat = DateTimeFormatter.ofPattern("yyyy. MMMM d.", hungarian)
private val shortDayFormat = DateTimeFormatter.ofPattern("MMM d.", hungarian)

fun dateOf(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

fun timeLabel(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    timeFormat.format(Instant.ofEpochMilli(millis).atZone(zone))

fun dayLabel(day: LocalDate, today: LocalDate = LocalDate.now()): String = when {
    day == today -> "Ma"
    day == today.minusDays(1) -> "Tegnap"
    day.year == today.year -> dayFormat.format(day)
    else -> fullDayFormat.format(day)
}

fun listTimeLabel(
    millis: Long,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): String {
    val day = dateOf(millis, zone)
    return when (day) {
        today -> timeLabel(millis, zone)
        today.minusDays(1) -> "Tegnap"
        else -> shortDayFormat.format(day)
    }
}

fun durationLabel(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
}
