package caravan.water.meter

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Busy { NONE, REFRESHING, RESETTING }

data class MeterState(
    val address: String? = null,
    val reading: Reading? = null,
    /** When [reading] was taken, epoch ms. */
    val readAt: Long = 0,
    /** Message from the last failed attempt, if it failed after [readAt]. */
    val error: String? = null,
    val errorAt: Long = 0,
    val busy: Busy = Busy.NONE,
) {
    val hasMeter: Boolean get() = address != null
    val stale: Boolean get() = error != null && errorAt >= readAt
}

/** Last known state, persisted so widgets can render without connecting. */
object MeterStore {
    private const val PREFS = "meter"
    private val state = MutableStateFlow(MeterState())
    @Volatile private var loaded = false

    fun flow(context: Context): StateFlow<MeterState> {
        load(context)
        return state.asStateFlow()
    }

    fun current(context: Context): MeterState {
        load(context)
        return state.value
    }

    @Synchronized
    private fun load(context: Context) {
        if (loaded) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val reading = if (p.contains("capacity")) {
            Reading(p.getLong("capacity", 0), p.getLong("used", 0), p.getInt("battery", 0), p.getBoolean("litres", true))
        } else null
        state.value = MeterState(
            address = p.getString("address", null),
            reading = reading,
            readAt = p.getLong("readAt", 0),
            error = p.getString("error", null),
            errorAt = p.getLong("errorAt", 0),
        )
        loaded = true
    }

    @Synchronized
    fun update(context: Context, change: (MeterState) -> MeterState) {
        load(context)
        val next = change(state.value)
        val r = next.reading
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (next.address != null) putString("address", next.address) else remove("address")
            if (r != null) {
                putLong("capacity", r.capacity)
                putLong("used", r.used)
                putInt("battery", r.batteryRaw)
                putBoolean("litres", r.litres)
            } else {
                remove("capacity"); remove("used"); remove("battery"); remove("litres")
            }
            putLong("readAt", next.readAt)
            if (next.error != null) putString("error", next.error) else remove("error")
            putLong("errorAt", next.errorAt)
            // busy is in-memory only: a process restart means nothing is running.
            apply()
        }
        state.value = next
    }
}
