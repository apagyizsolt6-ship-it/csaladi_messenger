package hu.csalad.messenger.call

import androidx.compose.material3.Surface
import android.util.Rational
import android.app.PictureInPictureParams
import androidx.compose.material.icons.automirrored.outlined.Chat
import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import hu.csalad.messenger.MainActivity
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.durationLabel
import hu.csalad.messenger.service.Notifier
import hu.csalad.messenger.ui.Avatar
import hu.csalad.messenger.ui.memberColor
import kotlinx.coroutines.delay
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

class CallActivity : ComponentActivity() {
    private var session by mutableStateOf<CallSession?>(null)
    private var name by mutableStateOf("")
    private var proximity: PowerManager.WakeLock? = null
    private var onGranted: (() -> Unit)? = null

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val active = session ?: return@registerForActivityResult
        if (hasPermissions(active.isVideo)) {
            onGranted?.invoke()
        } else {
            Toast.makeText(
                this, "A híváshoz engedély kell a mikrofonhoz és a kamerához.", Toast.LENGTH_LONG
            ).show()
            active.hangUp()
        }
    }

    private val camera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val active = session
        if (granted && active != null) turnOnCamera(active)
    }

    /** Kis ablakban csak a videó látszik, gombok nélkül. */
    var isSmall by mutableStateOf(false)
        private set

    /** Folyó videóhívást kis ablakba teszi; hamis, ha nem lehet. */
    private fun minimize(): Boolean {
        val active = session ?: return false
        if (!active.hasVideo || active.phase == Phase.INCOMING || active.phase == Phase.FINISHED) return false
        return runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(Rational(9, 16)).build()
            )
        }.getOrDefault(false)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        minimize()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handle(intent)
        addOnPictureInPictureModeChangedListener { isSmall = it.isInPictureInPictureMode }
        setContent {
            val active = session
            if (active != null) {
                BackHandler { if (!minimize()) moveTaskToBack(true) }
                CallScreen(
                    session = active,
                    name = name,
                    onAccept = { withPermissions(active) { begin(active) { active.accept() } } },
                    onClose = { close(active.peer) },
                    onMessage = { openChat(active.peer) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        val running = Calls.session?.takeIf { it.phase != Phase.FINISHED }
        val peer = intent.getStringExtra(Calls.EXTRA_PEER)
        intent.getStringExtra(Calls.EXTRA_NAME)?.let { if (running == null || running.peer == peer) name = it }
        val wantsAccept = intent.getBooleanExtra(Calls.EXTRA_ACCEPT, false)
        val active = running ?: run {
            if (peer == null) {
                finish()
                return
            }
            val isIncoming = intent.getBooleanExtra(Calls.EXTRA_INCOMING, false)
            val created = CallSession(
                applicationContext,
                peer,
                intent.getBooleanExtra(Calls.EXTRA_VIDEO, false),
                isIncoming,
                intent.getStringExtra(Calls.EXTRA_CALL_ID).orEmpty()
            )
            Calls.session = created
            session = created
            if (!isIncoming) withPermissions(created) { begin(created) { created.start() } }
            created
        }
        session = active
        if (wantsAccept && active.phase == Phase.INCOMING) {
            Calls.stopRinging(this)
            withPermissions(active) { begin(active) { active.accept() } }
        }
    }

    /** A hívás külön feladatban fut, ezért a végén magunk nyitjuk vissza a csevegést. */
    private fun close(peer: String) {
        // Kis ablakból nem ugrunk vissza magunktól az appba
        if (isInPictureInPictureMode) {
            finish()
            return
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        val me = Repo.uid
        if (me != null && !keyguard.isKeyguardLocked) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(Notifier.EXTRA_CHAT, directChatId(me, peer))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        finish()
    }

    /** Írás hívás közben: a csevegés kinyílik, a hívás megy tovább. */
    private fun openChat(peer: String) {
        val me = Repo.uid ?: return
        minimize()
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(Notifier.EXTRA_CHAT, directChatId(me, peer))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun begin(active: CallSession, action: () -> Unit) {
        Calls.stopRinging(this)
        CallService.start(this, active.isVideo)
        if (!active.isVideo) holdProximity()
        action()
    }

    /** Hanghívásból videó: kameraengedély kell hozzá. */
    fun turnOnCamera(active: CallSession) {
        if (hasPermissions(true)) {
            CallService.start(this, true)
            active.startVideo()
        } else {
            camera.launch(Manifest.permission.CAMERA)
        }
    }

    private fun needed(isVideo: Boolean) =
        if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)

    private fun hasPermissions(isVideo: Boolean) = needed(isVideo).all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun withPermissions(active: CallSession, action: () -> Unit) {
        if (hasPermissions(active.isVideo)) {
            action()
        } else {
            onGranted = action
            permissions.launch(needed(active.isVideo))
        }
    }

    /** Hanghívásnál a fülhöz emelve elsötétül a képernyő. */
    private fun holdProximity() {
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
        proximity = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "csalad:hivas")
            .apply { acquire(3 * 60 * 60 * 1000L) }
    }

    fun releaseProximity() {
        proximity?.let { if (it.isHeld) it.release() }
        proximity = null
    }

    fun ended() {
        releaseProximity()
        CallService.stop(this)
        Calls.stopRinging(this)
    }

    override fun onDestroy() {
        if (isFinishing) {
            session?.hangUp()
            ended()
        }
        releaseProximity()
        super.onDestroy()
    }
}

@Composable
private fun CallActivity.CallScreen(
    session: CallSession,
    name: String,
    onAccept: () -> Unit,
    onClose: () -> Unit,
    onMessage: () -> Unit
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(session) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    LaunchedEffect(session.phase) {
        if (session.phase == Phase.FINISHED) {
            ended()
            // A hibaüzenetet legyen idő elolvasni
            delay(4_000)
            onClose()
        }
    }
    val status = when (session.phase) {
        Phase.INCOMING -> if (session.isVideo) "Bejövő videóhívás" else "Bejövő hívás"
        Phase.RINGING -> "Csörög…"
        Phase.CONNECTING -> "Kapcsolódás…"
        Phase.CONNECTED -> durationLabel(now - session.connectedAt)
        Phase.FINISHED -> session.message
    }
    // A hívott vagy hívó fél profilképe
    val membersFlow = remember { Repo.membersFlow() }
    val members by membersFlow.collectAsState(emptyList())
    val photo = members.firstOrNull { it.uid == session.peer }?.photo
    // Videónál nem kell elsötétülnie a képernyőnek a fülnél
    LaunchedEffect(session.hasVideo) {
        if (session.hasVideo) releaseProximity()
    }
    val remote = session.remoteVideo
    val local = session.localVideo

    Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2744), Color(0xFF07090F))))) {
        if (remote != null) {
            Video(session, remote, Modifier.fillMaxSize(), isOverlay = false, isMirrored = false)
        }
        if (!isSmall) Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (remote == null) {
                Box(modifier = Modifier.padding(top = 64.dp, bottom = 20.dp)) {
                    Box(
                        Modifier
                            .border(1.dp, Color(0x40E3C282), CircleShape)
                            .padding(14.dp)
                            .border(1.dp, Color(0x80E3C282), CircleShape)
                            .padding(14.dp)
                    ) {
                        Avatar(name, memberColor(session.peer), 168.dp, photo)
                    }
                }
            }
            Text(name, color = Color.White, fontSize = 40.sp, fontFamily = FontFamily.Serif)
            Text(status, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp)
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomEnd) {
                if (local != null && session.isCameraOn) {
                    Video(
                        session, local,
                        Modifier.padding(bottom = 16.dp).size(width = 110.dp, height = 160.dp),
                        isOverlay = true, isMirrored = true
                    )
                }
            }
            when (session.phase) {
                Phase.INCOMING -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    QuickDecline { text ->
                        Repo.uid?.let { Repo.sendText(directChatId(it, session.peer), text) {} }
                        session.hangUp()
                    }
                    SwipeAnswer(
                        onAnswer = onAccept,
                        onDecline = { session.hangUp() }
                    )
                }
                Phase.FINISHED -> Unit
                else -> Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        val off = Color(0x66FFFFFF)
                        val on = Color(0x33FFFFFF)
                        RoundButton(
                            if (session.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                            "Némítás", if (session.isMuted) off else on
                        ) { session.toggleMute() }
                        RoundButton(
                            Icons.AutoMirrored.Outlined.VolumeUp,
                            "Kihangosítás", if (session.isSpeaker) off else on
                        ) { session.toggleSpeaker() }
                        RoundButton(Icons.AutoMirrored.Outlined.Chat, "Üzenet", on) { onMessage() }
                        if (session.isVideo || session.phase == Phase.CONNECTED) {
                            val isSending = local != null && session.isCameraOn
                            RoundButton(
                                if (isSending) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                                "Kamera", if (isSending) on else off
                            ) { if (local == null) turnOnCamera(session) else session.toggleCamera() }
                        }
                        if (local != null) {
                            RoundButton(Icons.Outlined.Cameraswitch, "Kameraváltás", on) {
                                session.switchCamera()
                            }
                        }
                    }
                    SwipeHangUp { session.hangUp() }
                }
            }
        }
    }
}

/** Elutasítás egy gyors üzenettel. */
@Composable
private fun QuickDecline(onPick: (String) -> Unit) {
    Column(
        modifier = Modifier.padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("Most nem jó, visszahívlak", "Úton vagyok", "Írj inkább üzenetet").forEach { text ->
            Surface(onClick = { onPick(text) }, shape = CircleShape, color = Color(0x33FFFFFF)) {
                Text(text, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

private val ANSWER = Color(0xFF22A447)
private val HANG_UP = Color(0xFFE5342B)

@Composable
private fun RoundButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(60.dp).background(color, CircleShape)) {
        Icon(icon, contentDescription = label, tint = Color.White)
    }
}

@Composable
private fun Video(
    session: CallSession,
    track: VideoTrack,
    modifier: Modifier,
    isOverlay: Boolean,
    isMirrored: Boolean
) {
    key(track) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                SurfaceViewRenderer(context).apply {
                    init(session.egl.eglBaseContext, null)
                    setMirror(isMirrored)
                    setZOrderMediaOverlay(isOverlay)
                    session.attach(track, this)
                }
            },
            onRelease = { view ->
                session.detach(track, view)
                view.release()
            }
        )
    }
}
