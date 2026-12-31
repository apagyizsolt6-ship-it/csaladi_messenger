package hu.csalad.messenger.data

/** Az SOS üzenet eleje; a címzettek telefonja erre riaszt. */
const val SOS_PREFIX = "🆘 SOS"

/** A telefonkeresés üzenete; a címzett telefonja erre hangosan csenget. */
const val FIND_TEXT = "📢 Telefonkeresés: csörögj!"

/** A bökés: a másik telefonja röviden rezeg. */
const val NUDGE_TEXT = "👋 Bökés"
const val NUDGE_WINDOW_MS = 2 * 60_000L

fun isNudge(lastText: String, lastSender: String, lastAt: Long, me: String, now: Long): Boolean =
    lastText == NUDGE_TEXT && lastSender.isNotEmpty() && lastSender != me && now - lastAt < NUDGE_WINDOW_MS

/** Ennyi ideig riaszt még egy megkésve érkező jelzés. */
const val ALERT_WINDOW_MS = 5 * 60_000L

fun sosText(lat: Double?, lng: Double?): String =
    if (lat == null || lng == null) "$SOS_PREFIX – segítség kell! (A helyem most nem elérhető.)"
    else "$SOS_PREFIX – segítség kell! Itt vagyok: https://maps.google.com/?q=$lat,$lng"

/** Riasszon-e a csevegés utolsó üzenete. */
fun isAlert(lastText: String, lastSender: String, lastAt: Long, me: String, now: Long): Boolean =
    lastSender.isNotEmpty() && lastSender != me && now - lastAt < ALERT_WINDOW_MS &&
        (lastText.startsWith(SOS_PREFIX) || lastText == FIND_TEXT)
