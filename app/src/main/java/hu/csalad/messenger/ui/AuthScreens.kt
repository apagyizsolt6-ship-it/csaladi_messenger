package hu.csalad.messenger.ui

import hu.csalad.messenger.data.displayCode
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.service.MessageService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun AuthScreen() {
    val scope = rememberCoroutineScope()
    var isNew by rememberSaveable { mutableStateOf(true) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    fun run(block: suspend () -> String?) {
        isBusy = true
        message = null
        scope.launch {
            try {
                message = block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = Repo.describe(e)
            } finally {
                isBusy = false
            }
        }
    }

    FormColumn {
        Text("Családi Messenger", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (isNew) "Hozz létre saját fiókot. Mindenki a sajátjával lép be."
            else "Lépj be a fiókodba.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("E-mail-cím") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(if (isNew) "Jelszó (legalább 6 karakter)" else "Jelszó") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                run {
                    if (isNew) Repo.signUp(email.trim(), password)
                    else Repo.signIn(email.trim(), password)
                    null
                }
            },
            enabled = !isBusy && email.isNotBlank() && password.length >= 6,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isNew) "Fiók létrehozása" else "Belépés")
        }
        TextButton(onClick = { isNew = !isNew; message = null }) {
            Text(if (isNew) "Már van fiókom" else "Új fiókot hozok létre")
        }
        if (!isNew) {
            TextButton(
                enabled = !isBusy && email.isNotBlank(),
                onClick = {
                    run {
                        Repo.sendPasswordReset(email.trim())
                        "Elküldtük a jelszócserélő levelet. Nézd meg a levélszemetet is."
                    }
                }
            ) {
                Text("Elfelejtettem a jelszavam")
            }
        }
    }
}

@Composable
fun FamilyScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    fun run(denied: String, block: suspend () -> Unit) {
        isBusy = true
        message = null
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = if (Repo.isPermissionDenied(e)) denied else Repo.describe(e)
            } finally {
                isBusy = false
            }
        }
    }

    FormColumn {
        Text("Csatlakozz a családhoz", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(30) },
            label = { Text("Hogy hívjanak a többiek?") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("Meghívókód") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth()
        )
        TextButton(
            enabled = !isBusy,
            onClick = {
                scanInvite(context, onCode = { code = displayCode(it); message = null }) { message = it }
            }
        ) { Text("📷 QR-kód beolvasása") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !isBusy && name.isNotBlank() && code.isNotBlank(),
            onClick = {
                run("Ez a meghívókód nem jó.") { Repo.joinFamily(name.trim(), code) }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Csatlakozás")
        }
        Text(
            "Te vagy az első? Írd be a neved, és hozd létre a családot. " +
                "A többieknek utána a Beállításokban találsz meghívókódot.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp)
        )
        TextButton(
            enabled = !isBusy && name.isNotBlank(),
            onClick = {
                run("Nem sikerült. Ha a család már létezik, kérj meghívókódot; ha nem, a Firebase-szabályok nincsenek közzétéve.") {
                    Repo.createFamily(name.trim())
                }
            }
        ) {
            Text("Család létrehozása")
        }
        TextButton(onClick = {
            MessageService.disable(context)
            scope.launch { Repo.signOut(context) }
        }) { Text("Kilépés") }
    }
}

@Composable
private fun FormColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content()
    }
}
