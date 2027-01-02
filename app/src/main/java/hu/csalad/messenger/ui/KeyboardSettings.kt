package hu.csalad.messenger.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.KeySize
import hu.csalad.messenger.data.KeyboardStyle
import hu.csalad.messenger.data.Options

@Composable
fun KeyboardSettings() {
    val context = LocalContext.current
    Text("Billentyűzet a csevegésben", style = MaterialTheme.typography.titleMedium)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        KeyboardStyle.entries.forEach { style ->
            FilterChip(
                selected = Options.keyboard == style,
                onClick = { Options.setKeyboard(context, style) },
                label = { Text(style.label) }
            )
        }
    }
    if (Options.keyboard == KeyboardStyle.SYSTEM) return
    Text("Gombok mérete")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KeySize.entries.forEach { size ->
            FilterChip(
                selected = Options.keySize == size,
                onClick = { Options.setKeySize(context, size) },
                label = { Text(size.label) }
            )
        }
    }
    Toggle("Csak NAGYBETŰS", Options.onlyCapitals) { Options.setOnlyCapitals(context, it) }
    Toggle("Gombhang", Options.keySound) { Options.setKeySound(context, it) }
    Toggle("Rezgés gombnyomásra", Options.keyVibrate) { Options.setKeyVibrate(context, it) }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}
