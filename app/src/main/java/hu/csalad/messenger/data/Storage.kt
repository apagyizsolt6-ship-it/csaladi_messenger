package hu.csalad.messenger.data

/** Ekkora darabokban fér el egy fájl az ingyenes adatbázisban. */
const val CHUNK_BYTES = 900 * 1024

/** Ennél nagyobb fájlt nem küldünk. */
const val MAX_FILE_BYTES = 10 * 1024 * 1024

/** Az ingyenes tárhely: 1 GiB. */
const val QUOTA_BYTES = 1024L * 1024 * 1024

/** Hány darabra kell vágni; a 0 azt jelenti, hogy egyben marad. */
fun chunkCount(size: Int): Int =
    if (size <= CHUNK_BYTES) 0 else (size + CHUNK_BYTES - 1) / CHUNK_BYTES

fun chunkId(messageId: String, index: Int) = "${messageId}_$index"

fun sizeLabel(bytes: Long): String = when {
    bytes < 1024L * 1024 -> "${maxOf(1L, bytes / 1024)} KB"
    bytes < QUOTA_BYTES -> "%.1f MB".format(java.util.Locale.ROOT, bytes / 1048576.0).replace('.', ',')
    else -> "%.2f GiB".format(java.util.Locale.ROOT, bytes.toDouble() / QUOTA_BYTES).replace('.', ',')
}

/** Becslés arra a tartalomra, amelynek a pontos méretét nem ismerjük. */
fun estimatedSize(kind: String, durationMs: Long): Long = when (kind) {
    Kind.IMAGE -> 220L * 1024
    Kind.AUDIO -> maxOf(8L * 1024, durationMs * 4)
    Kind.FILE -> 400L * 1024
    else -> 0L
}
