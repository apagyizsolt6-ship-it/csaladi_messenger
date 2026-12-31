package hu.csalad.messenger.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** A kijelölt üzenetekkel végezhető műveletek. */
@Composable
fun SelectionBar(
    count: Int,
    onSave: () -> Unit,
    onForward: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose) { Text("✕") }
            Text("$count", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onSave) { Text("💾 Mentés") }
            TextButton(onClick = onForward) { Text("↪ Tovább") }
            TextButton(onClick = onDelete) { Text("🗑", color = MaterialTheme.colorScheme.error) }
        }
    }
}
