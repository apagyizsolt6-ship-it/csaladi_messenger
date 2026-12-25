package hu.csalad.messenger.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.csalad.messenger.BuildConfig

@Composable
fun UpdateDialog(viewModel: UpdateViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val current = state) {
        UpdateState.Idle -> Unit

        UpdateState.Checking -> UpdateAlert(
            title = "Frissítés keresése…",
            dismissLabel = "Mégse",
            onDismiss = viewModel::dismiss
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        UpdateState.UpToDate -> UpdateAlert(
            title = "Nincs új verzió",
            dismissLabel = "Rendben",
            onDismiss = viewModel::dismiss
        ) {
            Text("A legfrissebb verziót használod (${BuildConfig.VERSION_NAME}).")
        }

        is UpdateState.Available -> UpdateAlert(
            title = "Új verzió: ${current.info.versionName}",
            dismissLabel = "Később",
            onDismiss = viewModel::dismiss,
            confirmLabel = "Frissítés",
            onConfirm = { viewModel.download(current.info) }
        ) {
            Text("A telepített verzió: ${BuildConfig.VERSION_NAME}. Az adataid megmaradnak.")
            if (current.info.notes.isNotEmpty()) Text(current.info.notes)
        }

        is UpdateState.Downloading -> UpdateAlert(
            title = "Letöltés: ${current.info.versionName}",
            dismissLabel = "Mégse",
            onDismiss = viewModel::dismiss,
            dismissOnOutsideTap = false
        ) {
            LinearProgressIndicator(
                progress = { current.progress },
                modifier = Modifier.fillMaxWidth()
            )
            Text("${(current.progress * 100).toInt()}%")
        }

        is UpdateState.ReadyToInstall -> UpdateAlert(
            title = "Telepíthető: ${current.info.versionName}",
            dismissLabel = "Később",
            onDismiss = viewModel::dismiss,
            confirmLabel = "Telepítés",
            onConfirm = { viewModel.install(current.apk) },
            dismissOnOutsideTap = false
        ) {
            Text(
                "Ha az Android engedélyt kér, kapcsold be a telepítést ennél az appnál, " +
                    "lépj vissza, és nyomd meg a Telepítés gombot."
            )
        }

        is UpdateState.Failed -> UpdateAlert(
            title = "A frissítés nem sikerült",
            dismissLabel = "Bezárás",
            onDismiss = viewModel::dismiss,
            confirmLabel = "Újra",
            onConfirm = viewModel::checkManually
        ) {
            Text(current.message)
        }
    }
}

@Composable
private fun UpdateAlert(
    title: String,
    dismissLabel: String,
    onDismiss: () -> Unit,
    confirmLabel: String? = null,
    onConfirm: () -> Unit = {},
    dismissOnOutsideTap: Boolean = true,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (dismissOnOutsideTap) onDismiss() },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        },
        confirmButton = {
            if (confirmLabel != null) {
                TextButton(onClick = onConfirm) { Text(confirmLabel) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
        }
    )
}
