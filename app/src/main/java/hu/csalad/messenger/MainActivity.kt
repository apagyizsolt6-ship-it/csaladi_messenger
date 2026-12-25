package hu.csalad.messenger

import android.content.Intent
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

class MainActivity : ComponentActivity() {
    /** Értesítésből megnyitandó csevegés. */
    private var requestedChat by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            requestedChat = intent.getStringExtra(Notifier.EXTRA_CHAT)
        }
        setContent {
            MessengerTheme {
                MessengerRoot(
                    requestedChat = requestedChat,
                    onChatOpened = { requestedChat = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Notifier.EXTRA_CHAT)?.let { requestedChat = it }
    }
}
