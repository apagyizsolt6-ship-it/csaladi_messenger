package hu.csalad.messenger.call

import org.webrtc.VideoFrame
import org.webrtc.MediaStreamTrack
import hu.csalad.messenger.data.callRecord
import android.media.ToneGenerator
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.ListenerRegistration
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.directChatId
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

enum class Phase { INCOMING, RINGING, CONNECTING, CONNECTED, FINISHED }

/**
 * Egyetlen hívás. A hang és a kép közvetlenül a két telefon között megy;
 * minden művelet a saját szálán fut.
 */
class CallSession(
    private val context: Context,
    val peer: String,
    val isVideo: Boolean,
    private val isIncoming: Boolean,
    private var callId: String
) {
    var phase by mutableStateOf(if (isIncoming) Phase.INCOMING else Phase.RINGING)
        private set
    var message by mutableStateOf("")
        private set
    var connectedAt by mutableLongStateOf(0L)
        private set
    var isMuted by mutableStateOf(false)
        private set
    var isSpeaker by mutableStateOf(isVideo)
        private set
    var isCameraOn by mutableStateOf(isVideo)
        private set
    var localVideo by mutableStateOf<VideoTrack?>(null)
        private set
    /** Videóhívás-e már: eleve annak indult, vagy közben valamelyikük bekapcsolta a kameráját. */
    var hasVideo by mutableStateOf(isVideo)
        private set
    var remoteVideo by mutableStateOf<VideoTrack?>(null)
        private set
    val egl: EglBase = EglBase.create()

    // A WebRTC hívásai várakozhatnak, ezért soha nem futhatnak a képernyő szálán
    private val audio = context.getSystemService(AudioManager::class.java)
    private var factory: PeerConnectionFactory? = null
    private var connection: PeerConnection? = null
    private var audioTrack: AudioTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var textureHelper: SurfaceTextureHelper? = null
    private var callDoc: CallDoc? = null
    private var callListener: ListenerRegistration? = null
    private var candidateListener: ListenerRegistration? = null
    private var hasRemote = false
    /** A kimenő hívást a kiszolgáló elutasította: nem történt hívás. */
    private var isRejected = false
    /** A hívó ezt hallja, amíg a másik fél telefonja csörög. */
    private var ringback: ToneGenerator? = null
    private val pending = mutableListOf<IceCandidate>()

    /** Akinek a nevén a hívás adata van: a hívott fél. */
    private val callee: String get() = if (isIncoming) Repo.uid.orEmpty() else peer

    private val timeout = Runnable {
        if (phase == Phase.RINGING || phase == Phase.INCOMING) {
            finish("Nem vette fel.")
        } else if (phase == Phase.CONNECTING) {
            finish("Nem sikerült kapcsolódni. Próbáljátok Wi-Fin.")
        }
    }

    private val heartbeat = object : Runnable {
        override fun run() {
            if (phase == Phase.FINISHED) return
            Signaling.keepAlive(callee)
            worker.postDelayed(this, 30_000)
        }
    }

    init {
        worker.postDelayed(timeout, 45_000)
        if (isIncoming) worker.post { watch() }
    }

    private fun watch() {
        callListener = Signaling.listen(callee, onError = {}) { call ->
            worker.post { onCall(call) }
        }
    }

    private fun onCall(call: CallDoc?) {
            if (phase == Phase.FINISHED) return
            if (call == null || call.callId != callId) {
                if (call != null) finish("A hívás megszakadt.", tellPeer = false)
                return
            }
            callDoc = call
            if (call.state == CallDoc.ENDED) {
                finish("A hívás véget ért.", tellPeer = false)
            } else if (!isIncoming && call.state == CallDoc.ACCEPTED && !hasRemote) {
                stopRingback()
                phase = Phase.CONNECTING
                restartTimeout()
                setRemote(SessionDescription(SessionDescription.Type.ANSWER, call.answer)) {
                    flushCandidates()
                }
            }
    }

    /** Kimenő hívás indítása. Az engedélyeknek már meg kell lenniük. */
    fun start() {
        worker.post { startNow() }
    }

    private fun startNow() {
        if (phase == Phase.FINISHED) return
        try {
            val pc = prepare()
            callId = UUID.randomUUID().toString()
            pc.createOffer(observer(onCreated = { offer ->
                Signaling.offer(callee, callId, isVideo, offer.description) { error ->
                    worker.post {
                        if (phase == Phase.FINISHED) {
                            if (error == null) Signaling.end(callee)
                        } else if (error != null) {
                            isRejected = true
                            finish(
                                if (Repo.isPermissionDenied(error)) {
                                    "A hívást a Firebase elutasította. Vagy nincsenek közzétéve " +
                                        "a legújabb szabályok, vagy a másik fél éppen hívásban van."
                                } else {
                                    Repo.describe(error)
                                },
                                tellPeer = false
                            )
                        } else {
                            startRingback()
                            watch()
                            listenCandidates()
                            heartbeat.run()
                            // Csak most induljon a címgyűjtés: a jelöltekhez már kell a hívás
                            pc.setLocalDescription(observer(), offer)
                        }
                    }
                }
            }), MediaConstraints())
        } catch (e: Exception) {
            finish("A hívás nem indítható ezen a telefonon.")
        }
    }

    /** Bejövő hívás felvétele. */
    fun accept() {
        worker.post { acceptNow() }
    }

    private fun acceptNow() {
        if (phase != Phase.INCOMING) return
        phase = Phase.CONNECTING
        restartTimeout()
        answerWhenReady(0)
    }

    private fun answerWhenReady(attempt: Int) {
        if (phase == Phase.FINISHED) return
        val offer = callDoc?.offer
        if (offer.isNullOrEmpty()) {
            if (attempt > 50) finish("A hívás már nem él.")
            else worker.postDelayed({ answerWhenReady(attempt + 1) }, 200)
            return
        }
        try {
            val pc = prepare()
            setRemote(SessionDescription(SessionDescription.Type.OFFER, offer)) {
                // Hanghívásban is legyen kétirányú a kép helye, hogy később be lehessen kapcsolni
                if (!isVideo) videoSlot()?.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
                pc.createAnswer(observer(onCreated = { answer ->
                    pc.setLocalDescription(observer(), answer)
                    Signaling.answer(callee, answer.description)
                    listenCandidates()
                    flushCandidates()
                    heartbeat.run()
                }), MediaConstraints())
            }
        } catch (e: Exception) {
            finish("A hívás nem indítható ezen a telefonon.")
        }
    }

    private fun restartTimeout() {
        worker.removeCallbacks(timeout)
        worker.postDelayed(timeout, 30_000)
    }

    private fun prepare(): PeerConnection {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        val created = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        factory = created

        // Ingyenes STUN-kiszolgálók; átjátszó (TURN) kiszolgáló nincs
        val servers = listOf("stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302")
            .map { PeerConnection.IceServer.builder(it).createIceServer() }
        val config = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val pc = created.createPeerConnection(config, peerObserver)
            ?: throw IllegalStateException("Nincs kapcsolat")
        connection = pc

        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        applySpeaker()
        val microphone = created.createAudioTrack("hang", created.createAudioSource(MediaConstraints()))
        audioTrack = microphone
        pc.addTrack(microphone, listOf("csalad"))
        if (isVideo) {
            startCamera(created)?.let { pc.addTrack(it, listOf("csalad")) }
        } else if (!isIncoming) {
            pc.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                RtpTransceiver.RtpTransceiverInit(
                    RtpTransceiver.RtpTransceiverDirection.SEND_RECV, listOf("csalad")
                )
            )
        }
        return pc
    }

    private fun videoSlot(): RtpTransceiver? = connection?.transceivers
        ?.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }

    /** Hanghívás közben a saját kamera bekapcsolása. A kameraengedélynek már meg kell lennie. */
    fun startVideo() {
        worker.post {
            if (phase != Phase.CONNECTED || localVideo != null) return@post
            val made = factory ?: return@post
            val slot = videoSlot() ?: return@post
            val track = runCatching { startCamera(made) }.getOrNull() ?: return@post
            slot.sender.setTrack(track, false)
            isCameraOn = true
            showVideo()
        }
    }

    private fun showVideo() {
        if (hasVideo) return
        hasVideo = true
        isSpeaker = true
        applySpeaker()
    }

    private fun startCamera(factory: PeerConnectionFactory): VideoTrack? {
        val cameras = Camera2Enumerator(context)
        val name = cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it) }
            ?: cameras.deviceNames.firstOrNull() ?: return null
        val camera = cameras.createCapturer(name, null)
        val helper = SurfaceTextureHelper.create("kamera", egl.eglBaseContext)
        val source = factory.createVideoSource(false)
        camera.initialize(helper, context, source.capturerObserver)
        camera.startCapture(960, 540, 30)
        val track = factory.createVideoTrack("kep", source)
        capturer = camera
        textureHelper = helper
        localVideo = track
        return track
    }

    private val peerObserver = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
            worker.post {
                if (phase != Phase.FINISHED) Signaling.addCandidate(callee, callId, candidate)
            }
        }

        override fun onTrack(transceiver: RtpTransceiver) {
            val track = transceiver.receiver.track() as? VideoTrack ?: return
            worker.post {
                if (phase == Phase.FINISHED) return@post
                if (isVideo) {
                    remoteVideo = track
                    return@post
                }
                // Hanghívásnál csak akkor mutatjuk, ha a másik tényleg küld képet
                track.addSink(object : VideoSink {
                    private var isSeen = false
                    override fun onFrame(frame: VideoFrame?) {
                        if (isSeen) return
                        isSeen = true
                        worker.post {
                            if (phase == Phase.FINISHED) return@post
                            remoteVideo = track
                            showVideo()
                        }
                    }
                })
            }
        }

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            worker.post {
                if (phase == Phase.FINISHED) return@post
                if (state == PeerConnection.IceConnectionState.CONNECTED && phase != Phase.CONNECTED) {
                    worker.removeCallbacks(timeout)
                    connectedAt = SystemClock.elapsedRealtime()
                    phase = Phase.CONNECTED
                } else if (state == PeerConnection.IceConnectionState.FAILED) {
                    finish("Megszakadt a kapcsolat. Próbáljátok Wi-Fin.")
                }
            }
        }

        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
    }

    private fun observer(
        onCreated: (SessionDescription) -> Unit = {},
        onSet: () -> Unit = {}
    ) = object : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) {
            worker.post { if (phase != Phase.FINISHED) onCreated(description) }
        }

        override fun onSetSuccess() {
            worker.post { if (phase != Phase.FINISHED) onSet() }
        }

        override fun onCreateFailure(error: String) {
            worker.post { finish("A hívás nem sikerült.") }
        }

        override fun onSetFailure(error: String) {
            worker.post { finish("A hívás nem sikerült.") }
        }
    }

    private fun setRemote(description: SessionDescription, onSet: () -> Unit) {
        hasRemote = true
        connection?.setRemoteDescription(observer(onSet = onSet), description)
    }

    private fun listenCandidates() {
        candidateListener = Signaling.listenCandidates(callee, callId) { candidate ->
            worker.post {
                if (phase == Phase.FINISHED) return@post
                if (connection?.remoteDescription == null) pending += candidate
                else connection?.addIceCandidate(candidate)
            }
        }
    }

    private fun flushCandidates() {
        pending.forEach { connection?.addIceCandidate(it) }
        pending.clear()
    }

    fun toggleMute() {
        worker.post {
            isMuted = !isMuted
            if (phase != Phase.FINISHED) audioTrack?.setEnabled(!isMuted)
        }
    }

    fun toggleSpeaker() {
        worker.post {
            isSpeaker = !isSpeaker
            if (phase != Phase.FINISHED) applySpeaker()
        }
    }

    fun toggleCamera() {
        worker.post {
            isCameraOn = !isCameraOn
            if (phase != Phase.FINISHED) localVideo?.setEnabled(isCameraOn)
        }
    }

    fun switchCamera() {
        worker.post { capturer?.switchCamera(null) }
    }

    /** A videó rákötése a képernyőre; a hívás vége után a sáv már nem érinthető. */
    fun attach(track: VideoTrack, sink: VideoSink) {
        worker.post { if (phase != Phase.FINISHED) runCatching { track.addSink(sink) } }
    }

    fun detach(track: VideoTrack, sink: VideoSink) {
        worker.post { if (phase != Phase.FINISHED) runCatching { track.removeSink(sink) } }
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
        worker.post { finish("A hívás véget ért.") }
    }

    private fun finish(reason: String, tellPeer: Boolean = true) {
        if (phase == Phase.FINISHED) return
        phase = Phase.FINISHED
        message = reason
        worker.removeCallbacks(timeout)
        worker.removeCallbacks(heartbeat)
        callListener?.remove()
        candidateListener?.remove()
        if (tellPeer && callId.isNotEmpty()) Signaling.end(callee)
        if (callId.isNotEmpty()) Signaling.deleteOwnCandidates(callee)
        // A hívó jegyzi be a csevegésbe; ebből lesz a hívásnapló
        if (!isIncoming && callId.isNotEmpty() && !isRejected) {
            val talked = if (connectedAt > 0) SystemClock.elapsedRealtime() - connectedAt else null
            Repo.sendText(directChatId(Repo.uid.orEmpty(), peer), callRecord(isVideo, talked)) {}
        }
        release()
    }

    private fun startRingback() {
        ringback = runCatching {
            ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80).apply {
                startTone(ToneGenerator.TONE_SUP_RINGTONE)
            }
        }.getOrNull()
    }

    private fun stopRingback() {
        ringback?.runCatching {
            stopTone()
            release()
        }
        ringback = null
    }

    private fun release() {
        stopRingback()
        localVideo = null
        remoteVideo = null
        runCatching { capturer?.stopCapture() }
        capturer?.dispose()
        textureHelper?.dispose()
        connection?.dispose()
        factory?.dispose()
        capturer = null
        textureHelper = null
        connection = null
        factory = null
        if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice()
        audio.mode = AudioManager.MODE_NORMAL
    }

    private companion object {
        val worker = Handler(HandlerThread("hivas").apply { start() }.looper)
    }
}
