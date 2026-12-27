package hu.csalad.messenger

import hu.csalad.messenger.data.Nicknames
import hu.csalad.messenger.data.Scheduled
import android.app.Application
import hu.csalad.messenger.call.Calls
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.ui.AppLock
import hu.csalad.messenger.service.Notifier

class MessengerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        Notifier.createChannels(this)
        Look.load(this)
        Options.load(this)
        Nicknames.load(this)
        Scheduled.load(this)
        AppLock.load(this)
        Calls.createChannel(this)
    }
}
