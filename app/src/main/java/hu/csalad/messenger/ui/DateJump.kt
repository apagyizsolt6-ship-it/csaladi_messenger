package hu.csalad.messenger.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import java.util.Calendar
import java.util.TimeZone

/** Naptár; a választott nap helyi idő szerinti kezdetét adja vissza. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateJump(onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = {
                val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                utc.timeInMillis = state.selectedDateMillis ?: return@TextButton
                val local = Calendar.getInstance()
                local.clear()
                local.set(utc[Calendar.YEAR], utc[Calendar.MONTH], utc[Calendar.DAY_OF_MONTH])
                onPick(local.timeInMillis)
            }) { Text("Ugrás") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Mégse") } }
    ) {
        DatePicker(state)
    }
}
