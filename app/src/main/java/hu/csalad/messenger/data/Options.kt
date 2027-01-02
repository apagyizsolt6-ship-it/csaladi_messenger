package hu.csalad.messenger.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Vibe(val label: String, val pattern: LongArray?) {
    DEFAULT("Alap", null),
    LONG("Két hosszú", longArrayOf(0, 600, 250, 600)),
    SHORT("Három rövid", longArrayOf(0, 120, 120, 120, 120, 120)),
    MIXED("Hosszú-rövid", longArrayOf(0, 600, 200, 120)),
    HEART("Szívdobbanás", longArrayOf(0, 100, 100, 100, 500, 100, 100, 100)),
    NONE("Nincs", longArrayOf(0))
}

enum class SettingsStyle(val label: String) {
    TILES("Csempék"), CARDS("Kártyák"), GLASS("Üveg"), MIXED("Kevert")
}

enum class KeyboardStyle(val label: String) {
    SYSTEM("A telefoné"), CLEAN("1 · Letisztult"), GALAXY("2 · Galaxis")
}

enum class KeySize(val label: String, val height: Int, val font: Int) {
    SMALL("Kicsi", 38, 16), NORMAL("Közepes", 44, 19), LARGE("Nagy", 52, 24)
}

enum class HomeStyle(val label: String) {
    CLASSIC("Eredeti"), GRADIENT("A · Színátmenet"), TILES("B · Csempék")
}

/** Gyorsválaszok, gépelés, csevegésenkénti szín és rezgés; csak ezen a telefonon érvényesek. */
object Options {
    var quickReplies by mutableStateOf(listOf("Hazaértem", "Indulok", "Szeretlek"))
        private set
    var enterSends by mutableStateOf(false)
        private set
    var bigEmoji by mutableStateOf(true)
        private set
    var capitalize by mutableStateOf(true)
        private set
    var sendTyping by mutableStateOf(true)
        private set
    /** A bejövő buborék színe (ARGB); a null az alapszín. */
    var theirColor by mutableStateOf<Long?>(null)
        private set
    var autoClean by mutableStateOf(false)
        private set
    var autoSave by mutableStateOf(false)
        private set
    var autoSaveSince = 0L
        private set
    var hdImages by mutableStateOf(false)
        private set
    var settingsStyle by mutableStateOf(SettingsStyle.TILES)
        private set
    var homeStyle by mutableStateOf(HomeStyle.CLASSIC)
        private set
    var keyboard by mutableStateOf(KeyboardStyle.SYSTEM)
        private set
    var keySize by mutableStateOf(KeySize.NORMAL)
        private set
    var keySound by mutableStateOf(false)
        private set
    var keyVibrate by mutableStateOf(true)
        private set
    var onlyCapitals by mutableStateOf(false)
        private set
    var recentEmojis by mutableStateOf(listOf("❤️", "😂", "🙂", "😘", "👍", "🙏", "😍", "🎉"))
        private set
    /** A saját szóajánláshoz: melyik szót hányszor küldted el. */
    var wordCounts by mutableStateOf(Keys.COMMON.associateWith { 1 })
        private set
    private val mutes = mutableStateMapOf<String, Long>()
    private val theirChatColors = mutableStateMapOf<String, Long>()
    private val chatColors = mutableStateMapOf<String, ColorChoice>()
    private val vibes = mutableStateMapOf<String, Vibe>()

