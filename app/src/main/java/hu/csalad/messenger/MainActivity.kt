package hu.csalad.messenger

import hu.csalad.messenger.ui.sharedContent
import hu.csalad.messenger.ui.SharedContent
import android.content.Intent
import android.content.IntentSender
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hu.csalad.messenger.service.Notifier
import hu.csalad.messenger.ui.MessengerRoot
import hu.csalad.messenger.ui.MessengerTheme
import hu.csalad.messenger.ui.AppLock
import hu.csalad.messenger.ui.LockGate

class MainActivity : ComponentActivity() {
    /** Értesítésből megnyitandó csevegés. */
    private var requestedChat by mutableStateOf<String?>(null)

    /** Más appból érkezett, még el nem küldött tartalom. */
    private var shared by mutableStateOf<SharedContent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            requestedChat = intent.getStringExtra(Notifier.EXTRA_CHAT)
            shared = sharedContent(this, intent)
        }
        setContent {
            MessengerTheme {
                LockGate {
                    MessengerRoot(
                        requestedChat = requestedChat,
                        onChatOpened = { requestedChat = null },
                        shared = shared,
                        onSharedDone = { shared = null }
                    )
                }
            }
        }
    }

    @Deprecated("A rendszer ezen keresztül indítja a választókat")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        AppLock.picking()
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    @Deprecated("A szkenner ezen keresztül indul")
    override fun startIntentSenderForResult(
        intent: IntentSender,
        requestCode: Int,
        fillInIntent: Intent?,
        flagsMask: Int,
        flagsValues: Int,
        extraFlags: Int,
        options: Bundle?
    ) {
        AppLock.picking()
        @Suppress("DEPRECATION")
        super.startIntentSenderForResult(
            intent, requestCode, fillInIntent, flagsMask, flagsValues, extraFlags, options
        )
    }

    override fun onStart() {
        super.onStart()
        AppLock.shown()
    }

    override fun onStop() {
        super.onStop()
        AppLock.hidden()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Notifier.EXTRA_CHAT)?.let { requestedChat = it }
        sharedContent(this, intent)?.let { shared = it }
    }
}
