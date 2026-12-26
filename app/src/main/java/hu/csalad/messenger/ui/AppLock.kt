package hu.csalad.messenger.ui

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.pinHash
import hu.csalad.messenger.service.MessageService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/** PIN-kódos (és ahol lehet, ujjlenyomatos) zár az appon. A hívásokat nem érinti. */
object AppLock {
    private const val GRACE_MS = 30_000L

    var isEnabled by mutableStateOf(false)
        private set
    var isLocked by mutableStateOf(false)
        private set
    private const val PICKER_MS = 5 * 60_000L
    private var hiddenAt = 0L
    private var isPicking = false

    private fun prefs(context: Context) = context.getSharedPreferences("zar", Context.MODE_PRIVATE)

    fun load(context: Context) {
        isEnabled = prefs(context).contains("hash")
        isLocked = isEnabled
    }

    fun setPin(context: Context, pin: String) {
        val salt = UUID.randomUUID().toString()
        prefs(context).edit().putString("salt", salt).putString("hash", pinHash(pin, salt)).apply()
        isEnabled = true
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        isEnabled = false
        isLocked = false
    }

    fun matches(context: Context, pin: String): Boolean {
        val prefs = prefs(context)
        return pinHash(pin, prefs.getString("salt", "").orEmpty()) == prefs.getString("hash", null)
    }

    fun unlock() {
        isLocked = false
    }

    fun hidden() {
        hiddenAt = SystemClock.elapsedRealtime()
    }

    /** Képválasztó vagy kamera nyílik: ott több időt hagyunk, hogy a választás ne vesszen el. */
    fun picking() {
        isPicking = true
    }

    fun shown() {
        val grace = if (isPicking) PICKER_MS else GRACE_MS
        if (isEnabled && hiddenAt > 0 && SystemClock.elapsedRealtime() - hiddenAt > grace) {
            isLocked = true
        }
        isPicking = false
        hiddenAt = 0
    }
}

/** Zárva a zárképernyőt mutatja; nyitva ott folytatja az app, ahol abbahagyta. */
@Composable
fun LockGate(content: @Composable () -> Unit) {
    val holder = rememberSaveableStateHolder()
    if (AppLock.isLocked) LockScreen() else holder.SaveableStateProvider("app") { content() }
}

@Composable
private fun LockScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var failures by remember { mutableIntStateOf(0) }
    var wait by remember { mutableIntStateOf(0) }
    var isForgotten by remember { mutableStateOf(false) }
    BackHandler { (context as? android.app.Activity)?.moveTaskToBack(true) }
    LaunchedEffect(wait > 0) {
        while (wait > 0) {
            delay(1_000)
            wait--
        }
    }
    LaunchedEffect(Unit) { if (hasFingerprint(context)) askFingerprint(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBrush())
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        val color = MaterialTheme.colorScheme.onBackground
        Text("🔒", style = MaterialTheme.typography.displayMedium)
        Text("Add meg a PIN-kódot", color = color, style = MaterialTheme.typography.titleLarge)
        PinField(pin, enabled = wait == 0) { typed ->
            pin = typed
            if (typed.length == 4) {
                if (AppLock.matches(context, typed)) {
                    AppLock.unlock()
                } else {
                    pin = ""
                    failures++
                    if (failures % 5 == 0) wait = 30
                }
            }
        }
        if (wait > 0) Text("Túl sok próbálkozás, várj $wait másodpercet.", color = color)
        else if (failures > 0) Text("Nem ez a kód.", color = MaterialTheme.colorScheme.error)
        if (hasFingerprint(context)) {
            OutlinedButton(onClick = { askFingerprint(context) }) { Text("Ujjlenyomat") }
        }
        TextButton(onClick = { isForgotten = true }) { Text("Elfelejtettem a kódot") }
    }
    if (isForgotten) {
        AlertDialog(
            onDismissRequest = { isForgotten = false },
            title = { Text("Elfelejtett kód") },
            text = { Text("Kijelentkeztetlek, és a jelszavaddal léphetsz be újra. A zár törlődik.") },
            confirmButton = {
                TextButton(onClick = {
                    MessageService.disable(context)
                    Repo.setOnline(false)
                    scope.launch {
                        Repo.signOut(context)
                        AppLock.clear(context)
                    }
                }) { Text("Kijelentkezés") }
            },
            dismissButton = { TextButton(onClick = { isForgotten = false }) { Text("Mégse") } }
        )
    }
}

@Composable
private fun PinField(pin: String, enabled: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = pin,
        onValueChange = { onChange(it.filter(Char::isDigit).take(4)) },
        enabled = enabled,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
    )
}

private fun hasFingerprint(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 28) return false
    if (Build.VERSION.SDK_INT >= 29) {
        @Suppress("DEPRECATION")
        return context.getSystemService(BiometricManager::class.java)
            ?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }
    return context.packageManager.hasSystemFeature("android.hardware.fingerprint")
}

private fun askFingerprint(context: Context) {
    if (Build.VERSION.SDK_INT < 28) return
    val executor = context.mainExecutor
    BiometricPrompt.Builder(context)
        .setTitle("Családi Messenger")
        .setNegativeButton("PIN-kód", executor) { _, _ -> }
        .build()
        .authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    AppLock.unlock()
                }
            }
        )
}

/** A zár be- és kikapcsolása a Beállításokban. */
@Composable
fun AppLockSettings() {
    val context = LocalContext.current
    var isSetting by remember { mutableStateOf(false) }
    var isRemoving by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Zár PIN-kóddal", Modifier.weight(1f))
        Switch(
            checked = AppLock.isEnabled,
            onCheckedChange = { if (it) isSetting = true else isRemoving = true }
        )
    }
    Text(
        "Ha fél percnél tovább nem használod, kódot vagy ujjlenyomatot kér.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (AppLock.isEnabled) Button(onClick = { isSetting = true }) { Text("Új kód") }

    if (isSetting) {
        var first by remember { mutableStateOf("") }
        var second by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { isSetting = false },
            title = { Text("Új PIN-kód") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4 számjegy")
                    PinField(first) { first = it }
                    Text("Még egyszer")
                    PinField(second) { second = it }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = first.length == 4 && first == second,
                    onClick = {
                        AppLock.setPin(context, first)
                        isSetting = false
                    }
                ) { Text("Mentés") }
            },
            dismissButton = { TextButton(onClick = { isSetting = false }) { Text("Mégse") } }
        )
    }
    if (isRemoving) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { isRemoving = false },
            title = { Text("Zár kikapcsolása") },
            text = { PinField(pin) { pin = it } },
            confirmButton = {
                TextButton(
                    enabled = pin.length == 4 && AppLock.matches(context, pin),
                    onClick = {
                        AppLock.clear(context)
                        isRemoving = false
                    }
                ) { Text("Kikapcsolás") }
            },
            dismissButton = { TextButton(onClick = { isRemoving = false }) { Text("Mégse") } }
        )
    }
}
