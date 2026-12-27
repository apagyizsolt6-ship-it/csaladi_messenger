package hu.csalad.messenger.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import hu.csalad.messenger.data.Repo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

/** A képernyő elhagyása után is végigfut. */
private object Clearing {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    var isRunning by mutableStateOf(false)
        private set

    fun start(context: Context) {
        if (isRunning) return
        val app = context.applicationContext
        isRunning = true
        scope.launch {
            val result = try {
                "Törölve: ${Repo.clearFamilyChat(app)} üzenet."
            } catch (e: TimeoutCancellationException) {
                "A törlés megszakadt, ellenőrizd az internetet, és indítsd újra."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (Repo.isPermissionDenied(e)) "Előbb tedd közzé az új Firebase-szabályokat."
                else Repo.describe(e)
            }
            isRunning = false
            Toast.makeText(app, result, Toast.LENGTH_LONG).show()
        }
    }
}

/** Csak a család létrehozója látja. */
@Composable
fun ClearFamilyChatButton() {
    val context = LocalContext.current
    var isAsking by remember { mutableStateOf(false) }
    OutlinedButton(
        enabled = !Clearing.isRunning,
        onClick = { isAsking = true },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
    ) { Text(if (Clearing.isRunning) "Törlés folyamatban…" else "Közös beszélgetés törlése") }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text("Törlöd a Családi kör beszélgetését?") },
            text = {
                Text(
                    "Minden üzenet, kép, hangüzenet és fájl végleg törlődik a közös csevegésből, " +
                        "mindenkinél. Nem vonható vissza. A kettesben folytatott beszélgetések megmaradnak."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    isAsking = false
                    Clearing.start(context)
                }) { Text("Végleges törlés", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { isAsking = false }) { Text("Mégse") } }
        )
    }
}
