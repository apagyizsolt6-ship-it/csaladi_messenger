package hu.csalad.messenger.data

/** A saját billentyűzet szövegkezelése; Androidtól független, hogy tesztelhető legyen. */
data class Typed(val text: String, val start: Int, val end: Int = start)

object Keys {
    val ROWS = listOf("1234567890", "qwertzuiop", "asdfghjklé", "íyxcvbnmáű", "öüóőú,.?!-")

    /** Hosszan nyomva választható jelek. */
    val ALTERNATIVES = mapOf(
        "a" to "á", "e" to "é", "i" to "í", "o" to "óöő", "u" to "úüű",
        "é" to "e", "á" to "a", "í" to "i",
        "ó" to "oöő", "ö" to "oóő", "ő" to "oóö", "ú" to "uüű", "ü" to "uúű", "ű" to "uúü",
        "." to ":;…", "," to ";\"'", "-" to "_()/", "?" to "@\"€", "!" to "#&%", "0" to "+=*"
    )

    private fun ordered(typed: Typed): Pair<Int, Int> {
        val a = typed.start.coerceIn(0, typed.text.length)
        val b = typed.end.coerceIn(0, typed.text.length)
        return minOf(a, b) to maxOf(a, b)
    }

    fun insert(typed: Typed, piece: String): Typed {
        val (from, to) = ordered(typed)
        return Typed(typed.text.substring(0, from) + piece + typed.text.substring(to), from + piece.length)
    }

    /** A szóköz; két szóköz egymás után pontot tesz a mondat végére. */
    fun space(typed: Typed, period: Boolean): Typed {
        val (from, to) = ordered(typed)
        val text = typed.text
        if (period && from == to && from >= 2 && text[from - 1] == ' ' && text[from - 2].isLetterOrDigit()) {
            return insert(Typed(text, from - 1, from), ". ")
        }
        return insert(typed, " ")
    }

    /** Az emojik több kódból állnak, ezeket egyben kell törölni. */
    private fun previous(text: String, at: Int): Int {
        if (at <= 0) return 0
        var i = text.offsetByCodePoints(at, -1)
        while (i > 0) {
            val here = text.codePointAt(i)
            val before = text.codePointBefore(i)
            val glued = here == 0xFE0F || here == 0x200D || here in 0x1F3FB..0x1F3FF || before == 0x200D
            val flag = here in 0x1F1E6..0x1F1FF && before in 0x1F1E6..0x1F1FF &&
                flagsBefore(text, i) % 2 == 1
            if (!glued && !flag) break
            i = text.offsetByCodePoints(i, -1)
        }
        return i
    }

    private fun flagsBefore(text: String, at: Int): Int {
        var i = at
        var count = 0
        while (i > 0 && text.codePointBefore(i) in 0x1F1E6..0x1F1FF) {
            i -= 2
            count++
        }
        return count
    }

    fun backspace(typed: Typed): Typed {
        val (from, to) = ordered(typed)
        val begin = if (from == to) previous(typed.text, from) else from
        return Typed(typed.text.removeRange(begin, to), begin)
    }

    fun deleteWord(typed: Typed): Typed {
        val (from, to) = ordered(typed)
        if (from != to) return backspace(typed)
        var i = from
        while (i > 0 && typed.text[i - 1].isWhitespace()) i--
        while (i > 0 && !typed.text[i - 1].isWhitespace()) i--
        return Typed(typed.text.removeRange(i, from), i)
    }

    /** A kurzor léptetése karakterenként (emojit nem vág ketté). */
    fun move(typed: Typed, steps: Int): Typed {
        var at = ordered(typed).second
        repeat(kotlin.math.abs(steps)) {
            at = if (steps < 0) previous(typed.text, at)
            else if (at < typed.text.length) typed.text.offsetByCodePoints(at, 1) else at
        }
        return Typed(typed.text, at)
    }

    /** Mondat elején járunk-e, ahol nagy kezdőbetű kell. */
    fun startsSentence(typed: Typed): Boolean {
        val before = typed.text.substring(0, ordered(typed).first)
        val trimmed = before.trimEnd()
        if (trimmed.isEmpty() || before.endsWith('\n')) return true
        return before.last().isWhitespace() && trimmed.last() in ".!?…"
    }

    private fun currentWord(typed: Typed): String {
        val before = typed.text.substring(0, ordered(typed).first)
        return before.takeLastWhile { it.isLetter() }
    }

    fun words(text: String): List<String> =
        text.split(Regex("[^\\p{L}]+")).filter { it.length in 2..24 }.map { it.lowercase() }

    /** Legfeljebb három kiegészítés a megkezdett szóhoz, a leggyakoribbak elöl. */
    fun suggest(typed: Typed, counts: Map<String, Int>): List<String> {
        val word = currentWord(typed)
        if (word.isEmpty()) return emptyList()
        val prefix = word.lowercase()
        val allCaps = word.length > 1 && word.all { it.isUpperCase() }
        return counts.entries
            .filter { it.key.length > prefix.length && it.key.startsWith(prefix) }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3)
            .map {
                when {
                    allCaps -> it.key.uppercase()
                    word.first().isUpperCase() -> it.key.replaceFirstChar { c -> c.uppercaseChar() }
                    else -> it.key
                }
            }
    }

    fun complete(typed: Typed, suggestion: String): Typed {
        val from = ordered(typed).first
        return insert(Typed(typed.text, from - currentWord(typed).length, from), "$suggestion ")
    }

    val COMMON = ("szia sziasztok hogy vagy vagyok itthon haza hazaértem indulok jövök megyek mindjárt " +
        "később most majd holnap ma reggel este délután igen nem oké rendben köszi köszönöm kérlek " +
        "szeretlek puszi hiányzol mikor hol hova miért mit hozz vegyél kenyér tejet bolt boltba " +
        "iskola iskolába munka munkába ebéd vacsora kész várj várlak hívj hívlak telefon üzenet " +
        "nagyon jól rossz szép jó éjt napot reggelt órakor perc fél óra múlva anya apa").split(" ")
}
