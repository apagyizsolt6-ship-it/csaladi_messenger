package hu.csalad.messenger.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.csalad.messenger.BuildConfig
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.displayCode
import hu.csalad.messenger.service.MessageService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Egy beállításcsoport: a fejlécére koppintva nyílik és csukódik. */
@Composable
private fun Section(title: String, summary: String, content: @Composable ColumnScope.() -> Unit) {
    var isOpen by rememberSaveable(title) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (isOpen) "Bezárás" else "Kinyitás") {
                        isOpen = !isOpen
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    if (isOpen) "−" else "+",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (isOpen) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    me: String,
    members: List<Member>,
    onBack: () -> Unit,
    onCheckUpdate: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val configFlow = remember { Repo.configFlow() }
    val config by configFlow.collectAsStateWithLifecycle(null)
    val savedName = members.firstOrNull { it.uid == me }?.name.orEmpty()
    var name by remember(savedName) { mutableStateOf(savedName) }
    var removing by remember { mutableStateOf<Member?>(null) }
    var isLeaving by remember { mutableStateOf(false) }

    fun run(success: String, block: suspend () -> Unit) {
        scope.launch {
            val message = try {
                block()
                success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Repo.describe(e)
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            run("Profilkép elmentve") { Repo.setPhoto(Images.avatar(context, uri)) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Beállítások") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Vissza")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Section("Profil", "Név, profilkép") {
                val self = members.firstOrNull { it.uid == me }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Avatar(savedName, memberColor(me), 72.dp, self?.photo)
                    Column {
                        TextButton(onClick = {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) { Text("Profilkép választása") }
                        if (self?.photo != null) {
                            TextButton(onClick = {
                                run("Profilkép törölve") { Repo.setPhoto(null) }
                            }) { Text("Profilkép törlése") }
                        }
                    }
                }

                Text("Neved", style = MaterialTheme.typography.titleMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(30) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = name.isNotBlank() && name.trim() != savedName,
                        onClick = { run("Elmentve") { Repo.rename(name.trim()) } }
                    ) {
                        Text("Mentés")
                    }
                }
            }
            Section("Kinézet", "Színek, világos vagy sötét") {
                ColorScale()
            }
            Section("Betűk és buborékok", "Betűtípus, méret, buborékforma, térköz") {
                FontAndBubblePicker()
                TextSizePicker()
            }
            Section("Gépelés és gyorsválaszok", "Enter, emoji, saját mondatok") {
                TypingSettings()
            }
            Section("Csevegés háttere", "Sima, színes vagy kép") {
                WallpaperPicker()
            }
            Section("Kezdőképernyő ikon", "Parancsikon a család fejeivel") {
                HomeIconSettings(members, config?.iconOrder.orEmpty(), config?.owner == me)
            }
            Section("Értesítések és hívás", "Csengőhang, Ne zavarj, akkumulátor") {
                AlertSettings()
                VibrationSettings(members.filter { it.uid != me })
            }
            Section("Tárhely", "Mennyi fogyott, régi fájlok törlése") {
                StorageSettings(me, members)
            }
            Section("Mentés a telefonra", "Beszélgetés, képek, fájlok") {
                BackupSettings(me, members)
            }
            Section("Biztonság", "PIN-kód, ujjlenyomat") {
                AppLockSettings()
            }
            Section("Család", "Meghívókód, tagok") {
                Text("Meghívókód", style = MaterialTheme.typography.titleMedium)
                Text(
                    config?.let { displayCode(it.code) } ?: "…",
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    "Csak családtagnak add oda: aki ismeri, beléphet a családi csevegésbe.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    enabled = config != null,
                    onClick = {
                        val code = config?.let { displayCode(it.code) } ?: return@Button
                        val link = if (BuildConfig.GITHUB_REPO.isEmpty()) "" else
                            "\nLetöltés: https://github.com/${BuildConfig.GITHUB_REPO}" +
                                "/releases/latest/download/csaladi-messenger.apk"
                        val share = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(
                                Intent.EXTRA_TEXT,
                                "Gyere a Családi Messengerbe!$link\nMeghívókód: $code"
                            )
                        context.startActivity(Intent.createChooser(share, "Meghívó küldése"))
                    }
                ) {
                    Text("Meghívó küldése")
                }
                Text("Családtagok", style = MaterialTheme.typography.titleMedium)
                members.forEach { member ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Avatar(member.name, memberColor(member.uid), 36.dp, member.photo)
                        Text(
                            if (member.uid == me) "${member.name} (te)" else member.name,
                            modifier = Modifier.weight(1f)
                        )
                        if (config?.owner == me && member.uid != me) {
                            TextButton(onClick = { removing = member }) { Text("Eltávolítás") }
                        }
                    }
                }
            }
            Section("Frissítés", "Verzió") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Verzió: ${BuildConfig.VERSION_NAME}", modifier = Modifier.weight(1f))
                    TextButton(onClick = onCheckUpdate) { Text("Frissítés keresése") }
                }
            }
            Section("Fiók", "Kijelentkezés") {
                TextButton(onClick = { isLeaving = true }) {
                    Text("Kijelentkezés", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    removing?.let { member ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Eltávolítod: ${member.name}?") },
            text = {
                Text(
                    "Többé nem látja a csevegéseket. A meghívókód is megváltozik, " +
                        "hogy a régivel ne léphessen vissza."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    run("Eltávolítva") { Repo.removeMember(member.uid) }
                }) { Text("Eltávolítás") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Mégse") } }
        )
    }

    if (isLeaving) {
        AlertDialog(
            onDismissRequest = { isLeaving = false },
            title = { Text("Kijelentkezel?") },
            text = { Text("Az üzenetek megmaradnak, újra belépve ismét látod őket.") },
            confirmButton = {
                TextButton(onClick = {
                    isLeaving = false
                    MessageService.disable(context)
                    Repo.setOnline(false)
                    scope.launch { Repo.signOut(context) }
                }) { Text("Kijelentkezés") }
            },
            dismissButton = { TextButton(onClick = { isLeaving = false }) { Text("Mégse") } }
        )
    }
}
