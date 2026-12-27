package hu.csalad.messenger.data

/** Bizonyos szavakra rövid animáció fut le a csevegésben. */
enum class Effect(val symbols: List<String>) {
    HEARTS(listOf("❤️", "💕", "💖")),
    CONFETTI(listOf("🎉", "🎊", "✨", "🎈")),
    SNOW(listOf("❄️", "❅", "🎄"))
}

private val SNOW_WORDS = listOf("boldog karacsony", "boldog uj ev", "kellemes unnep")
private val PARTY_WORDS = listOf(
    "boldog szulinap", "boldog szuletesnap", "boldog nevnap", "gratulalok", "isten eltessen", "🎉"
)
private val LOVE_WORDS = listOf("szeretlek", "❤", "😍", "🥰")

fun effectFor(text: String): Effect? {
    val key = searchKey(text)
    fun has(words: List<String>) = words.any { it in key }
    return when {
        has(SNOW_WORDS) -> Effect.SNOW
        has(PARTY_WORDS) -> Effect.CONFETTI
        has(LOVE_WORDS) -> Effect.HEARTS
        else -> null
    }
}

private const val INVITE = "csaladimessenger:"

/** A meghívó QR-kód tartalma. */
fun inviteContent(code: String): String = INVITE + code

/** Null, ha a beolvasott kód nem meghívó. */
fun inviteCode(content: String): String? =
    content.takeIf { it.startsWith(INVITE) }?.removePrefix(INVITE)?.let(::normalizeCode)?.takeIf { it.length == 12 }
