package hu.csalad.messenger.call

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.SetOptions
import hu.csalad.messenger.data.Repo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import org.webrtc.IceCandidate

data class CallDoc(
    val callId: String,
    val caller: String,
    val isVideo: Boolean,
    val state: String,
    val offer: String,
    val answer: String,
    val at: Long
) {
    /** Régi, beragadt hívás nem csenget. */
    fun isRinging(now: Long = System.currentTimeMillis()): Boolean =
        state == RINGING && now - at < 60_000

    companion object {
        const val RINGING = "ringing"
        const val ACCEPTED = "accepted"
        const val ENDED = "ended"
    }
}

/** A hívás adatai a hívott fél nevén: calls/{hívott}. A hang és a kép nem megy át itt. */
object Signaling {
    private fun doc(callee: String) =
        FirebaseFirestore.getInstance().collection("calls").document(callee)

    private fun DocumentSnapshot.toCall(): CallDoc? = if (!exists()) null else CallDoc(
        callId = getString("callId").orEmpty(),
        caller = getString("caller").orEmpty(),
        isVideo = getBoolean("video") == true,
        state = getString("state").orEmpty(),
        offer = getString("offer").orEmpty(),
        answer = getString("answer").orEmpty(),
        at = getTimestamp("at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: 0
    )

    fun listen(callee: String, onError: () -> Unit, onChange: (CallDoc?) -> Unit): ListenerRegistration =
        doc(callee).addSnapshotListener { value, error ->
            if (error != null) onError() else if (value != null) onChange(value.toCall())
        }

    /** A saját bejövő hívásaim; hiba után újrapróbálja. */
    fun incoming(me: String): Flow<CallDoc?> = callbackFlow {
        val registration = listen(me, onError = { close(IllegalStateException()) }) { trySend(it) }
        awaitClose { registration.remove() }
    }.retryWhen { _, attempt ->
        delay(minOf(60_000L, 5_000L * (attempt + 1)))
        true
    }

    fun offer(
        callee: String,
        callId: String,
        isVideo: Boolean,
        sdp: String,
        onDone: (Exception?) -> Unit
    ) {
        doc(callee).set(
            mapOf(
                "callId" to callId,
                "caller" to Repo.uid.orEmpty(),
                "video" to isVideo,
                "state" to CallDoc.RINGING,
                "offer" to sdp,
                "answer" to "",
                "at" to FieldValue.serverTimestamp()
            )
        ).addOnCompleteListener { onDone(it.exception) }
    }

    fun answer(callee: String, sdp: String) {
        doc(callee).update(
            mapOf(
                "answer" to sdp,
                "state" to CallDoc.ACCEPTED,
                "at" to FieldValue.serverTimestamp()
            )
        )
    }

    /** Életjel, hogy futó hívást ne írhasson felül egy harmadik hívó. */
    fun keepAlive(callee: String) {
        doc(callee).update("at", FieldValue.serverTimestamp())
    }

    fun end(callee: String) {
        doc(callee).set(
            mapOf("state" to CallDoc.ENDED, "at" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        )
    }

    fun addCandidate(callee: String, callId: String, candidate: IceCandidate) {
        doc(callee).collection("candidates").add(
            mapOf(
                "callId" to callId,
                "from" to Repo.uid.orEmpty(),
                "mid" to candidate.sdpMid,
                "index" to candidate.sdpMLineIndex,
                "sdp" to candidate.sdp
            )
        )
    }

    fun listenCandidates(
        callee: String,
        callId: String,
        onCandidate: (IceCandidate) -> Unit
    ): ListenerRegistration =
        doc(callee).collection("candidates").whereEqualTo("callId", callId)
            .addSnapshotListener { value, _ ->
                value?.documentChanges
                    ?.filter { it.type == DocumentChange.Type.ADDED }
                    ?.map { it.document }
                    ?.filter { it.getString("from") != Repo.uid }
                    ?.forEach {
                        onCandidate(
                            IceCandidate(
                                it.getString("mid").orEmpty(),
                                it.getLong("index")?.toInt() ?: 0,
                                it.getString("sdp").orEmpty()
                            )
                        )
                    }
            }

    /** A hívás végén a saját kapcsolati adatok törlődnek. */
    fun deleteOwnCandidates(callee: String) {
        doc(callee).collection("candidates").whereEqualTo("from", Repo.uid.orEmpty())
            .get()
            .addOnSuccessListener { snapshot -> snapshot.documents.forEach { it.reference.delete() } }
    }
}
