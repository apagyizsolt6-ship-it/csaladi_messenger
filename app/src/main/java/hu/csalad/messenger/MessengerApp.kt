package hu.csalad.messenger

import android.app.Application
import hu.csalad.messenger.call.Calls
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.service.Notifier

class MessengerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        Notifier.createChannels(this)
        Look.load(this)
        Calls.createChannel(this)
    }
}
