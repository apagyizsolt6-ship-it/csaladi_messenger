package hu.csalad.messenger.ui

import android.app.Activity
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import hu.csalad.messenger.call.Calls
import hu.csalad.messenger.service.AlertPrefs
import hu.csalad.messenger.service.Notifier

/** Csengőhang, üzenethang, csendes idő és akkumulátor-korlátozás. */
@Composable
fun AlertSettings() {
    val context = LocalContext.current

    var ringtone by remember { mutableStateOf(AlertPrefs.ringtone(context)) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val picked = result.data
                ?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val value = when (picked) {
                null -> ""
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) -> null
                else -> picked.toString()
            }
            AlertPrefs.setRingtone(context, value)
            Calls.createChannel(context)
            ringtone = value
        }
    }
    Text("Csengőhang: ${ringtoneName(context, ringtone)}")
    OutlinedButton(onClick = {
        val standard = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val current = when (val value = ringtone) {
            null -> standard
            "" -> null
            else -> Uri.parse(value)
        }
        open(context) {
            picker.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, standard)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current)
            )
        }
    }) { Text("Csengőhang választása") }
    OutlinedButton(onClick = {
        open(context) {
            context.startActivity(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.MESSAGES)
            )
        }
    }) { Text("Üzenet hangja") }

    var on by remember { mutableStateOf(AlertPrefs.quietOn(context)) }
    var from by remember { mutableStateOf(AlertPrefs.quietFrom(context)) }
    var to by remember { mutableStateOf(AlertPrefs.quietTo(context)) }
    fun save() = AlertPrefs.setQuiet(context, on, from, to)
    fun pick(current: Int, chosen: (Int) -> Unit) {
        TimePickerDialog(
            context,
            { _, hour, minute -> chosen(hour * 60 + minute) },
            current / 60,
            current % 60,
            true
        ).show()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Ne zavarj", Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = { on = it; save() })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pick(from) { from = it; save() } }) { Text("Ettől: ${clock(from)}") }
        OutlinedButton(onClick = { pick(to) { to = it; save() } }) { Text("Eddig: ${clock(to)}") }
    }
    Hint("Ilyenkor az üzenetek hang nélkül érkeznek. A hívás így is csörög.")

    var isUnrestricted by remember { mutableStateOf(isUnrestricted(context)) }
    // A rendszerbeállításból visszatérve frissül
    LifecycleResumeEffect(Unit) {
        isUnrestricted = isUnrestricted(context)
        onPauseOrDispose {}
    }
    Text("Akkumulátor-korlátozás: ${if (isUnrestricted) "kikapcsolva" else "bekapcsolva"}")
    if (!isUnrestricted) {
        OutlinedButton(onClick = {
            open(context) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        }) { Text("Korlátozás kikapcsolása") }
    }
    OutlinedButton(onClick = {
        open(context) {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
    }) { Text("Az app rendszerbeállításai") }
    if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)) {
        Hint("Xiaomi telefonon ott kapcsold be az „Automatikus indítás” lehetőséget is.")
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun isUnrestricted(context: Context) =
    context.getSystemService(PowerManager::class.java)
        .isIgnoringBatteryOptimizations(context.packageName)

private fun ringtoneName(context: Context, value: String?): String = when (value) {
    null -> "a telefon alaphangja"
    "" -> "néma"
    else -> runCatching {
        RingtoneManager.getRingtone(context, Uri.parse(value))?.getTitle(context)
    }.getOrNull() ?: "egyéni"
}

private inline fun open(context: Context, start: () -> Unit) {
    try {
        start()
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Ez a telefonon nem nyitható meg.", Toast.LENGTH_LONG).show()
    }
}
