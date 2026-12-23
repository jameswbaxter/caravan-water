package caravan.water.meter

import android.annotation.SuppressLint
import android.companion.CompanionDeviceManager
import android.companion.CompanionDeviceService
import android.content.Context
import android.util.Log

/** Android wakes this when the paired meter comes into or goes out of Bluetooth range. */
class MeterPresenceService : CompanionDeviceService() {
    @Deprecated("Superseded in API 33, but the new callbacks call this one by default")
    override fun onDeviceAppeared(address: String) {
        Log.i("MeterPresence", "meter in range, refreshing")
        MeterWork.refreshNow(this)
    }

    @Deprecated("Superseded in API 33, but the new callbacks call this one by default")
    override fun onDeviceDisappeared(address: String) = Unit
}

object MeterPresence {
    /** Works only when the meter was paired through the companion dialog; a typed-in address can't be observed. */
    @SuppressLint("MissingPermission")
    fun startObserving(context: Context, address: String): Boolean = try {
        @Suppress("DEPRECATION")
        context.getSystemService(CompanionDeviceManager::class.java)?.startObservingDevicePresence(address)
        true
    } catch (e: Exception) {
        Log.w("MeterPresence", "can't observe $address: ${e.message}")
        false
    }
}
