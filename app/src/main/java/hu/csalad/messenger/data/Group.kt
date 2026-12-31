package hu.csalad.messenger.data

/** Aki éppen a családi hívásban van. */
data class GroupPeer(val uid: String, val id: String, val isVideo: Boolean, val at: Long)

/** Ennyivel a legutóbbi életjel után még a hívásban lévőnek számít. */
const val GROUP_STALE_MS = 2 * 60_000L
const val GROUP_MAX = 4

fun activePeers(peers: List<GroupPeer>, me: String, now: Long): List<GroupPeer> =
    peers.filter { it.uid != me && now - it.at < GROUP_STALE_MS }

/** Két résztvevő közül mindig ugyanaz kezdeményezi a kapcsolatot. */
fun isOfferer(me: String, peer: String): Boolean = me < peer

fun groupRecord(isVideo: Boolean): String =
    if (isVideo) "📹 Családi videóhívás indult" else "📞 Családi hívás indult"
