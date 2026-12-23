package caravan.water.meter

import android.content.Context
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One successful read: when, and the meter's used counter at that moment. */
data class Sample(val at: Long, val used: Long)

data class DayUsage(val date: LocalDate, val litres: Long, val hasData: Boolean)

/**
 * Daily usage from the used counter (CW-DR-0004). Pure, so it is unit tested.
 *
 * Between two consecutive samples the water used is the rise of the counter. A counter
 * that went down was reset in between, so the water used is what it has counted since
 * the reset (its new value). Each amount is put on the local date of the later sample.
 */
object UsageHistory {
    fun daily(samples: List<Sample>, today: LocalDate, days: Int, zone: ZoneId): List<DayUsage> {
        val totals = HashMap<LocalDate, Long>()
        val seen = HashSet<LocalDate>()
        val sorted = samples.sortedBy { it.at }
        sorted.forEach { seen += dateOf(it.at, zone) }
        sorted.zipWithNext { a, b ->
            val used = if (b.used >= a.used) b.used - a.used else b.used
            val day = dateOf(b.at, zone)
            totals[day] = (totals[day] ?: 0) + used
        }
        return (days - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            DayUsage(d, totals[d] ?: 0, d in seen)
        }
    }

    /** Average over the days that have readings, or null when none do. */
    fun average(days: List<DayUsage>): Double? {
        val withData = days.filter { it.hasData }
        return if (withData.isEmpty()) null else withData.sumOf { it.litres }.toDouble() / withData.size
    }

    private fun dateOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
}

/** Append-only log of reads, `epochMs,used` per line, trimmed to the last 120 days. */
object UsageLog {
    private const val FILE = "readings.csv"
    private const val KEEP_MS = 120L * 24 * 3600 * 1000

    @Synchronized
    fun append(context: Context, sample: Sample) {
        val f = File(context.filesDir, FILE)
        f.appendText("${sample.at},${sample.used}\n")
        if (f.length() > 200_000) trim(f, sample.at)
    }

    @Synchronized
    fun read(context: Context): List<Sample> {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { line ->
            val parts = line.split(',')
            if (parts.size != 2) null else {
                val at = parts[0].toLongOrNull()
                val used = parts[1].toLongOrNull()
                if (at == null || used == null) null else Sample(at, used)
            }
        }
    }

    private fun trim(f: File, now: Long) {
        val keep = f.readLines().filter { (it.substringBefore(',').toLongOrNull() ?: 0) > now - KEEP_MS }
        f.writeText(keep.joinToString("\n", postfix = "\n"))
    }
}