    private fun prefs(context: Context) = context.getSharedPreferences("egyeb", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val prefs = prefs(context)
        prefs.getString("replies", null)?.let { saved ->
            quickReplies = saved.split("\n").filter { it.isNotBlank() }
        }
        enterSends = prefs.getBoolean("enter", false)
        bigEmoji = prefs.getBoolean("bigEmoji", true)
        capitalize = prefs.getBoolean("capital", true)
        sendTyping = prefs.getBoolean("typing", true)
        theirColor = prefs.getLong("theirs", 0L).takeIf { it != 0L }
        autoClean = prefs.getBoolean("autoClean", false)
        autoSave = prefs.getBoolean("autoSave", false)
        autoSaveSince = prefs.getLong("autoSaveSince", 0L)
        hdImages = prefs.getBoolean("hd", false)
        settingsStyle = SettingsStyle.entries
            .firstOrNull { it.name == prefs.getString("beallStilus", null) } ?: SettingsStyle.TILES
        homeStyle = HomeStyle.entries
            .firstOrNull { it.name == prefs.getString("kezdoStilus", null) } ?: HomeStyle.CLASSIC
        keyboard = KeyboardStyle.entries
            .firstOrNull { it.name == prefs.getString("bill", null) } ?: KeyboardStyle.SYSTEM
        keySize = KeySize.entries
            .firstOrNull { it.name == prefs.getString("billMeret", null) } ?: KeySize.NORMAL
        keySound = prefs.getBoolean("billHang", false)
        keyVibrate = prefs.getBoolean("billRezges", true)
        onlyCapitals = prefs.getBoolean("billNagy", false)
        prefs.getString("emojik", null)?.let { recentEmojis = it.split(" ").filter(String::isNotEmpty) }
        prefs.getString("szavak", null)?.let { saved ->
            val learned = saved.split("\n").mapNotNull { line ->
                val count = line.substringAfter(' ', "").toIntOrNull() ?: return@mapNotNull null
                line.substringBefore(' ') to count
            }
            wordCounts = Keys.COMMON.associateWith { 1 } + learned
        }
        for ((key, value) in prefs.all) {
            if (value is Long && key.startsWith("mute_")) mutes[key.removePrefix("mute_")] = value
            if (value is Long && key.startsWith("theirs_")) {
                theirChatColors[key.removePrefix("theirs_")] = value
            }
            if (value !is String) continue
            if (key.startsWith("color_")) {
                decode(value)?.let { chatColors[key.removePrefix("color_")] = it }
            } else if (key.startsWith("vibe_")) {
                Vibe.entries.firstOrNull { it.name == value }
                    ?.let { vibes[key.removePrefix("vibe_")] = it }
            }
        }
    }

    fun setQuickReplies(context: Context, replies: List<String>) {
        quickReplies = replies.map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.take(20)
        prefs(context).edit().putString("replies", quickReplies.joinToString("\n")).apply()
    }

    fun setAutoSave(context: Context, value: Boolean) {
        autoSave = value
        autoSaveSince = System.currentTimeMillis()
        prefs(context).edit().putBoolean("autoSave", value).putLong("autoSaveSince", autoSaveSince).apply()
    }

    fun setHdImages(context: Context, value: Boolean) {
        hdImages = value
        prefs(context).edit().putBoolean("hd", value).apply()
    }

    fun setEnterSends(context: Context, value: Boolean) {
        enterSends = value
        prefs(context).edit().putBoolean("enter", value).apply()
    }

    fun setBigEmoji(context: Context, value: Boolean) {
        bigEmoji = value
        prefs(context).edit().putBoolean("bigEmoji", value).apply()
    }

    fun setCapitalize(context: Context, value: Boolean) {
        capitalize = value
        prefs(context).edit().putBoolean("capital", value).apply()
    }

    fun setSendTyping(context: Context, value: Boolean) {
        sendTyping = value
        prefs(context).edit().putBoolean("typing", value).apply()
    }

    fun setKeyboard(context: Context, style: KeyboardStyle) {
        keyboard = style
        prefs(context).edit().putString("bill", style.name).apply()
    }

    fun setKeySize(context: Context, size: KeySize) {
        keySize = size
        prefs(context).edit().putString("billMeret", size.name).apply()
    }

    fun setKeySound(context: Context, value: Boolean) {
        keySound = value
        prefs(context).edit().putBoolean("billHang", value).apply()
    }

    fun setKeyVibrate(context: Context, value: Boolean) {
        keyVibrate = value
        prefs(context).edit().putBoolean("billRezges", value).apply()
    }

