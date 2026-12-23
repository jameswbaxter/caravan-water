package caravan.water.meter

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import caravan.water.widget.Widgets
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The one place that talks to the meter. A process-wide lock keeps app, widgets and jobs from colliding. */
object MeterRepository {
    private val lock = Mutex()

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(context: Context) = run(context, Busy.REFRESHING) { client, address ->
        client.read(address)
    }

    suspend fun reset(context: Context) = run(context, Busy.RESETTING) { client, address ->
        client.resetUsed(address)
    }

    private suspend fun run(
        context: Context,
        busy: Busy,
        op: suspend (MeterClient, String) -> Reading,
    ): Boolean = lock.withLock {
        val app = context.applicationContext
        val address = MeterStore.current(app).address ?: return false
        if (!hasPermission(app)) {
            fail(app, "Bluetooth permission needed. Open the app to allow it.")
            return false
        }
        MeterStore.update(app) { it.copy(busy = busy) }
        Widgets.updateAll(app)
        try {
            val reading = op(MeterClient(app), address)
            val now = System.currentTimeMillis()
            UsageLog.append(app, Sample(now, reading.used))
            LowWaterAlert.check(app, reading)
            MeterStore.update(app) {
                it.copy(reading = reading, readAt = now, error = null, busy = Busy.NONE)
            }
            true
        } catch (e: Exception) {
            val what = if (busy == Busy.RESETTING) "Reset failed" else "No signal"
            fail(app, "$what: ${e.message ?: "meter not reachable"}")
            false
        } finally {
            if (MeterStore.current(app).busy != Busy.NONE) MeterStore.update(app) { it.copy(busy = Busy.NONE) }
            Widgets.updateAll(app)
        }
    }

    private fun fail(context: Context, message: String) {
        MeterStore.update(context) {
            it.copy(error = message, errorAt = System.currentTimeMillis(), busy = Busy.NONE)
        }
    }
}
