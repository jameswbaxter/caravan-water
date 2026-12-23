package caravan.water.meter

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Frames come from the official app's command strings and from a real H22 meter (2026-12-22). */
class EflowTest {
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private val capacity = hex("5ac30104000000c8ffffffffffffffffffffffab")
    private val used = hex("5ac7010400000081ffffffffffffffffffffffe6")
    private val pulse = hex("5ac20104000000faffffffffffffffffffffff98")
    private val battery = hex("5ac8000201ffffffffffffffffffffffffffff92")

    @Test fun readFramesMatchApp() {
        assertArrayEquals(hex("5ac300ffffffffffffffffffffffffffffffff99"), Eflow.frame(Eflow.CMD_CAPACITY))
        assertArrayEquals(hex("5ac700ffffffffffffffffffffffffffffffff9d"), Eflow.frame(Eflow.CMD_USED))
        assertArrayEquals(hex("5ac800ffffffffffffffffffffffffffffffff92"), Eflow.frame(Eflow.CMD_BATTERY))
    }

    @Test fun resetFrameMatchesApp() {
        val body = hex("5ac7010400000000ffffffffffffffffffffff")
        val expected = body + byteArrayOf(Eflow.checksum(body).toByte())
        assertArrayEquals(expected, Eflow.resetUsedFrame())
    }

    @Test fun decodesCapturedReplies() {
        assertTrue(Eflow.isReplyTo(capacity, Eflow.CMD_CAPACITY))
        assertFalse(Eflow.isReplyTo(capacity, Eflow.CMD_USED))
        assertEquals(200L, Eflow.u32(capacity))
        assertEquals(129L, Eflow.u32(used))
        assertTrue(Eflow.isLitres(Eflow.u32(pulse)))
        assertEquals(511, Eflow.u16(battery))
    }

    @Test fun readingMaths() {
        val r = Reading(capacity = 200, used = 129, batteryRaw = 511, litres = true)
        assertEquals(71L, r.remaining)
        assertEquals(36, r.percent)
        assertFalse(r.isLow)
        assertEquals("Good", r.battery)
        assertTrue(Reading(200, 160, 400, true).isLow)
        assertTrue(Reading(200, 150, 400, true).isLow)   // exactly 25%: 50 L of 200
        assertFalse(Reading(200, 149, 400, true).isLow)  // 51 L
        assertEquals(0L, Reading(200, 250, 400, true).remaining)
    }

    @Test fun unitTable() {
        assertTrue(Eflow.isLitres(0x5F6))
        assertFalse(Eflow.isLitres(0x1718))
        assertFalse(Eflow.isLitres(0xB16))
    }

    @Test fun lowWaterAlertFiresOnceAndRearms() {
        assertEquals(LowWaterAlert.Action.NOTIFY, LowWaterAlert.decide(isLow = true, alreadyNotified = false))
        assertEquals(LowWaterAlert.Action.NONE, LowWaterAlert.decide(isLow = true, alreadyNotified = true))
        assertEquals(LowWaterAlert.Action.REARM, LowWaterAlert.decide(isLow = false, alreadyNotified = true))
        assertEquals(LowWaterAlert.Action.NONE, LowWaterAlert.decide(isLow = false, alreadyNotified = false))
    }
}
