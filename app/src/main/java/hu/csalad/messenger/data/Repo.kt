package hu.csalad.messenger.data

import com.google.firebase.firestore.Source
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import java.util.Date
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

enum class Membership { UNKNOWN, NONE, MEMBER }

data class FamilyConfig(
    val owner: String,
    val code: String,
    /** A kezdőképernyő-ikon fejeinek családi alapsorrendje. */
    val iconOrder: List<String> = emptyList()
)

/** Minden Firebase-művelet itt van. A jogosultságokat a firestore.rules őrzi. */
object Repo {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()

    private val configDoc get() = db.document("config/family")
    private val membersCol get() = db.collection("members")
    private fun chatDoc(chatId: String) = db.collection("chats").document(chatId)
    private fun messagesCol(chatId: String) = chatDoc(chatId).collection("messages")
    private fun mediaDoc(chatId: String, messageId: String) =
        chatDoc(chatId).collection("media").document(messageId)

    /** Hamis, amíg nincs google-services.json a projektben. */
    fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    val uid: String? get() = auth.currentUser?.uid

    // ---- Fiók ----

    fun userFlow(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    suspend fun signUp(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).await()
    }

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email).await()
    }

    suspend fun signOut(context: Context) {
        // A kilépés bezárja a hívó képernyőt, ezért a törlés van előbb
        withContext(Dispatchers.IO) { mediaDir(context).deleteRecursively() }
        auth.signOut()
    }

    // ---- Család ----

    fun membershipFlow(uid: String): Flow<Membership> =
        membersCol.document(uid).live(MetadataChanges.INCLUDE).map { doc ->
            when {
                // A szerver időbélyege jelzi, hogy a tagságot már elfogadta; addig a
                // csatlakozó képernyő marad, hogy a hibaüzenet látszódjon
                doc.getTimestamp("joinedAt") != null -> Membership.MEMBER
                !doc.exists() && doc.metadata.isFromCache -> Membership.UNKNOWN
                else -> Membership.NONE
            }
        }.distinctUntilChanged()

    fun membersFlow(): Flow<List<Member>> =
        combine(membersCol.live(), Nicknames.all) { snapshot, nicknames ->
            val me = uid
            snapshot.documents
                .map {
                    val real = it.getString("name").orEmpty()
                    val shown = if (it.id == me) real else nicknames[it.id] ?: real
                    Member(it.id, shown, it.getBlob("photo")?.toBytes(), real)
                }
                .sortedBy { it.realName.lowercase() }
        }

    suspend fun memberList(): List<Member> = membersCol.get().await().documents.map {
        Member(it.id, it.getString("name").orEmpty())
    }

    fun configFlow(): Flow<FamilyConfig?> = configDoc.live().map { doc ->
        if (!doc.exists()) null
        else FamilyConfig(
            doc.getString("owner").orEmpty(),
            doc.getString("code").orEmpty(),
            (doc.get("iconOrder") as? List<*>)?.filterIsInstance<String>().orEmpty()
        )
    }

    /** Csak a család létrehozója írhatja. */
    suspend fun setIconOrder(order: List<String>) {
        configDoc.update("iconOrder", order.take(20)).await()
    }

    /** Csak egyszer sikerülhet: a szabályok nem engednek második családot. */
    suspend fun createFamily(name: String) {
        val me = requireUid()
        val code = newInviteCode()
        db.runBatch { batch ->
            batch.set(configDoc, mapOf("owner" to me, "code" to code))
            batch.set(membersCol.document(me), memberData(name, code))
        }.await()
    }

    suspend fun joinFamily(name: String, code: String) {
        membersCol.document(requireUid()).set(memberData(name, normalizeCode(code))).await()
    }

    suspend fun rename(name: String) {
        membersCol.document(requireUid()).update("name", name).await()
    }

    /** A null törli a profilképet. */
    suspend fun setPhoto(jpeg: ByteArray?) {
        val value: Any = jpeg?.let { Blob.fromBytes(it) } ?: FieldValue.delete()
        membersCol.document(requireUid()).update("photo", value).await()
    }

    // ---- Elérhetőség és gépelés ----

    fun setOnline(online: Boolean) {
        val me = uid ?: return
        db.collection("presence").document(me)
            .set(mapOf("online" to online, "lastSeen" to FieldValue.serverTimestamp()))
    }

    fun presenceFlow(uid: String): Flow<Presence?> =
        db.collection("presence").document(uid).live().map { doc ->
            if (!doc.exists()) null
            else Presence(
                doc.getBoolean("online") == true,
                doc.getTimestamp("lastSeen", ServerTimestampBehavior.ESTIMATE).toMillis()
            )
        }

    /** Minden családtag elérhetősége, a lista zöld pöttyeihez. */
    fun allPresenceFlow(): Flow<Map<String, Presence>> =
        db.collection("presence").live().map { snapshot ->
            snapshot.documents.associate {
                it.id to Presence(
                    it.getBoolean("online") == true,
                    it.getTimestamp("lastSeen", ServerTimestampBehavior.ESTIMATE).toMillis()
                )
            }
        }

    /** A kitűzött üzenetek azonosítói, a legutóbb kitűzött elöl. */
    fun pinsFlow(chatId: String): Flow<List<String>> =
        chatDoc(chatId).collection("pins").live().map { snapshot ->
            snapshot.documents
                .sortedByDescending {
                    it.getTimestamp("at", ServerTimestampBehavior.ESTIMATE).toMillis()
                }
                .map { it.id }
        }

    fun setPinned(chatId: String, messageId: String, pinned: Boolean, onError: (String) -> Unit) {
        val me = uid ?: return
        val doc = chatDoc(chatId).collection("pins").document(messageId)
        val task = if (pinned) {
            doc.set(mapOf("by" to me, "at" to FieldValue.serverTimestamp()))
        } else {
            doc.delete()
        }
        task.addOnFailureListener { onError(describe(it)) }
    }

    fun setTyping(chatId: String, typing: Boolean) {
        val me = uid ?: return
        val doc = chatDoc(chatId).collection("typing").document(me)
        if (typing) doc.set(mapOf("at" to FieldValue.serverTimestamp())) else doc.delete()
    }

    /** Ki mikor jelzett utoljára gépelést. */
    fun typingFlow(chatId: String): Flow<Map<String, Long>> =
        chatDoc(chatId).collection("typing").live().map { snapshot ->
            snapshot.documents.associate {
                it.id to it.getTimestamp("at", ServerTimestampBehavior.ESTIMATE).toMillis()
            }
        }

    /** A kód is cserélődik, különben a kizárt tag a régivel visszaléphetne. */
    suspend fun removeMember(uid: String) {
        db.runBatch { batch ->
            batch.delete(membersCol.document(uid))
            batch.update(configDoc, "code", newInviteCode())
        }.await()
    }

    private fun memberData(name: String, code: String) = mapOf(
        "name" to name,
        "code" to code,
        "joinedAt" to FieldValue.serverTimestamp()
    )

    // ---- Csevegések ----

    fun chatFlow(chatId: String): Flow<Chat> =
        chatDoc(chatId).live().map { it.toChat() }

    /** A családi csevegés és az összes saját kettes csevegés. */
    fun chatsFlow(uid: String): Flow<List<Chat>> = combine(
        chatFlow(FAMILY_CHAT),
        db.collection("chats").whereArrayContains("members", uid).live()
    ) { family, direct ->
        listOf(family) + direct.documents.map { it.toChat() }
    }

    suspend fun fetchChats(uid: String): List<Chat> {
        val family = chatDoc(FAMILY_CHAT).get().await().toChat()
        val direct = db.collection("chats").whereArrayContains("members", uid).get().await()
        return listOf(family) + direct.documents.map { it.toChat() }
    }

    fun messagesFlow(chatId: String, limit: Int): Flow<List<Message>> =
        messagesCol(chatId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .live(MetadataChanges.INCLUDE)
            .map { snapshot -> snapshot.documents.map { it.toMessage() } }

    /** Az utolsó olvasás óta érkezettek (legfeljebb 100), az olvasatlanok számolásához. */
    fun newMessagesFlow(chatId: String, since: Long): Flow<List<Message>> =
        messagesCol(chatId)
            .whereGreaterThan("createdAt", Timestamp(Date(since)))
            .orderBy("createdAt")
            .limit(100)
            .live()
            .map { snapshot -> snapshot.documents.map { it.toMessage() } }

    suspend fun fetchMessage(chatId: String, messageId: String): Message? {
        val doc = messagesCol(chatId).document(messageId).get().await()
        return if (doc.exists()) doc.toMessage() else null
    }

    /** Kereséshez: a legutóbbi üzenetek egyszeri lekérése. */
    suspend fun recentMessages(chatId: String, limit: Int): List<Message> =
        messagesCol(chatId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get().await()
            .documents.map { it.toMessage() }

    /** Az adott időpont utáni első üzenet azonosítója. */
    suspend fun firstMessageSince(chatId: String, millis: Long): String? =
        messagesCol(chatId)
            .whereGreaterThanOrEqualTo("createdAt", Timestamp(Date(millis)))
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(1)
            .get().await()
            .documents.firstOrNull()?.id

    fun editMessage(
        chatId: String,
        messageId: String,
        text: String,
        isLast: Boolean,
        onError: (String) -> Unit
    ) {
        db.runBatch { batch ->
            batch.update(
                messagesCol(chatId).document(messageId),
                mapOf("text" to text, "editedAt" to FieldValue.serverTimestamp())
            )
            if (isLast) {
                batch.update(chatDoc(chatId), "lastText", previewText(Kind.TEXT, text))
            }
        }.addOnFailureListener { onError(describe(it)) }
    }

    /** Hány üzenet jött a csevegésbe a megadott időpont óta. */
    suspend fun countSince(chatId: String, since: Long): Int =
        messagesCol(chatId)
            .whereGreaterThan("createdAt", Timestamp(Date(since)))
            .count()
            .get(AggregateSource.SERVER)
            .await()
            .count.toInt()

    fun markRead(chatId: String) {
        val me = uid ?: return
        chatDoc(chatId).update(FieldPath.of("readAt", me), FieldValue.serverTimestamp())
    }

    fun sendText(
        chatId: String,
        text: String,
        replyTo: String? = null,
        onError: (String) -> Unit
    ) = send(
        chatId, Kind.TEXT, text,
        if (replyTo == null) emptyMap() else mapOf("replyTo" to replyTo),
        onError = onError
    )

    /** Névre szóló üzenet a közös csevegésbe. */
    fun sendRequest(text: String, replyTo: String?, request: Request, onError: (String) -> Unit) = send(
        FAMILY_CHAT, Kind.TEXT, text,
        buildMap {
            if (replyTo != null) put("replyTo", replyTo)
            put("to", request.to)
            put("urgent", request.urgent)
            put("due", request.due)
            put("ask", request.ask)
            put("remind", request.remind)
        },
        onError = onError
    )

    /** A saját válaszod egy neked szóló üzenetre. */
    fun answer(messageId: String, state: String) {
        val me = uid ?: return
        messagesCol(FAMILY_CHAT).document(messageId).update(
            FieldPath.of("answers", me),
            mapOf("s" to state, "at" to System.currentTimeMillis())
        )
    }

    fun sendLocation(chatId: String, lat: Double, lng: Double, onError: (String) -> Unit) =
        send(chatId, Kind.LOCATION, "", mapOf("lat" to lat, "lng" to lng), onError = onError)

    /** Élő helyzet: az üzenet azonosítóját adja vissza, hogy frissíteni lehessen. */
    fun sendLiveLocation(
        chatId: String,
        lat: Double,
        lng: Double,
        until: Long,
        onError: (String) -> Unit
    ): String {
        val id = messagesCol(chatId).document().id
        send(
            chatId, Kind.LOCATION, "", mapOf("lat" to lat, "lng" to lng, "until" to until),
            messageId = id, onError = onError
        )
        return id
    }

    fun moveLiveLocation(chatId: String, messageId: String, lat: Double, lng: Double) {
        messagesCol(chatId).document(messageId).update("lat", lat, "lng", lng)
    }

    /** Leállítás: a lejárat mostantól számít. */
    fun endLiveLocation(chatId: String, messageId: String) {
        messagesCol(chatId).document(messageId).update("until", System.currentTimeMillis())
    }

    suspend fun sendMedia(
        context: Context,
        chatId: String,
        kind: String,
        bytes: ByteArray,
        durationMs: Long,
        onError: (String) -> Unit,
        text: String = ""
    ) {
        val id = messagesCol(chatId).document().id
        withContext(Dispatchers.IO) { mediaFile(context, id).writeBytes(bytes) }
        // A méretet csak a fájloknál küldjük, a kép és a hang a régi szabályokkal is megy
        val extra: Map<String, Any> =
            if (kind == Kind.FILE) mapOf("durationMs" to durationMs, "size" to bytes.size.toLong())
            else mapOf("durationMs" to durationMs)
        if (chunkCount(bytes.size) == 0) {
            send(chatId, kind, text, extra, bytes, id, onError)
        } else {
            sendChunks(chatId, kind, text, extra, bytes, id, {}, onError)
        }
    }

    /**
     * Nagy fájl: előbb a darabok mennek fel egyenként, utána az üzenet. Ehhez net kell.
     * Ha valami nem sikerül, a már feltöltött darabokat eltakarítja.
     */
    suspend fun sendLargeFile(
        context: Context,
        chatId: String,
        name: String,
        bytes: ByteArray,
        onProgress: (Int) -> Unit,
        onError: (String) -> Unit
    ) {
        val id = messagesCol(chatId).document().id
        withContext(Dispatchers.IO) { mediaFile(context, id).writeBytes(bytes) }
        sendChunks(
            chatId, Kind.FILE, name, mapOf("size" to bytes.size.toLong()), bytes, id,
            onProgress, onError
        )
    }

    private suspend fun sendChunks(
        chatId: String,
        kind: String,
        text: String,
        extra: Map<String, Any>,
        bytes: ByteArray,
        id: String,
        onProgress: (Int) -> Unit,
        onError: (String) -> Unit
    ) {
        val me = uid ?: return
        val parts = chunkCount(bytes.size)
        val sent = mutableListOf<DocumentReference>()
        fun cleanUp() = sent.forEach { it.delete() }
        try {
            for (index in 0 until parts) {
                val from = index * CHUNK_BYTES
                val piece = bytes.copyOfRange(from, minOf(bytes.size, from + CHUNK_BYTES))
                val doc = mediaDoc(chatId, chunkId(id, index))
                sent += doc
                withTimeout(90_000) {
                    doc.set(mapOf("owner" to me, "data" to Blob.fromBytes(piece))).await()
                }
                onProgress((index + 1) * 100 / parts)
            }
        } catch (e: TimeoutCancellationException) {
            cleanUp()
            throw IOException("Nem sikerült feltölteni, ellenőrizd az internetet.")
        } catch (e: Exception) {
            cleanUp()
            throw e
        }
        send(chatId, kind, text, extra + ("parts" to parts), null, id) {
            cleanUp()
            onError(it)
        }
    }

    /**
     * Nem várja meg a szervert: net nélkül a Firestore sorba teszi, és később elküldi.
     */
    private fun send(
        chatId: String,
        kind: String,
        text: String,
        extra: Map<String, Any> = emptyMap(),
        media: ByteArray? = null,
        messageId: String = messagesCol(chatId).document().id,
        onError: (String) -> Unit
    ) {
        val me = uid ?: return
        val now = FieldValue.serverTimestamp()
        db.runBatch { batch ->
            if (media != null) {
                batch.set(
                    mediaDoc(chatId, messageId),
                    mapOf("owner" to me, "data" to Blob.fromBytes(media))
                )
            }
            batch.set(
                messagesCol(chatId).document(messageId),
                mapOf(
                    "sender" to me,
                    "kind" to kind,
                    "text" to text,
                    "createdAt" to now,
                    "reactions" to emptyMap<String, String>()
                ) + extra
            )
            batch.set(
                chatDoc(chatId),
                mapOf(
                    "members" to if (chatId == FAMILY_CHAT) emptyList<String>() else chatId.split('_'),
                    "lastText" to previewText(kind, text),
                    "lastSender" to me,
                    "lastAt" to now,
                    "readAt" to mapOf(me to now)
                ) + (extra["to"]?.let { mapOf("lastTo" to it, "lastToAt" to now) } ?: emptyMap()),
                SetOptions.merge()
            )
        }.addOnFailureListener { onError(describe(it)) }
    }

    /** Jelzi a küldőnek, hogy meghallgattad. */
    fun markHeard(chatId: String, messageId: String) {
        val me = uid ?: return
        messagesCol(chatId).document(messageId).update(FieldPath.of("heard", me), true)
    }

    /** A null leveszi a reakciót. */
    fun react(chatId: String, messageId: String, emoji: String?) {
        val me = uid ?: return
        messagesCol(chatId).document(messageId)
            .update(FieldPath.of("reactions", me), emoji ?: FieldValue.delete())
    }

    /**
     * A családi kör minden üzenetének és csatolmányának végleges törlése; csak a család
     * létrehozójának engedik a szabályok. A törölt üzenetek számát adja vissza.
     */
    suspend fun clearFamilyChat(context: Context): Int {
        var total = 0
        while (true) {
            val page = messagesCol(FAMILY_CHAT).limit(100).get(Source.SERVER).await()
            if (page.isEmpty) break
            var batch = db.batch()
            var count = 0
            suspend fun commit() {
                if (count == 0) return
                withTimeout(60_000) { batch.commit().await() }
                batch = db.batch()
                count = 0
            }
            for (document in page.documents) {
                val message = document.toMessage()
                if (message.kind == Kind.IMAGE || message.kind == Kind.AUDIO || message.kind == Kind.FILE) {
                    val ids = if (message.parts == 0) listOf(message.id)
                    else (0 until message.parts).map { chunkId(message.id, it) }
                    ids.forEach {
                        batch.delete(mediaDoc(FAMILY_CHAT, it))
                        count++
                    }
                    mediaFile(context, message.id).delete()
                }
                batch.delete(document.reference)
                count++
                if (count >= 60) commit()
            }
            commit()
            total += page.size()
        }
        val pins = chatDoc(FAMILY_CHAT).collection("pins").get(Source.SERVER).await()
        pins.documents.forEach { it.reference.delete().await() }
        if (total > 0) chatDoc(FAMILY_CHAT).update("lastText", CLEARED_TEXT).await()
        return total
    }

    fun deleteMessage(
        context: Context,
        chatId: String,
        message: Message,
        isLast: Boolean,
        onError: (String) -> Unit
    ) {
        db.runBatch { batch ->
            batch.update(
                messagesCol(chatId).document(message.id),
                mapOf(
                    "kind" to Kind.DELETED,
                    "text" to "",
                    "reactions" to emptyMap<String, String>(),
                    "lat" to FieldValue.delete(),
                    "lng" to FieldValue.delete(),
                    "durationMs" to FieldValue.delete()
                ) + listOfNotNull(
                    ("size" to FieldValue.delete()).takeIf { message.size > 0 },
                    ("parts" to FieldValue.delete()).takeIf { message.parts > 0 },
                    ("heard" to FieldValue.delete()).takeIf { message.heard.isNotEmpty() },
                    ("until" to FieldValue.delete()).takeIf { message.until > 0 }
                )
            )
            if (message.kind == Kind.IMAGE || message.kind == Kind.AUDIO ||
                message.kind == Kind.FILE) {
                if (message.parts == 0) batch.delete(mediaDoc(chatId, message.id))
                repeat(message.parts) { batch.delete(mediaDoc(chatId, chunkId(message.id, it))) }
            }
            if (isLast) {
                batch.update(chatDoc(chatId), "lastText", previewText(Kind.DELETED, ""))
            }
        }.addOnFailureListener { onError(describe(it)) }
        mediaFile(context, message.id).delete()
    }

    // ---- Kép és hang ----

    private fun mediaDir(context: Context) = File(context.filesDir, "media")

    private fun mediaFile(context: Context, messageId: String) =
        File(mediaDir(context).apply { mkdirs() }, messageId)

    /** A telefonon már meglévő példány mérete, ha van. */
    fun cachedSize(context: Context, messageId: String): Long =
        File(mediaDir(context), messageId).length()

    /** Egyszer tölti le, utána a telefonról olvassa. A nagy fájl [parts] darabból áll. */
    suspend fun loadMedia(
        context: Context,
        chatId: String,
        messageId: String,
        parts: Int = 0
    ): File = withContext(Dispatchers.IO) {
        val file = mediaFile(context, messageId)
        if (!file.exists()) {
            val ids = if (parts == 0) listOf(messageId)
            else (0 until parts).map { chunkId(messageId, it) }
            val part = File(file.path + ".part")
            part.outputStream().use { output ->
                for (id in ids) {
                    val bytes = mediaDoc(chatId, id).get().await().getBlob("data")?.toBytes()
                        ?: throw IOException("A fájl nem található.")
                    output.write(bytes)
                }
            }
            part.renameTo(file)
        }
        file
    }

    /** A csevegés összes képe, hangja és fájlja. */
    suspend fun mediaMessages(chatId: String): List<Message> =
        messagesCol(chatId)
            .whereIn("kind", listOf(Kind.IMAGE, Kind.AUDIO, Kind.FILE))
            .get().await()
            .documents.map { it.toMessage() }

    /** A megadott időpont óta küldött üzenetek, a legrégebbivel kezdve. */
    suspend fun messagesSince(chatId: String, since: Long): List<Message> =
        messagesCol(chatId)
            .whereGreaterThan("createdAt", Timestamp(Date(since)))
            .orderBy("createdAt")
            .get().await()
            .documents.map { it.toMessage() }

    // ---- Segédek ----

    private fun requireUid() = uid ?: throw IOException("Nem vagy bejelentkezve.")

    private fun DocumentSnapshot.toChat(): Chat {
        @Suppress("UNCHECKED_CAST")
        val read = get("readAt", ServerTimestampBehavior.ESTIMATE) as? Map<String, Any?>
        return Chat(
            id = id,
            members = (get("members") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            lastText = getString("lastText").orEmpty(),
            lastSender = getString("lastSender").orEmpty(),
            lastTo = (get("lastTo") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            lastToAt = getTimestamp("lastToAt", ServerTimestampBehavior.ESTIMATE).toMillis(),
            lastAt = getTimestamp("lastAt", ServerTimestampBehavior.ESTIMATE).toMillis(),
            readAt = read.orEmpty().mapValues { (_, value) -> (value as? Timestamp).toMillis() }
        )
    }

    private fun DocumentSnapshot.toMessage(): Message {
        val reactionMap = (get("reactions") as? Map<*, *>).orEmpty()
        return Message(
            id = id,
            sender = getString("sender").orEmpty(),
            kind = getString("kind").orEmpty(),
            text = getString("text").orEmpty(),
            lat = getDouble("lat"),
            lng = getDouble("lng"),
            durationMs = getLong("durationMs") ?: 0,
            createdAt = getTimestamp("createdAt", ServerTimestampBehavior.ESTIMATE).toMillis(),
            reactions = reactionMap.entries.associate { "${it.key}" to "${it.value}" },
            isPending = metadata.hasPendingWrites(),
            replyTo = getString("replyTo"),
            isEdited = contains("editedAt"),
            size = getLong("size") ?: 0,
            parts = (getLong("parts") ?: 0).toInt(),
            heard = (get("heard") as? Map<*, *>).orEmpty().keys.map { "$it" }.toSet(),
            until = getLong("until") ?: 0,
            request = toRequest()
        )
    }

    private fun DocumentSnapshot.toRequest(): Request? {
        val to = (get("to") as? List<*>)?.filterIsInstance<String>().orEmpty()
        if (to.isEmpty()) return null
        val answers = (get("answers") as? Map<*, *>).orEmpty().entries.mapNotNull { (key, value) ->
            val map = value as? Map<*, *> ?: return@mapNotNull null
            "$key" to Reply("${map["s"]}", (map["at"] as? Number)?.toLong() ?: 0)
        }.toMap()
        return Request(
            to = to,
            urgent = getBoolean("urgent") == true,
            due = getLong("due") ?: 0,
            ask = getString("ask").orEmpty(),
            remind = (getLong("remind") ?: 0).toInt(),
            answers = answers
        )
    }

    private fun Timestamp?.toMillis(): Long =
        if (this == null) 0 else seconds * 1000 + nanoseconds / 1_000_000

    private fun DocumentReference.live(
        changes: MetadataChanges = MetadataChanges.EXCLUDE
    ): Flow<DocumentSnapshot> = callbackFlow {
        val registration = addSnapshotListener(changes) { value, error ->
            if (error != null) close(error) else if (value != null) trySend(value)
        }
        awaitClose { registration.remove() }
    }.conflate().retrying()

    private fun Query.live(
        changes: MetadataChanges = MetadataChanges.EXCLUDE
    ): Flow<QuerySnapshot> = callbackFlow {
        val registration = addSnapshotListener(changes) { value, error ->
            if (error != null) close(error) else if (value != null) trySend(value)
        }
        awaitClose { registration.remove() }
    }.conflate().retrying()

    /** Hiba után a figyelő leáll, ezért egyre ritkábban újraindítjuk. */
    private fun <T> Flow<T>.retrying(): Flow<T> = retryWhen { _, attempt ->
        delay(minOf(60_000L, 3_000L * (attempt + 1)))
        true
    }

    fun describe(error: Throwable): String = when (error) {
        is FirebaseNetworkException -> "Nincs internetkapcsolat."
        is FirebaseTooManyRequestsException -> "Túl sok próbálkozás, várj néhány percet."
        is FirebaseAuthWeakPasswordException -> "A jelszó legalább 6 karakter legyen."
        is FirebaseAuthUserCollisionException -> "Ezzel az e-mail-címmel már van fiók. Lépj be vele."
        is FirebaseAuthInvalidUserException -> "Nincs ilyen fiók."
        is FirebaseAuthInvalidCredentialsException -> "Hibás e-mail-cím vagy jelszó."
        is FirebaseFirestoreException -> when (error.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Nincs jogosultság. Közzé vannak téve a legújabb Firebase-szabályok?"
            FirebaseFirestoreException.Code.UNAVAILABLE -> "Nincs internetkapcsolat."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Elfogyott a napi ingyenes keret, holnap újra megy."
            else -> error.message ?: "Ismeretlen hiba."
        }
        else -> error.message ?: "Ismeretlen hiba."
    }

    fun isPermissionDenied(error: Throwable): Boolean =
        error is FirebaseFirestoreException &&
            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
}
