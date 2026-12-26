package hu.csalad.messenger.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.data.TextSize
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.Spacing
import hu.csalad.messenger.data.Wallpaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextSizePicker() {
    val context = LocalContext.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextSize.entries.forEach { size ->
            FilterChip(
                selected = Look.textSize == size,
                onClick = { Look.choose(context, size) },
                label = { Text(size.label) }
            )
        }
    }
    Text("Így fognak kinézni az üzenetek.", fontSize = 15.sp)
    Text("Hely az üzenetek között", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacing.entries.forEach { spacing ->
            FilterChip(
                selected = Look.spacing == spacing,
                onClick = { Look.choose(context, spacing) },
                label = { Text(spacing.label) }
            )
        }
    }
}

@Composable
fun WallpaperPicker() {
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
    if (Look.wallpaper == Wallpaper.PARTNER) {
        Text(
            "Kettes csevegésben a másik fél profilképe látszik, ha van neki.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
