package hu.csalad.messenger.data

import java.security.SecureRandom
import java.text.Normalizer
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
    const val FILE = "file"
}

class Member(
    val uid: String,
    /** Ami látszik: a saját becenév, ha van. */
    val name: String,
    val photo: ByteArray? = null,
    /** Amit ő maga adott meg. */
    val realName: String = name
)

data class Presence(val online: Boolean, val lastSeen: Long)

data class Chat(
    val id: String,
    val members: List<String> = emptyList(),
    val lastText: String = "",
    val lastSender: String = "",
    val lastAt: Long = 0,
    val readAt: Map<String, Long> = emptyMap(),
    /** A legutóbbi névre szóló üzenet címzettjei és ideje. */
    val lastTo: List<String> = emptyList(),
    val lastToAt: Long = 0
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
    val isPending: Boolean,
    val replyTo: String? = null,
    val isEdited: Boolean = false,
    /** Fájl mérete bájtban; a régi üzeneteknél 0. */
    val size: Long = 0,
    /** Hány darabban van fent a nagy fájl; 0, ha egyben. */
    val parts: Int = 0,
    /** Kik hallgatták meg a hangüzenetet. */
    val heard: Set<String> = emptySet(),
    /** Élő helyzetnél eddig frissül; 0, ha egyszeri. */
    val until: Long = 0,
    /** Ha valakinek külön szól. */
    val request: Request? = null
) {
    val isSticker get() = kind == Kind.IMAGE && text == STICKER
}

/** A matrica olyan kép, amelynek a szövege ez. */
const val STICKER = "sticker"

private val VIDEO_ENDINGS = listOf(".mp4", ".3gp", ".webm", ".mov", ".mkv")

fun isVideoName(name: String): Boolean = VIDEO_ENDINGS.any { name.endsWith(it, ignoreCase = true) }

/** Ennyi időn belül küldött képek kerülnek egy albumba. */
private const val ALBUM_GAP_MS = 2 * 60_000L

/**
 * Az egymás után küldött képek csoportjai. A [messages] a legújabbal kezdődik; a kulcs a
 * csoport legújabb üzenete, az érték a csoport a legrégebbivel kezdve. A válasz és a
 * reakciót kapott kép külön marad, hogy azok látsszanak.
 */
fun albums(messages: List<Message>): Map<String, List<Message>> {
    fun fits(m: Message) = m.kind == Kind.IMAGE && !m.isSticker && m.replyTo == null && m.reactions.isEmpty()
    val result = mutableMapOf<String, List<Message>>()
    var start = 0
    while (start < messages.size) {
        var end = start
        while (fits(messages[start]) && end + 1 < messages.size) {
            val next = messages[end + 1]
            if (!fits(next) || next.sender != messages[start].sender ||
                messages[end].createdAt - next.createdAt > ALBUM_GAP_MS
            ) break
            end++
        }
        if (end > start) result[messages[start].id] = messages.subList(start, end + 1).reversed()
        start = end + 1
    }
    return result
}

/** Két ember csevegése; mindkét oldalról ugyanaz az azonosító jön ki. */
fun directChatId(a: String, b: String): String = if (a < b) "${a}_$b" else "${b}_$a"

/** A „Mentett üzenetek”: kettes csevegés saját magaddal. */
fun savedChatId(me: String): String = directChatId(me, me)

/** A kettes csevegés másik résztvevője, a családi csevegésnél null. */
fun otherMember(chatId: String, me: String): String? =
    if (chatId == FAMILY_CHAT) null else chatId.split('_').firstOrNull { it != me }

/** A csevegéslistában és az értesítésben látszó rövid szöveg. */
fun previewText(kind: String, text: String): String = when (kind) {
    Kind.IMAGE -> if (text == STICKER) "🌟 Matrica" else "📷 Kép"
    Kind.AUDIO -> "🎤 Hangüzenet"
    Kind.LOCATION -> "📍 Tartózkodási hely"
    Kind.DELETED -> "Törölt üzenet"
    Kind.FILE -> if (isVideoName(text)) "🎬 Videó" else "📄 ${text.take(100)}"
    else -> parseFormat(text).text.replace('\n', ' ').take(120)
}

