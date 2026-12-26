package hu.csalad.messenger.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** A Google Play-szolgáltatások papírszkennere: széleket keres, több oldalból PDF-et ad. */
fun startScan(context: Context, toast: (String) -> Unit, launch: (IntentSenderRequest) -> Unit) {
    val activity = context as? Activity ?: return
    val options = GmsDocumentScannerOptions.Builder()
        .setGalleryImportAllowed(true)
        .setPageLimit(10)
        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
        .build()
    val failed = "A szkenner most nem indítható. Első alkalommal internet kell hozzá."
    GmsDocumentScanning.getClient(options)
        .getStartScanIntent(activity)
        .addOnSuccessListener { launch(IntentSenderRequest.Builder(it).build()) }
        .addOnFailureListener { toast(failed) }
}

fun scannedPdf(data: Intent?): Uri? =
    GmsDocumentScanningResult.fromActivityResultIntent(data)?.pdf?.uri

fun scanName(): String =
    "szkennelt_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")) + ".pdf"
