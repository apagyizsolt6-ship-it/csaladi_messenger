package hu.csalad.messenger.data

import java.security.MessageDigest

/** A küldött fájl nevéből kiszedi, ami útvonalként vagy vezérlőjelként bajt okozhatna. */
fun safeFileName(name: String): String {
    val cleaned = name.map { if (it == '/' || it == '\\' || it.isISOControl()) '_' else it }
        .joinToString("")
        .trim()
        .trimStart('.')
    return cleaned.takeLast(80).ifEmpty { "fajl" }
}

/** Csak (legfeljebb három) emoji van-e az üzenetben; ilyenkor nagyban jelenik meg. */
fun isOnlyEmoji(text: String): Boolean {
    var count = 0
    var joined = false
    val points = text.trim().codePoints().toArray()
    for (point in points) {
        when {
            point == 0x200D -> joined = true
            point == 0xFE0F || point in 0x1F3FB..0x1F3FF -> Unit
            point in 0x1F000..0x1FAFF || point in 0x2600..0x27BF || point == 0x2B50 -> {
                if (!joined) count++
                joined = false
            }
            else -> return false
        }
    }
    // A zászlók két betűjelből állnak
    val flags = points.count { it in 0x1F1E6..0x1F1FF }
    return count - flags / 2 in 1..3
}

fun pinHash(pin: String, salt: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest("$salt:$pin".toByteArray())
        .joinToString("") { "%02x".format(it) }
