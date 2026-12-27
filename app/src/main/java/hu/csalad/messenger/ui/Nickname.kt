package hu.csalad.messenger.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Nicknames

private val SUGGESTIONS = listOf("Édesem ❤️", "Drágám", "Kincsem", "Szívem", "Anya", "Apa")

/** Hosszú nyomásra: átnevezés, némítás, profilkép. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonMenu(member: Member, chatId: String, onDismiss: () -> Unit) {
    var step by remember { mutableStateOf("menu") }
    when (step) {
        "rename" -> RenameDialog(member, onDismiss)
        "mute" -> MuteDialog(chatId, member.name, onDismiss)
        "photo" -> Dialog(onDismiss) {
            val bitmap = remember { member.photo?.let(Images::fromBytes)?.asImageBitmap() }
            if (bitmap != null) {
                Image(
                    bitmap, member.name,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss)
                )
            }
        }
        else -> ModalBottomSheet(onDismissRequest = onDismiss) {
            Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Avatar(member.name, memberColor(member.uid), 48.dp, member.photo)
                    Text(member.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                @Composable
                fun row(label: String, onClick: () -> Unit) = Text(
                    label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 16.dp)
                )
                row("✏️  Átnevezés (becenév)") { step = "rename" }
                row("🔕  Némítás") { step = "mute" }
                if (member.photo != null) row("🖼️  Profilkép megnyitása") { step = "photo" }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RenameDialog(member: Member, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(if (member.name == member.realName) "" else member.name) }
    fun save(value: String) {
        Nicknames.set(context, member.uid, value)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Becenév") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Eredeti neve: ${member.realName}")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    placeholder = { Text(member.realName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SUGGESTIONS.forEach { SuggestionChip(onClick = { name = it }, label = { Text(it) }) }
                }
                Text("🔒 Csak a te telefonodon látszik", fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { save(name) }) { Text("Mentés") } },
        dismissButton = { TextButton(onClick = { save("") }) { Text("Eredeti név") } }
    )
}
