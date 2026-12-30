package hu.csalad.messenger.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.data.ASK_WHERE
import hu.csalad.messenger.data.Answer
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Request
import hu.csalad.messenger.data.dueOptions
import hu.csalad.messenger.data.leftLabel
import hu.csalad.messenger.data.listTimeLabel
import hu.csalad.messenger.data.replyLabel
import hu.csalad.messenger.data.timeLabel
import kotlinx.coroutines.delay

val REQUEST_ORANGE = Color(0xFFE8590C)

/** Amit a buborék egy névre szóló üzenet megjelenítéséhez kap. */
class RequestView(
    val me: String,
    val names: Map<String, String>,
    val onAnswer: (Message, String) -> Unit,
    val onWhere: (Message) -> Unit
)

private fun whenLabel(millis: Long) = "${listTimeLabel(millis)} ${timeLabel(millis)}"
    .let { if (listTimeLabel(millis) == timeLabel(millis)) timeLabel(millis) else it }

/** A címke a buborék tetején: kinek szól. */
@Composable
fun RequestTag(request: Request, view: RequestView) {
    val forMe = view.me in request.to
    val who = if (forMe && request.to.size == 1) "Neked"
    else "Neki: " + request.to.joinToString { if (it == view.me) "te" else view.names[it] ?: "?" }
    Text(
        "📌 $who" + if (request.urgent) " · 🔥 Sürgős" else "",
        color = if (forMe) Color.White else Color(0xFFC2410C),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(start = 10.dp, end = 10.dp, top = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(if (forMe) REQUEST_ORANGE else Color.White)
            .padding(horizontal = 10.dp, vertical = 2.dp)
    )
}

/** Határidő, válaszok és gombok a szöveg alatt. */
@Composable
fun RequestFooter(message: Message, request: Request, view: RequestView, ink: Color) {
    Column(
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (request.due > 0 && !request.isAllDone) {
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(request.due) {
                while (true) {
                    now = System.currentTimeMillis()
                    delay(30_000)
                }
            }
            Text(
                "📅 ${whenLabel(request.due)}-ig · ⏳ ${leftLabel(request.due, now)}",
                color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
            )
            val total = (request.due - message.createdAt).coerceAtLeast(1)
            LinearProgressIndicator(
                progress = { ((now - message.createdAt).toFloat() / total).coerceIn(0f, 1f) },
                color = REQUEST_ORANGE,
                modifier = Modifier.fillMaxWidth()
            )
        }
        request.answers.forEach { (uid, reply) ->
            val name = if (uid == view.me) "Te" else view.names[uid] ?: "?"
            Text(
                "$name: ${replyLabel(reply.state)} · ${timeLabel(reply.at)}",
                color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
            )
        }
        if (request.isOpenFor(view.me)) {
            val state = request.answers[view.me]?.state
            if (request.ask == ASK_WHERE) {
                AnswerButton("📍 Elküldöm, hol vagyok", Color(0xFF5B2BC4)) { view.onWhere(message) }
                AnswerButton("❌ Most nem", Color(0xFF6B6B78)) { view.onAnswer(message, Answer.NO) }
            } else {
                AnswerButton("☑️ Kész", Color(0xFF2F9E68)) { view.onAnswer(message, Answer.DONE) }
                if (state != Answer.YES) {
                    AnswerButton("✅ Megcsinálom", Color(0xFF5B2BC4)) { view.onAnswer(message, Answer.YES) }
                    AnswerButton("⏳ Később", Color(0xFFB7791F)) { view.onAnswer(message, Answer.LATER) }
                    AnswerButton("❌ Nem tudom", Color(0xFF6B6B78)) { view.onAnswer(message, Answer.NO) }
                }
            }
        }
    }
}

@Composable
private fun AnswerButton(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

/** Sürgős, még meg nem nézett kérés a csevegés tetején. */
@Composable
fun UrgentBanner(message: Message, sender: String, onOpen: () -> Unit, onSeen: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFFFF1E8),
        border = BorderStroke(2.dp, REQUEST_ORANGE),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(Modifier.clickable(onClick = onOpen).padding(12.dp)) {
            Text("🔥 $sender · neked", color = Color(0xFFC2410C), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(message.text, color = Color(0xFF1A1A22), fontWeight = FontWeight.Bold, maxLines = 2)
            TextButton(onClick = onSeen, modifier = Modifier.align(Alignment.End)) {
                Text("👍 Láttam", color = Color(0xFFC2410C), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A „Kinek fontos?” panel a beíró mező fölött. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPanel(
    tag: Request,
    others: List<Member>,
    onChange: (Request) -> Unit,
    onAskWhere: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    val dues = remember { dueOptions(System.currentTimeMillis()) }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(
            Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(14.dp)
        ) {
            Text("Kinek fontos?", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                others.forEach { member ->
                    Choice(member.name, member.uid in tag.to) {
                        onChange(tag.copy(to = if (member.uid in tag.to) tag.to - member.uid else tag.to + member.uid))
                    }
                }
                val all = others.map { it.uid }
                Choice("Mindenki", all.size > 1 && tag.to.containsAll(all)) { onChange(tag.copy(to = all)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔥 Sürgős", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Switch(checked = tag.urgent, onCheckedChange = { onChange(tag.copy(urgent = it)) })
            }
            Text("📅 Meddig kell?", fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Choice("Nincs", tag.due == 0L) { onChange(tag.copy(due = 0)) }
                dues.forEach { (label, at) -> Choice(label, tag.due == at) { onChange(tag.copy(due = at)) } }
            }
            Text("⏰ Ha nem válaszol, szóljon újra", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5 to "5 perc", 10 to "10 perc", 30 to "30 perc", 0 to "Ne").forEach { (minutes, label) ->
                    Choice(label, tag.remind == minutes) { onChange(tag.copy(remind = minutes)) }
                }
            }
            Row {
                TextButton(enabled = tag.to.isNotEmpty(), onClick = onAskWhere) { Text("📍 Hol vagy?") }
                TextButton(onClick = onClear) { Text("Törlés") }
                TextButton(enabled = tag.to.isNotEmpty(), onClick = onClose) { Text("Kész") }
            }
        }
    }
}

@Composable
private fun Choice(label: String, isSelected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = REQUEST_ORANGE,
            selectedLabelColor = Color.White
        )
    )
}
