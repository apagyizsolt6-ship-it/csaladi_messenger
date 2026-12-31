package hu.csalad.messenger.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.ui.Avatar
import hu.csalad.messenger.ui.memberColor
import kotlinx.coroutines.delay
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

class GroupCallActivity : ComponentActivity() {
    private var session by mutableStateOf<GroupSession?>(null)
    private var isVideo by mutableStateOf(false)

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasPermissions()) join()
        else {
            Toast.makeText(this, "A híváshoz engedély kell.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handle(intent)
        setContent {
            BackHandler { if (session != null) moveTaskToBack(true) else finish() }
            Screen()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        val running = GroupCalls.session?.takeIf { !it.isOver }
        if (running != null) {
            session = running
            isVideo = running.isVideo
            return
        }
        if (!intent.hasExtra(GroupCalls.EXTRA_VIDEO)) {
            finish()
            return
        }
        session = null
        isVideo = intent.getBooleanExtra(GroupCalls.EXTRA_VIDEO, false)
        if (intent.getBooleanExtra(GroupCalls.EXTRA_JOIN, true)) tryJoin()
    }

    private fun needed() =
        if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)

    private fun hasPermissions() = needed().all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun tryJoin() {
        if (hasPermissions()) join() else permissions.launch(needed())
    }

    private fun join() {
        if (GroupCalls.isRunning) return
        if (Calls.session?.phase?.let { it != Phase.FINISHED } == true) {
            Toast.makeText(this, "Előbb fejezd be a másik hívást.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        GroupCalls.stopRinging(this)
        val created = GroupSession(applicationContext, isVideo)
        GroupCalls.session = created
        session = created
        CallService.start(this, isVideo, isGroup = true)
        created.start()
    }

    override fun onDestroy() {
        if (isFinishing) {
            session?.let {
                it.hangUp()
                CallService.stop(this)
            }
        }
        super.onDestroy()
    }

    @Composable
    private fun Screen() {
        val membersFlow = remember { Repo.membersFlow() }
        val members by membersFlow.collectAsState(emptyList())
        val active = session
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1B2744), Color(0xFF07090F))))
                .safeDrawingPadding()
                .padding(14.dp)
        ) {
            if (active == null) Invite() else Running(active, members)
        }
    }

    @Composable
    private fun Invite() {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (isVideo) "Családi videóhívás" else "Családi hívás",
                color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold
            )
            Text("Csatlakozol?", color = Color.White)
            Row(Modifier.padding(top = 48.dp), horizontalArrangement = Arrangement.spacedBy(64.dp)) {
                Round(Icons.Outlined.CallEnd, "Kihagyom", Color(0xFFE5342B)) {
                    GroupCalls.stopRinging(this@GroupCallActivity)
                    finish()
                }
                Round(Icons.Outlined.Call, "Csatlakozás", Color(0xFF22A447)) { tryJoin() }
            }
        }
    }

    @Composable
    private fun Running(active: GroupSession, members: List<Member>) {
        LaunchedEffect(active.isOver) {
            if (active.isOver) {
                CallService.stop(this@GroupCallActivity)
                delay(2_500)
                finish()
            }
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val others = active.others.entries.sortedBy { it.key }
            Text(
                when {
                    active.isOver -> active.message
                    others.isEmpty() -> "Várjuk a többieket…"
                    else -> "Családi hívás · ${others.size + 1} fő"
                },
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold
            )
            val me = Repo.uid.orEmpty()
            val tiles = others.map { Triple(it.key, it.value.video, it.value.isConnected) } +
                Triple(me, active.localVideo?.takeIf { active.isCameraOn }, true)
            tiles.chunked(2).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { (uid, video, connected) ->
                        key(uid) {
                            val member = members.firstOrNull { it.uid == uid }
                            val name = if (uid == me) "Te" else member?.name ?: "Családtag"
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color(0x22FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (video != null) Video(active, video, uid == me)
                                else Avatar(name, memberColor(uid), 96.dp, member?.photo)
                                Text(
                                    if (connected) name else "$name · kapcsolódás…",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (!active.isOver) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val off = Color(0x66FFFFFF)
                    val on = Color(0x33FFFFFF)
                    Round(
                        if (active.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                        "Némítás", if (active.isMuted) off else on
                    ) { active.toggleMute() }
                    Round(
                        Icons.AutoMirrored.Outlined.VolumeUp, "Kihangosítás",
                        if (active.isSpeaker) off else on
                    ) { active.toggleSpeaker() }
                    if (active.isVideo) {
                        Round(
                            if (active.isCameraOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                            "Kamera", if (active.isCameraOn) on else off
                        ) { active.toggleCamera() }
                        Round(Icons.Outlined.Cameraswitch, "Kameraváltás", on) { active.switchCamera() }
                    }
                    Round(Icons.Outlined.CallEnd, "Kilépés", Color(0xFFE5342B)) { active.hangUp() }
                }
            }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(62.dp).background(color, CircleShape)) {
        Icon(icon, contentDescription = label, tint = Color.White)
    }
}

@Composable
private fun Video(session: GroupSession, track: VideoTrack, isMine: Boolean) {
    key(track) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                SurfaceViewRenderer(context).apply {
                    init(session.egl.eglBaseContext, null)
                    setMirror(isMine)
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
