package hu.csalad.messenger.data

/** Egy formázott szakasz: [start, end) a jelek nélküli szövegben. A [mark] '*', '_' vagy '~'. */
data class Span(val start: Int, val end: Int, val mark: Char)

data class Styled(val text: String, val spans: List<Span>)

// A jel szó elején nyit és szó végén zár, így a 2*3*4 és a fájl_neve.pdf változatlan marad
private val MARKED = Regex("(?<![\\p{L}\\p{N}*_~])([*_~])(?=\\S)([^\\n]*?\\S)\\1(?![\\p{L}\\p{N}])")
private val ADDRESS = Regex("(https?://|www\\.)\\S+")

/** *félkövér*, _dőlt_, ~áthúzott~; a webcímekben lévő jelekhez nem nyúl. */
fun parseFormat(source: String): Styled {
    var text = source
    val spans = mutableListOf<Span>()
    while (true) {
        val addresses = ADDRESS.findAll(text).map { it.range }.toList()
        val match = MARKED.findAll(text).firstOrNull { found ->
            addresses.none { found.range.first in it || found.range.last in it }
        } ?: break
        val open = match.range.first
        val close = match.range.last
        // A két jel kiesik, a már meglévő szakaszok ennyivel csúsznak
        fun moved(position: Int) = when {
            position > close -> position - 2
            position > open -> position - 1
            else -> position
        }
        for (i in spans.indices) {
            spans[i] = spans[i].copy(start = moved(spans[i].start), end = moved(spans[i].end))
        }
        spans += Span(open, close - 1, text[open])
        text = text.removeRange(close, close + 1).removeRange(open, open + 1)
    }
    return Styled(text, spans)
}
