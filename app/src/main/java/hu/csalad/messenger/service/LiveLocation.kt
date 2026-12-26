package hu.csalad.messenger.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import hu.csalad.messenger.R
import hu.csalad.messenger.data.Repo

/** Élő helymegosztás: a lejáratig frissíti a küldött üzenetben a helyet. */
class LiveLocationService : Service() {
    /** A megosztások: üzenet azonosítója → (csevegés, lejárat). */
    private val shares = mutableMapOf<String, Pair<String, Long>>()
    private val handler = Handler(Looper.getMainLooper())
    private var isListening = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            prune()
            shares.forEach { (id, share) ->
                Repo.moveLiveLocation(share.first, id, location.latitude, location.longitude)
            }
        }

        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private val expire = Runnable { prune() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            shares.forEach { (id, share) -> Repo.endLiveLocation(share.first, id) }
            stopSelf()
            return START_NOT_STICKY
        }
        val chat = intent?.getStringExtra(CHAT)
        val message = intent?.getStringExtra(MESSAGE)
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (chat == null || message == null || !granted) {
            stopSelf()
            return START_NOT_STICKY
        }
        shares[message] = chat to intent.getLongExtra(UNTIL, 0)
        show()
        listen()
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, shares.values.minOf { it.second } - System.currentTimeMillis() + 500)
        return START_NOT_STICKY
    }

    private fun prune() {
        val now = System.currentTimeMillis()
        shares.entries.removeAll { it.value.second <= now }
        if (shares.isEmpty()) {
            stopSelf()
        } else {
            handler.removeCallbacks(expire)
            handler.postDelayed(expire, shares.values.minOf { it.second } - now + 500)
        }
    }

    private fun show() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Élő helymegosztás", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, LiveLocationService::class.java).setAction(STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Megosztod az élő helyzetedet")
            .addAction(R.drawable.ic_notification, "Leállítás", stop)
            .setOngoing(true)
            .build()
        val type = if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, ID, notification, type)
    }

    @SuppressLint("MissingPermission") // Az indítás előtt ellenőrizve
    private fun listen() {
        if (isListening) return
        isListening = true
        val manager = getSystemService(LocationManager::class.java)
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            runCatching {
                manager.requestLocationUpdates(provider, 30_000L, 15f, listener, Looper.getMainLooper())
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(expire)
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "elo_hely"
        private const val ID = 7
        private const val STOP = "stop"
        private const val CHAT = "chat"
        private const val MESSAGE = "uzenet"
        private const val UNTIL = "lejarat"

        fun start(context: Context, chatId: String, messageId: String, until: Long) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, LiveLocationService::class.java)
                    .putExtra(CHAT, chatId).putExtra(MESSAGE, messageId).putExtra(UNTIL, until)
            )
        }
    }
}
