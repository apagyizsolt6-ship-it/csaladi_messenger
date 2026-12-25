package hu.csalad.messenger.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

/** Egyszeri helymeghatározás; csak akkor fut, amikor valaki elküldi a helyét. */
object CurrentLocation {

    /** Null, ha a helymeghatározás ki van kapcsolva, vagy nem jött adat. */
    @SuppressLint("MissingPermission") // Az engedélyt a hívó kéri el
    suspend fun get(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null

        var best: Location? = null
        val accurate = withTimeoutOrNull(15_000) {
            callbackFlow<Location> {
                // Régi Androidon mind a négy metódus kell, ezért nem lambda
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        trySend(location)
                    }

                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(
                        provider: String?,
                        status: Int,
                        extras: Bundle?
                    ) = Unit
                }
                providers.forEach { provider ->
                    // Csak körülbelüli engedélynél a GPS SecurityExceptiont dobhat
                    runCatching {
                        manager.requestLocationUpdates(
                            provider, 0L, 0f, listener, Looper.getMainLooper()
                        )
                    }
                }
                awaitClose { manager.removeUpdates(listener) }
            }.firstOrNull { location ->
                val previous = best
                if (previous == null || location.accuracy < previous.accuracy) best = location
                location.accuracy <= 50f
            }
        }
        return accurate ?: best
    }
}
