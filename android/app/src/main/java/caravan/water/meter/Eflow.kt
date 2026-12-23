package caravan.water.meter

import java.util.UUID

/**
 * The eFlow / Topargee H2F-BT wire protocol. See docs/specifications/eflow-ble-protocol.md.
 * Pure functions only, so it is unit-testable off-device.
 */
object Eflow {
    const val MANUFACTURER_ID = 0xACBC

    val SERVICE: UUID = uuid16(0xFFF0)
    val WRITE: UUID = uuid16(0xFFF1)
    val NOTIFY: UUID = uuid16(0xFFF4)
    val CCCD: UUID = uuid16(0x2902)

    const val HEADER = 0x5A
    const val FRAME_LEN = 20

    const val CMD_PULSE_UNIT = 0xC2
    const val CMD_CAPACITY = 0xC3
    const val CMD_USED = 0xC7
    const val CMD_BATTERY = 0xC8

    const val CONSUMPTION_ONLY = 999_999L

    private val LITRE_CONSTANTS = setOf(0x2EE, 0x0FA, 0x238, 0x5F6, 0x14A, 0x041)

    private fun uuid16(short: Int): UUID =
        UUID.fromString(String.format("0000%04x-0000-1000-8000-00805f9b34fb", short))

    fun checksum(bytes: ByteArray, length: Int = bytes.size): Int {
        var c = 0
        for (i in 0 until length) c = c xor (bytes[i].toInt() and 0xFF)
        return c
    }

    /** 20-byte frame: 5A cmd rw [len data...], FF padding, XOR of bytes 0..18 last. */
    fun frame(cmd: Int, write: Boolean = false, data: ByteArray? = null): ByteArray {
        val out = ByteArray(FRAME_LEN) { 0xFF.toByte() }
        var n = 0
        out[n++] = HEADER.toByte()
        out[n++] = cmd.toByte()
        out[n++] = (if (write) 1 else 0).toByte()
        if (data != null) {
            require(data.size <= FRAME_LEN - 5) { "payload too long" }
            out[n++] = data.size.toByte()
            data.copyInto(out, n)
        }
        out[FRAME_LEN - 1] = checksum(out, FRAME_LEN - 1).toByte()
        return out
    }

    fun isReplyTo(reply: ByteArray, cmd: Int): Boolean =
        reply.size >= 8 && (reply[0].toInt() and 0xFF) == HEADER && (reply[1].toInt() and 0xFF) == cmd

    fun u32(reply: ByteArray): Long {
        var v = 0L
        for (i in 4 until 8) v = (v shl 8) or (reply[i].toLong() and 0xFF)
        return v
    }

    fun u16(reply: ByteArray): Int =
        ((reply[4].toInt() and 0xFF) shl 8) or (reply[5].toInt() and 0xFF)

    /** The app compares the last three hex digits of the C2 constant; 0x1718 is the H34 gallon one. */
    fun isLitres(pulseConstant: Long): Boolean =
        pulseConstant != 0x1718L && (pulseConstant and 0xFFF).toInt() in LITRE_CONSTANTS

    fun resetUsedFrame(): ByteArray = frame(CMD_USED, write = true, data = ByteArray(4))
}

data class Reading(
    val capacity: Long,
    val used: Long,
    val batteryRaw: Int,
    val litres: Boolean,
) {
    val consumptionOnly: Boolean get() = capacity == Eflow.CONSUMPTION_ONLY
    val remaining: Long get() = (capacity - used).coerceAtLeast(0)

    /** 0..100, computed in floating point (the official app uses integer division and shows 0%). */
    val percent: Int
        get() = if (consumptionOnly || capacity <= 0) 0 else Math.round(100.0 * remaining / capacity).toInt()

    /** True at or below 25% of the tank (50 L of 200 counts as low). */
    val isLow: Boolean get() = !consumptionOnly && capacity > 0 && remaining * 100 <= capacity * LOW_PERCENT

    /** Thresholds from the official app: >=500 good, >=445 ok, else low. */
    val battery: String
        get() = when {
            batteryRaw >= 500 -> "Good"
            batteryRaw >= 445 -> "OK"
            else -> "Low"
        }

    val unit: String get() = if (litres) "L" else "gal"

    companion object {
        const val LOW_PERCENT = 25
    }
}
