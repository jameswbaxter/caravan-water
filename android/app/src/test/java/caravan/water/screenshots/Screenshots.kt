package caravan.water.screenshots

import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import caravan.water.R
import caravan.water.meter.DayUsage
import caravan.water.meter.MeterState
import caravan.water.meter.Reading
import caravan.water.ui.AppShell
import caravan.water.ui.AppTheme
import caravan.water.ui.Tab
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Renders the images in docs/images. Record with `./gradlew recordPaparazziDebug`, then copy
 * app/src/test/snapshots/images/ to docs/images/ (scripts/update-doc-images.sh does both).
 * Every value shown is sample data: no real meter, phone or person.
 */
class Screenshots {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, showSystemUi = false, maxPercentDifference = 0.1)

    private val readAt = LocalDate.of(2026, 12, 23).atTime(LocalTime.of(14, 5))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun state(used: Long) = MeterState(
        address = "AA:BB:CC:DD:EE:FF",
        reading = Reading(capacity = 200, used = used, batteryRaw = 511, litres = true),
        readAt = readAt,
    )

    private val history: List<DayUsage> = run {
        val today = LocalDate.of(2026, 12, 23)
        val litres = listOf(0, 0, 14, 22, 18, 9, 31, 26, 17, 12, 24, 19, 15, 11)
        litres.mapIndexed { i, l -> DayUsage(today.minusDays((13 - i).toLong()), l.toLong(), i >= 2) }
    }

    private fun shell(used: Long, tab: Tab) = paparazzi.snapshot {
        AppTheme { AppShell(state(used), history, {}, {}, {}, initialTab = tab) }
    }

    @Test fun water() = shell(used = 129, tab = Tab.WATER)
    @Test fun waterLow() = shell(used = 162, tab = Tab.WATER)
    @Test fun history() = shell(used = 129, tab = Tab.HISTORY)

    /** All four widgets on a home screen, as one image: the widgets as the app renders them. */
    @Test fun widgets() {
        val ctx = paparazzi.context
        val d = ctx.resources.displayMetrics.density
        fun px(dp: Int) = (dp * d).toInt()
        fun widget(layout: Int, wDp: Int, hDp: Int, low: Boolean = false): View {
            val v = paparazzi.inflate<View>(layout)
            v.findViewById<ImageView>(R.id.tank_fill)?.setImageLevel(3600)
            if (low) {
                val ink = 0xFF8A3410.toInt()
                v.setBackgroundResource(R.drawable.widget_bg_low)
                v.findViewById<TextView>(R.id.number)?.apply { text = "38 L"; setTextColor(ink) }
                v.findViewById<TextView>(R.id.subtitle)?.apply { text = "of 200 L · 19%"; setTextColor(ink) }
                v.findViewById<TextView>(R.id.label)?.apply { text = "Low water"; setTextColor(ink) }
                v.findViewById<ProgressBar>(R.id.bar)?.progress = 19
                v.findViewById<View>(R.id.reset)?.setBackgroundResource(R.drawable.button_round_low)
            }
            v.layoutParams = LinearLayout.LayoutParams(px(wDp), px(hDp)).apply { bottomMargin = px(16) }
            return v
        }
        fun row(vararg views: View) = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            views.forEachIndexed { i, v ->
                (v.layoutParams as LinearLayout.LayoutParams).marginStart = if (i == 0) 0 else px(16)
                addView(v)
            }
        }
        val screen = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(24), px(18), px(24))
            setBackgroundColor(0xFF1F3138.toInt())
            addView(widget(R.layout.widget_strip, 376, 84))
            addView(widget(R.layout.widget_wide, 376, 176))
            addView(row(widget(R.layout.widget_square, 180, 180), widget(R.layout.widget_square, 180, 180, low = true)))
            addView(widget(R.layout.widget_small, 180, 84))
        }
        paparazzi.snapshot(screen)
    }
}
