package hu.csalad.messenger.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.Accent
import hu.csalad.messenger.data.DarkMode
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.Wallpaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun LookSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    Look.setPhoto(context, uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, "A kép nem olvasható.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Text("Szín", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Accent.entries.forEach { accent ->
            Box(
                Modifier
                    .size(36.dp)
                    .background(accentColor(accent), CircleShape)
                    .border(
                        3.dp,
                        if (Look.accent == accent) MaterialTheme.colorScheme.onSurface
                        else Color.Transparent,
                        CircleShape
                    )
                    .semantics { contentDescription = accent.label }
                    .clickable { Look.choose(context, accent) }
            )
        }
    }
    Text("Világos vagy sötét", style = MaterialTheme.typography.titleMedium)
    ChipRow {
        DarkMode.entries.forEach { mode ->
            FilterChip(
                selected = Look.darkMode == mode,
                onClick = { Look.choose(context, mode) },
                label = { Text(mode.label) }
            )
        }
    }
    Text("Csevegés háttere", style = MaterialTheme.typography.titleMedium)
    ChipRow {
        Wallpaper.entries.forEach { wallpaper ->
            FilterChip(
                selected = Look.wallpaper == wallpaper,
                onClick = {
                    if (wallpaper == Wallpaper.PHOTO) {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    } else {
                        Look.choose(context, wallpaper)
                    }
                },
                label = { Text(wallpaper.label) }
            )
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
    }
}
