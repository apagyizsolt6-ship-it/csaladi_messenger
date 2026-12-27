package hu.csalad.messenger.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import hu.csalad.messenger.data.inviteCode
import hu.csalad.messenger.data.inviteContent

/** A meghívókód QR-képe; a másik telefon a csatlakozó képernyőn olvassa be. */
@Composable
fun InviteQrDialog(code: String, onDismiss: () -> Unit) {
    val matrix = remember(code) { QRCodeWriter().encode(inviteContent(code), BarcodeFormat.QR_CODE, 0, 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Meghívó QR-kód") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(Color.White)
                        .padding(8.dp)
                        .semantics { contentDescription = "Meghívó QR-kód" }
                ) {
                    val cell = size.width / matrix.width
                    for (x in 0 until matrix.width) {
                        for (y in 0 until matrix.height) {
                            if (matrix.get(x, y)) {
                                drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                            }
                        }
                    }
                }
                Text("Csak családtagnak mutasd. A másik telefonon: „QR-kód beolvasása”.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Bezárás") } }
    )
}

/** A Google beépített beolvasója; nem kell hozzá kameraengedély. */
fun scanInvite(context: Context, onCode: (String) -> Unit, onError: (String) -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    GmsBarcodeScanning.getClient(context, options).startScan()
        .addOnSuccessListener { barcode ->
            val code = inviteCode(barcode.rawValue.orEmpty())
            if (code == null) onError("Ez nem meghívó QR-kód.") else onCode(code)
        }
        .addOnFailureListener {
            onError("A beolvasó most nem indul. Próbáld újra egy perc múlva, vagy írd be a kódot.")
        }
}
