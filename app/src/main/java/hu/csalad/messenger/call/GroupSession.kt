package hu.csalad.messenger.call

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.ListenerRegistration
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.GROUP_MAX
import hu.csalad.messenger.data.GroupPeer
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.activePeers
import hu.csalad.messenger.data.groupRecord
import hu.csalad.messenger.data.isOfferer
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import java.util.UUID

/** Egy másik résztvevő a képernyőn. */
data class GroupTile(val isConnected: Boolean = false, val video: VideoTrack? = null)

/**
 * Családi hívás: minden telefon minden másikkal közvetlenül kapcsolódik.
 * Minden művelet a saját szálán fut.
 */
class GroupSession(private val context: Context, val isVideo: Boolean) {
    var isOver by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    var isMuted by mutableStateOf(false)
        private set
    var isSpeaker by mutableStateOf(true)
        private set
    var isCameraOn by mutableStateOf(isVideo)
        private set
    var localVideo by mutableStateOf<VideoTrack?>(null)
        private set
    val others = mutableStateMapOf<String, GroupTile>()
    val egl: EglBase = EglBase.create()

    private class Link(val peerId: String) {
        var connection: PeerConnection? = null
        var isSent = false
        var isAnswered = false
    }

    private val me = Repo.uid.orEmpty()
    private val myId = UUID.randomUUID().toString()
    private val audio = context.getSystemService(AudioManager::class.java)
    private var factory: PeerConnectionFactory? = null
    private var audioTrack: AudioTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var helper: SurfaceTextureHelper? = null
    private var peerListener: ListenerRegistration? = null
    private var signalListener: ListenerRegistration? = null
    private val links = mutableMapOf<String, Link>()
    /** Ajánlat, amely előbb jött, mint hogy a küldőjét látnánk. */
    private val early = mutableMapOf<String, GroupSignal>()
    private var isAnnounced = false

    private val heartbeat = object : Runnable {
        override fun run() {
            if (isOver) return
            GroupSignaling.enter(me, myId, isVideo) {}
            worker.postDelayed(this, 30_000)
        }
    }

    fun start() {
        worker.post {
            if (isOver) return@post
            try {
                prepare()
            } catch (e: Exception) {
                finish("A hívás nem indítható ezen a telefonon.")
                return@post
            }
            GroupSignaling.enter(me, myId, isVideo) { error ->
                worker.post {
                    finish(
                        if (Repo.isPermissionDenied(error)) {
                            "A Firebase elutasította. Előbb tedd közzé az új szabályokat."
                        } else {
                            Repo.describe(error)
                        }
                    )
                }
            }
            worker.postDelayed(heartbeat, 30_000)
            signalListener = GroupSignaling.listenSignals(me) { worker.post { onSignal(it) } }
            peerListener = GroupSignaling.listenPeers(onError = {}) { worker.post { onPeers(it) } }
        }
    }

    private fun prepare() {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        val made = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        factory = made
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        applySpeaker()
        audioTrack = made.createAudioTrack("hang", made.createAudioSource(MediaConstraints()))
        if (isVideo) startCamera(made)
    }