    fun setOnlyCapitals(context: Context, value: Boolean) {
        onlyCapitals = value
        prefs(context).edit().putBoolean("billNagy", value).apply()
    }

    fun usedEmoji(context: Context, emoji: String) {
        recentEmojis = (listOf(emoji) + (recentEmojis - emoji)).take(16)
        prefs(context).edit().putString("emojik", recentEmojis.joinToString(" ")).apply()
    }

    /** Az elküldött szöveg szavai csak ezen a telefonon maradnak. */
    fun learnWords(context: Context, text: String) {
        val words = Keys.words(text)
        if (words.isEmpty()) return
        val counts = wordCounts.toMutableMap()
        for (word in words) counts[word] = (counts[word] ?: 0) + 1
        wordCounts = counts.entries.sortedByDescending { it.value }.take(2000).associate { it.key to it.value }
        prefs(context).edit()
            .putString("szavak", wordCounts.entries.joinToString("\n") { "${it.key} ${it.value}" })
            .apply()
    }

    fun setSettingsStyle(context: Context, style: SettingsStyle) {
        settingsStyle = style
        prefs(context).edit().putString("beallStilus", style.name).apply()
    }

    fun setHomeStyle(context: Context, style: HomeStyle) {
        homeStyle = style
        prefs(context).edit().putString("kezdoStilus", style.name).apply()
    }

    fun isMuted(chatId: String, now: Long = System.currentTimeMillis()) = (mutes[chatId] ?: 0L) > now

    /** Eddig nem jön értesítés a csevegésről; a null feloldja. */
    fun setMute(context: Context, chatId: String, until: Long?) {
        if (until == null) {
            mutes.remove(chatId)
            prefs(context).edit().remove("mute_$chatId").apply()
        } else {
            mutes[chatId] = until
            prefs(context).edit().putLong("mute_$chatId", until).apply()
        }
    }

    fun theirs(chatId: String): Long? = (theirChatColors[chatId] ?: theirColor)?.takeIf { it != 0L }

    fun hasOwnTheirs(chatId: String) = chatId in theirChatColors

    /** A 0 a „nincs saját szín, hanem az alapfehér” jele egy csevegésnél. */
    fun setTheirs(context: Context, chatId: String?, color: Long?) {
        val editor = prefs(context).edit()
        if (chatId == null) {
            theirColor = color
            if (color == null) editor.remove("theirs") else editor.putLong("theirs", color)
        } else if (color == null) {
            theirChatColors.remove(chatId)
            editor.remove("theirs_$chatId")
        } else {
            theirChatColors[chatId] = color
            editor.putLong("theirs_$chatId", color)
        }
        editor.apply()
    }

    fun setAutoClean(context: Context, value: Boolean) {
        autoClean = value
        prefs(context).edit().putBoolean("autoClean", value).apply()
    }

    fun chatColor(chatId: String): ColorChoice? = chatColors[chatId]

    /** A null visszaállítja az alapszínt. */
    fun setChatColor(context: Context, chatId: String, color: ColorChoice?) {
        if (color == null) {
            chatColors.remove(chatId)
            prefs(context).edit().remove("color_$chatId").apply()
        } else {
            chatColors[chatId] = color
            val saved = listOf(color.hue, color.sat, color.lig, color.hue2 ?: -1f).joinToString(";")
            prefs(context).edit().putString("color_$chatId", saved).apply()
        }
    }

    private fun decode(value: String): ColorChoice? {
        val parts = value.split(';').mapNotNull { it.toFloatOrNull() }
        if (parts.size != 4) return null
        return ColorChoice("", parts[0], parts[1], parts[2], parts[3].takeIf { it >= 0f })
    }

    fun vibe(uid: String): Vibe = vibes[uid] ?: Vibe.DEFAULT

    fun setVibe(context: Context, uid: String, vibe: Vibe) {
        vibes[uid] = vibe
        prefs(context).edit().putString("vibe_$uid", vibe.name).apply()
    }
}
