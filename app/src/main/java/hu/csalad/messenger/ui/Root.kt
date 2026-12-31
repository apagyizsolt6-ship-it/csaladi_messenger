package hu.csalad.messenger.ui

import androidx.compose.foundation.layout.navigationBarsPadding
import hu.csalad.messenger.data.savedChatId
import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.FAMILY_CHAT
import android.widget.Toast
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import hu.csalad.messenger.CrashLog
import hu.csalad.messenger.data.Membership
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.service.MessageService
import hu.csalad.messenger.update.UpdateDialog
import hu.csalad.messenger.update.UpdateViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LIST = "lista"
private const val SETTINGS = "beallitasok"

@Composable
fun MessengerRoot(
    requestedChat: String?,
    onChatOpened: () -> Unit,
    shared: SharedContent? = null,
    onSharedDone: () -> Unit = {}
) {
    val context = LocalContext.current
    val updates: UpdateViewModel = viewModel()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (!Repo.isConfigured(context)) {
            CenterText(
                "A Firebase még nincs beállítva.\n\n" +
                    "Tedd a google-services.json fájlt a repó app mappájába, " +
                    "és készíts új kiadást."
            )
        } else {
            val userFlow = remember { Repo.userFlow() }
            val uid by userFlow.collectAsStateWithLifecycle(Repo.uid)
            when (val me = uid) {
                null -> AuthScreen()
                else -> SignedIn(me, requestedChat, onChatOpened, updates, shared, onSharedDone)
            }
        }
        UpdateDialog(updates)
        CrashDialog()
    }
}

@Composable
private fun CrashDialog() {
    val context = LocalContext.current
    var report by remember { mutableStateOf(CrashLog.read(context)) }
    val text = report ?: return

    fun close() {
        CrashLog.clear(context)
        report = null
    }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text("Az app váratlanul bezárult") },
        text = { Text("Küldd el a hibanaplót, hogy javítható legyen. Üzeneteket nem tartalmaz.") },
        confirmButton = {
            TextButton(onClick = {
                val share = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(share, "Hibanapló küldése"))
                close()
            }) { Text("Küldés") }
        },
        dismissButton = { TextButton(onClick = { close() }) { Text("Bezárás") } }
    )
}

@Composable
private fun SignedIn(
    me: String,
    requestedChat: String?,
    onChatOpened: () -> Unit,
    updates: UpdateViewModel,
    shared: SharedContent?,
    onSharedDone: () -> Unit
) {
    val membershipFlow = remember(me) { Repo.membershipFlow(me) }
    val membership by membershipFlow.collectAsStateWithLifecycle(Membership.UNKNOWN)
    when (membership) {
        Membership.UNKNOWN -> Connecting()
        Membership.NONE -> FamilyScreen()
        Membership.MEMBER -> Home(me, requestedChat, onChatOpened, updates, shared, onSharedDone)
    }
}

@Composable
private fun Home(
    me: String,
    requestedChat: String?,
    onChatOpened: () -> Unit,
    updates: UpdateViewModel,
    shared: SharedContent?,
    onSharedDone: () -> Unit
) {
    val context = LocalContext.current
    var screen by rememberSaveable(me) { mutableStateOf(LIST) }
    LaunchedEffect(me) { autoClean(context, me) }
    val membersFlow = remember(me) { Repo.membersFlow() }
    val members by membersFlow.collectAsStateWithLifecycle(emptyList())

    LaunchedEffect(me) { MessageService.enable(context) }
    // Amíg az app látszik, percenként jelzi, hogy itt vagy
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(me, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                while (true) {
                    Repo.setOnline(true)
                    delay(60_000)
                }
            } finally {
                Repo.setOnline(false)
            }
        }
    }
    LaunchedEffect(requestedChat) {
        if (requestedChat != null) {
            screen = requestedChat
            onChatOpened()
        }
    }
    BackHandler(enabled = screen != LIST) { screen = LIST }

    if (shared != null) {
        val targets = listOf(FAMILY_CHAT to "Család") +
            members.filter { it.uid != me }.map { directChatId(me, it.uid) to it.name } +
            (savedChatId(me) to "🔖 Mentett üzenetek")
        ShareDialog(shared, targets, onDismiss = onSharedDone, onSend = { chatId, text ->
            if (shared.uris.isEmpty()) {
                Repo.sendText(chatId, text.trim(), null) {
                    Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                }
            } else {
                Uploads.sendAll(context, chatId, shared.uris, text)
            }
            screen = chatId
            onSharedDone()
        })
    }

    when (val current = screen) {
        LIST -> Box(Modifier.fillMaxSize()) {
            ChatListScreen(
                me = me,
                members = members,
                onOpen = { screen = it },
                onSettings = { screen = SETTINGS }
            )
            SosButton(Modifier.align(Alignment.BottomEnd).navigationBarsPadding())
        }

        SETTINGS -> SettingsScreen(
            me = me,
            members = members,
            onBack = { screen = LIST },
            onCheckUpdate = updates::checkManually,
            onOpenSaved = { screen = savedChatId(me) }
        )

        else -> ChatScreen(
            me = me,
            chatId = current,
            members = members,
            onBack = { screen = LIST }
        )
    }
}

@Composable
private fun Connecting() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(6_000)
        isSlow = true
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator()
            if (isSlow) {
                Text("Kapcsolódás… Van internet a telefonon?")
                TextButton(onClick = {
                    MessageService.disable(context)
                    scope.launch { Repo.signOut(context) }
                }) {
                    Text("Kilépés")
                }
            }
        }
    }
}

@Composable
private fun CenterText(text: String) {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
