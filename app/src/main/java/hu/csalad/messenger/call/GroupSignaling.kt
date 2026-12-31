package hu.csalad.messenger.call

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import hu.csalad.messenger.data.GroupPeer
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen

/** Kapcsolatfelvétel két résztvevő között. */
data class GroupSignal(val from: String, val fromId: String, val toId: String, val sdp: String)

/** A családi hívás adatai; a hang és a kép itt sem megy át. */
object GroupSignaling {
    private val room get() = FirebaseFirestore.getInstance().collection("room").document("csalad")
    private val peers get() = room.collection("peers")
    private val signals get() = room.collection("signals")

    private fun DocumentSnapshot.toPeer() = GroupPeer(
        uid = id,
        id = getString("id").orEmpty(),
        isVideo = getBoolean("video") == true,
        at = getTimestamp("at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: 0L
    )

    fun enter(uid: String, id: String, isVideo: Boolean, onError: (Exception) -> Unit) {
        peers.document(uid)
            .set(mapOf("id" to id, "video" to isVideo, "at" to FieldValue.serverTimestamp()))
            .addOnFailureListener(onError)
    }

    fun leave(uid: String, others: Collection<String>) {
        peers.document(uid).delete()
        others.forEach { signals.document("${uid}_$it").delete() }
    }

    fun send(from: String, to: String, fromId: String, toId: String, sdp: String) {
        signals.document("${from}_$to").set(
            mapOf(
                "from" to from, "to" to to, "fromId" to fromId, "toId" to toId,
                "sdp" to sdp, "at" to FieldValue.serverTimestamp()
            )
        )
    }

    fun listenPeers(onError: (Exception) -> Unit, onPeers: (List<GroupPeer>) -> Unit): ListenerRegistration =
        peers.addSnapshotListener { snapshot, error ->
            if (error != null) onError(error)
            else if (snapshot != null) onPeers(snapshot.documents.map { it.toPeer() })
        }

    fun listenSignals(me: String, onSignal: (GroupSignal) -> Unit): ListenerRegistration =
        signals.whereEqualTo("to", me).addSnapshotListener { snapshot, _ ->
            snapshot?.documents?.forEach {
                onSignal(
                    GroupSignal(
                        it.getString("from").orEmpty(), it.getString("fromId").orEmpty(),
                        it.getString("toId").orEmpty(), it.getString("sdp").orEmpty()
                    )
                )
            }
        }

    /** A háttérfigyelőnek; amíg a szabályok nincsenek közzétéve, ritkán próbálkozik újra. */
    fun peersFlow(): Flow<List<GroupPeer>> = callbackFlow {
        val listener = listenPeers(onError = { close(it) }) { trySend(it) }
        awaitClose { listener.remove() }
    }.retryWhen { _, _ ->
        delay(60_000)
        true
    }
}