    private fun startCamera(factory: PeerConnectionFactory) {
        val cameras = Camera2Enumerator(context)
        val name = cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it) }
            ?: cameras.deviceNames.firstOrNull() ?: return
        val camera = cameras.createCapturer(name, null)
        val texture = SurfaceTextureHelper.create("csoportkamera", egl.eglBaseContext)
        val source = factory.createVideoSource(false)
        camera.initialize(texture, context, source.capturerObserver)
        // Több kapcsolatnál kisebb kép, hogy a net és az akkumulátor bírja
        camera.startCapture(480, 360, 24)
        capturer = camera
        helper = texture
        localVideo = factory.createVideoTrack("kep", source)
    }

    private fun onPeers(all: List<GroupPeer>) {
        if (isOver) return
        val active = activePeers(all, me, System.currentTimeMillis())
        if (!isAnnounced) {
            // A saját helyi bejegyzés már szerepel a listában, a szerver válasza előtt is
            if (active.size >= GROUP_MAX) {
                finish("A hívás megtelt ($GROUP_MAX fő).")
                return
            }
            isAnnounced = true
            if (active.isEmpty()) Repo.sendText(FAMILY_CHAT, groupRecord(isVideo), null) {}
        }
        // Aki kilépett vagy újra belépett, annak a kapcsolata megszűnik
        links.filter { (uid, link) -> active.none { it.uid == uid && it.id == link.peerId } }
            .keys.toList().forEach { drop(it) }
        for (peer in active) {
            if (links.containsKey(peer.uid)) continue
            val link = Link(peer.id)
            links[peer.uid] = link
            others[peer.uid] = GroupTile()
            connect(peer.uid, link)
            if (isOfferer(me, peer.uid)) offer(peer.uid, link)
            else early.remove(peer.uid)?.let { onSignal(it) }
        }
    }

    private fun connect(uid: String, link: Link) {
        val servers = listOf("stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302")
            .map { PeerConnection.IceServer.builder(it).createIceServer() }
        val config = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        link.connection = factory?.createPeerConnection(config, observerFor(uid, link))
    }

    private fun addTracks(connection: PeerConnection) {
        audioTrack?.let { connection.addTrack(it, listOf("csalad")) }
        localVideo?.let { connection.addTrack(it, listOf("csalad")) }
    }

    private fun offer(uid: String, link: Link) {
        val connection = link.connection ?: return
        addTracks(connection)
        connection.createOffer(sdp(onCreated = { describe(uid, link, it) }), MediaConstraints())
    }

    private fun onSignal(signal: GroupSignal) {
        if (isOver || signal.toId != myId) return
        val link = links[signal.from]
        if (link == null || link.peerId != signal.fromId) {
            early[signal.from] = signal
            return
        }
        val connection = link.connection ?: return
        if (link.isAnswered) return
        link.isAnswered = true
        if (isOfferer(me, signal.from)) {
            connection.setRemoteDescription(
                sdp(), SessionDescription(SessionDescription.Type.ANSWER, signal.sdp)
            )
        } else {
            connection.setRemoteDescription(
                sdp(onSet = {
                    addTracks(connection)
                    connection.createAnswer(
                        sdp(onCreated = { describe(signal.from, link, it) }), MediaConstraints()
                    )
                }),
                SessionDescription(SessionDescription.Type.OFFER, signal.sdp)
            )
        }
    }

    /** A leírást a címek összegyűjtése után küldi el, egyben. */
    private fun describe(uid: String, link: Link, description: SessionDescription) {
        link.connection?.setLocalDescription(sdp(), description)
        worker.postDelayed({ send(uid, link) }, 3_000)
    }

    private fun send(uid: String, link: Link) {
        if (isOver || links[uid] !== link || link.isSent) return
        val description = link.connection?.localDescription ?: return
        link.isSent = true
        GroupSignaling.send(me, uid, myId, link.peerId, description.description)
    }

    private fun observerFor(uid: String, link: Link) = object : PeerConnection.Observer {
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
            if (state == PeerConnection.IceGatheringState.COMPLETE) worker.post { send(uid, link) }
        }

        override fun onTrack(transceiver: RtpTransceiver) {
            val track = transceiver.receiver.track() as? VideoTrack ?: return
            if (!isVideo) return
            worker.post { update(uid, link) { it.copy(video = track) } }
        }

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            val connected = state == PeerConnection.IceConnectionState.CONNECTED ||
                state == PeerConnection.IceConnectionState.COMPLETED
            worker.post { update(uid, link) { it.copy(isConnected = connected) } }
        }

        override fun onIceCandidate(candidate: IceCandidate) = Unit
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
    }

    private fun update(uid: String, link: Link, change: (GroupTile) -> GroupTile) {
        if (isOver || links[uid] !== link) return
        others[uid]?.let { others[uid] = change(it) }
    }

    private fun sdp(
        onCreated: (SessionDescription) -> Unit = {},
        onSet: () -> Unit = {}
    ) = object : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) {
            worker.post { if (!isOver) onCreated(description) }
        }

        override fun onSetSuccess() {
            worker.post { if (!isOver) onSet() }
        }

        override fun onCreateFailure(error: String) = Unit
        override fun onSetFailure(error: String) = Unit
    }

    private fun drop(uid: String) {
        others.remove(uid)
        links.remove(uid)?.connection?.dispose()
    }

    fun toggleMute() {
        worker.post {
            isMuted = !isMuted
            if (!isOver) audioTrack?.setEnabled(!isMuted)
        }
    }

    fun toggleSpeaker() {
        worker.post {
            isSpeaker = !isSpeaker
            if (!isOver) applySpeaker()
        }
    }

    fun toggleCamera() {
        worker.post {
            isCameraOn = !isCameraOn
            if (!isOver) localVideo?.setEnabled(isCameraOn)
        }
    }

    fun switchCamera() {
        worker.post { capturer?.switchCamera(null) }
    }

    fun attach(track: VideoTrack, sink: VideoSink) {
        worker.post { if (!isOver) runCatching { track.addSink(sink) } }
    }

    fun detach(track: VideoTrack, sink: VideoSink) {
        worker.post { if (!isOver) runCatching { track.removeSink(sink) } }
    }

    private fun applySpeaker() {
        if (Build.VERSION.SDK_INT >= 31) {
            if (isSpeaker) {
                audio.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    ?.let { audio.setCommunicationDevice(it) }
            } else {
                audio.clearCommunicationDevice()
            }
        } else {
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = isSpeaker
        }
    }

    fun hangUp() {
        worker.post { finish("Kiléptél a hívásból.") }
    }

    private fun finish(reason: String) {
        if (isOver) return
        isOver = true
        message = reason
        worker.removeCallbacks(heartbeat)
        peerListener?.remove()
        signalListener?.remove()
        GroupSignaling.leave(me, links.keys.toList())
        links.values.forEach { it.connection?.dispose() }
        links.clear()
        others.clear()
        localVideo = null
        runCatching { capturer?.stopCapture() }
        capturer?.dispose()
        helper?.dispose()
        factory?.dispose()
        capturer = null
        helper = null
        factory = null
        if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice()
        audio.mode = AudioManager.MODE_NORMAL
    }

    private companion object {
        val worker = Handler(HandlerThread("csoporthivas").apply { start() }.looper)
    }
}
