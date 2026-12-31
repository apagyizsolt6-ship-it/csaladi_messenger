package hu.csalad.messenger.ui

import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.FIND_TEXT
import hu.csalad.messenger.data.Repo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message

/** A beszélgetőtárs adatlapja: nagy kép, hívás, keresés, közös képek. */
@Composable
fun ProfileDialog(
    member: Member,
    status: String?,
    chatId: String,
    onCall: (Boolean) -> Unit,
    onOpenImage: (Message) -> Unit,
    onSearch: () -> Unit,
    onColors: () -> Unit,
    onDismiss: () -> Unit
) {
    var showImages by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var isFinding by remember { mutableStateOf(false) }
    var isChoosingSound by remember { mutableStateOf(false) }
    if (isChoosingSound) RingtonePicker(member.uid, member.name) { isChoosingSound = false }
    if (isFinding) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { isFinding = false },
            title = { Text("Telefon megkeresése") },
            text = { Text("${member.name} telefonja egy percig hangosan csörög, akkor is, ha le van némítva.") },
            confirmButton = {
                TextButton(onClick = {
                    isFinding = false
                    Repo.uid?.let { me ->
                        Repo.sendText(directChatId(me, member.uid), FIND_TEXT, null) {
                            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                        }
                        Toast.makeText(context, "Csörgetés elküldve", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Csörgesd meg") }
            },
            dismissButton = { TextButton(onClick = { isFinding = false }) { Text("Mégse") } }
        )
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .background(screenBrush())
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Bezárás")
                }
                Avatar(member.name, memberColor(member.uid), 150.dp, member.photo)
                Text(
                    member.name,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif
                )
                if (status != null) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Action("Hívás", Icons.Outlined.Call) { onCall(false) }
                    Action("Videó", Icons.Outlined.Videocam) { onCall(true) }
                    Action("Keresés", Icons.Outlined.Search, onSearch)
                }
                Entry("Átnevezés (becenév)") { renaming = true }
                Entry("Közös képek") { showImages = true }
                Entry("🎵 Saját csengőhang") { isChoosingSound = true }
                Entry("📢 Telefon megkeresése") { isFinding = true }
                Entry("Háttér és színek", onColors)
            }
        }
        if (renaming) RenameDialog(member) { renaming = false }
        if (showImages) {
            ChatImages(chatId, onOpen = onOpenImage, onDismiss = { showImages = false })
        }
    }
}

@Composable
private fun Action(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        RoundButton(icon, label, isFilled = false, size = 60, onClick = onClick)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Entry(label: String, onClick: () -> Unit) {
    Text(
        label,
        fontWeight = FontWeight.Bold,
        color = Color.Unspecified,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(18.dp)
    )
}
