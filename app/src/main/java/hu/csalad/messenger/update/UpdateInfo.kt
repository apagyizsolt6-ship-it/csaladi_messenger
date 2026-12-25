package hu.csalad.messenger.update

/** A kiadáshoz csatolt `update.txt`: kulcs=érték sorok, üres sor, majd az újdonságok. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val sha256: String,
    val notes: String
) {
    companion object {
        private val versionPattern = Regex("""\d+\.\d+\.\d+""")
        private val sha256Pattern = Regex("[0-9a-f]{64}")

        /** Hiányos vagy sérült leírónál null. */
        fun parse(text: String): UpdateInfo? {
            val normalized = text.replace("\r\n", "\n")
            val values = normalized.substringBefore("\n\n").lines().associate {
                it.substringBefore('=').trim() to it.substringAfter('=', "").trim()
            }
            return UpdateInfo(
                versionCode = values["versionCode"]?.toIntOrNull() ?: return null,
                versionName = values["versionName"]?.takeIf(versionPattern::matches) ?: return null,
                sha256 = values["sha256"]?.lowercase()?.takeIf(sha256Pattern::matches) ?: return null,
                notes = normalized.substringAfter("\n\n", "").trim()
            )
        }
    }
}