/** Egy hívás nyoma a csevegésben; a hívó küldi, mindkét fél látja. */
data class CallInfo(val isVideo: Boolean, val duration: String?)

fun callRecord(isVideo: Boolean, talkedMillis: Long?): String {
    val icon = if (isVideo) "📹" else "📞"
    return if (talkedMillis == null) {
        "$icon Nem fogadott ${if (isVideo) "videóhívás" else "hívás"}"
    } else {
        "$icon ${if (isVideo) "Videóhívás" else "Hívás"} · ${durationLabel(talkedMillis)}"
    }
}

private val answeredCall = Regex("(📞 Hívás|📹 Videóhívás) · (\\d+:\\d\\d)")

/** Null, ha a szöveg nem hívásbejegyzés. */
fun parseCallRecord(text: String): CallInfo? {
    if (text == callRecord(false, null)) return CallInfo(false, null)
    if (text == callRecord(true, null)) return CallInfo(true, null)
    val (kind, duration) = answeredCall.matchEntire(text)?.destructured ?: return null
    return CallInfo(kind.startsWith("📹"), duration)
}

/** A közös csevegés előnézete törlés után; a Firebase-szabályok is ezt a szöveget engedik. */
const val CLEARED_TEXT = "A beszélgetés törölve"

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

/** Ha az app leáll, mielőtt jelezné, ennyi idő után már nem számít elérhetőnek. */
private const val ONLINE_WINDOW_MS = 180_000L

fun presenceLabel(
    presence: Presence?,
    now: Long,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): String? = when {
    presence == null || presence.lastSeen == 0L -> null
    presence.online && now - presence.lastSeen < ONLINE_WINDOW_MS -> "Online"
    dateOf(presence.lastSeen, zone) == today -> "Utoljára itt: ${timeLabel(presence.lastSeen, zone)}"
    else -> "Utoljára itt: ${listTimeLabel(presence.lastSeen, today, zone)}"
}

private val accents = Regex("\\p{M}+")

/** Kereséshez: kisbetűs, ékezet nélküli alak. */
fun searchKey(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(accents, "").lowercase(hungarian)

fun searchMessages(messages: List<Message>, query: String): List<Message> {
    val key = searchKey(query.trim())
    if (key.length < 2) return emptyList()
    return messages.filter { it.kind == Kind.TEXT && key in searchKey(it.text) }
}

fun durationLabel(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
}

/** Ennyi szünet után kerül újra időpont a beszélgetés közepére. */
private const val TIME_GAP_MS = 15 * 60_000L

/** Kell-e középre időpont az üzenet fölé (az [older] az előtte lévő üzenet). */
fun needsTimeHeader(older: Long?, createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    older == null || createdAt - older >= TIME_GAP_MS || dateOf(older, zone) != dateOf(createdAt, zone)

/** Egy küldő egymás utáni üzenetei közül az utolsó; ez mellé kerül a profilképe. */
fun endsRun(
    message: Message,
    newer: Message?,
    zone: ZoneId = ZoneId.systemDefault()
): Boolean = newer == null || newer.sender != message.sender ||
    needsTimeHeader(message.createdAt, newer.createdAt, zone)

/** Beleesik-e a percben megadott időpont a csendes időbe; az átnyúlhat éjfélen. */
fun isQuiet(now: Int, from: Int, to: Int): Boolean =
    if (from <= to) now >= from && now < to else now >= from || now < to

/**
 * Melyik üzenet alá kerüljön valakinek a feje: a legújabb alá, amit már látott.
 * A [messages] a legújabbal kezdődik. Ha az a saját üzenete, nem kell jelölni.
 */
fun readHeads(messages: List<Message>, readAt: Map<String, Long>, me: String): Map<String, List<String>> =
    readAt.filterKeys { it != me }
        .mapNotNull { (uid, at) ->
            val seen = messages.firstOrNull { it.createdAt <= at }
            if (seen == null || seen.sender == uid) null else seen.id to uid
        }
        .groupBy({ it.first }, { it.second })
