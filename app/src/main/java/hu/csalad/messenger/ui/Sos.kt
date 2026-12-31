package hu.csalad.messenger.ui

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.dp
import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import hu.csalad.messenger.data.CurrentLocation
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.sosText
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val sending = MainScope()

/** Piros gomb a kezdőképernyőn; három másodperc után magától küld, addig visszavonható. */
@Composable
fun SosButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var left by remember { mutableStateOf<Int?>(null) }

    fun send() {
        left = null
        val app = context.applicationContext
        val toast = { text: String -> Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
        sending.launch {
            val location = runCatching { CurrentLocation.get(app) }.getOrNull()
            Repo.sendText(FAMILY_CHAT, sosText(location?.latitude, location?.longitude), null) { toast(it) }
            toast("SOS elküldve a családnak")
        }
    }

    // Az engedélykérés a visszaszámlálás előtt jön, hogy küldéskor már meglegyen a hely
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { left = 3 }

    Surface(
        onClick = {
            permission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        },
        shape = CircleShape,
        color = Color(0xFFE5342B),
        contentColor = Color.White,
        shadowElevation = 4.dp,
        modifier = modifier.size(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text("SOS", fontWeight = FontWeight.Bold)
        }
    }

    val seconds = left ?: return
    LaunchedEffect(seconds) {
        delay(1_000)
        if (seconds > 1) left = seconds - 1 else send()
    }
    AlertDialog(
        onDismissRequest = { left = null },
        title = { Text("SOS küldése $seconds…") },
        text = { Text("Az egész család megkapja a helyedet, és riaszt a telefonjuk.") },
        confirmButton = {
            TextButton(onClick = { send() }) { Text("Küldés most", color = Color(0xFFE5342B)) }
        },
        dismissButton = { TextButton(onClick = { left = null }) { Text("Mégse") } }
    )
}
