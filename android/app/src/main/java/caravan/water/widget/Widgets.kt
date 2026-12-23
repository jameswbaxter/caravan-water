package caravan.water.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateUtils
import android.text.style.RelativeSizeSpan
import android.widget.RemoteViews
import caravan.water.R
import caravan.water.meter.Busy
import caravan.water.meter.MeterState
import caravan.water.meter.MeterStore
import caravan.water.meter.MeterWork
import caravan.water.ui.MainActivity
import caravan.water.ui.ResetConfirmActivity
import java.text.DateFormat

private const val INK = 0xFF0E2A33.toInt()
private const val MUTED = 0xFF4A626B.toInt()
private const val LOW_INK = 0xFF8A3410.toInt()
private const val FILL = 0xFF2B8FBF.toInt()
private const val LOW_FILL = 0xFFC2541A.toInt()

enum class WidgetSize(val layout: Int) {
    SMALL(R.layout.widget_small),
    SQUARE(R.layout.widget_square),
    WIDE(R.layout.widget_wide),
    STRIP(R.layout.widget_strip),
}

abstract class WaterWidget(private val size: WidgetSize) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = Widgets.render(context, size, MeterStore.current(context))
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    override fun onEnabled(context: Context) {
        MeterWork.scheduleHourly(context)
    }
}

class SmallWaterWidget : WaterWidget(WidgetSize.SMALL)
class SquareWaterWidget : WaterWidget(WidgetSize.SQUARE)
class WideWaterWidget : WaterWidget(WidgetSize.WIDE)
class StripWaterWidget : WaterWidget(WidgetSize.STRIP)

/** Tapping the reading on a widget refreshes now. */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MeterWork.refreshNow(context)
    }
}

object Widgets {
    private val providers = mapOf(
        SmallWaterWidget::class.java to WidgetSize.SMALL,
        SquareWaterWidget::class.java to WidgetSize.SQUARE,
        WideWaterWidget::class.java to WidgetSize.WIDE,
        StripWaterWidget::class.java to WidgetSize.STRIP,
    )

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val state = MeterStore.current(context)
        for ((cls, size) in providers) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isEmpty()) continue
            val views = render(context, size, state)
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }

    fun render(context: Context, size: WidgetSize, state: MeterState): RemoteViews {
        val v = RemoteViews(context.packageName, size.layout)
        val r = state.reading
        val low = r?.isLow == true && !state.stale
        val pct = r?.percent ?: 0

        // Number: "71 L", with the unit smaller.
        val number = if (r == null) "–" else {
            val n = if (r.consumptionOnly) r.used else r.remaining
            val s = SpannableString("$n ${r.unit}")
            s.setSpan(RelativeSizeSpan(0.45f), s.length - r.unit.length - 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s
        }
        v.setTextViewText(R.id.number, number)

        val time = if (state.readAt > 0) {
            DateUtils.formatSameDayTime(state.readAt, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT)
                .toString()
        } else ""

        val label = when {
            state.address == null -> "Open app to pair"
            size == WidgetSize.STRIP -> when {
                state.busy == Busy.RESETTING -> "Resetting…"
                state.busy == Busy.REFRESHING -> "Updating…"
                state.stale && state.readAt > 0 -> "No signal · last $time"
                state.stale -> "No signal"
                state.readAt > 0 -> "Updated $time"
                else -> "Not read yet"
            }
            state.busy == Busy.RESETTING -> "Resetting…"
            state.busy == Busy.REFRESHING -> "Updating…"
            state.stale -> "Last known"
            low -> "Low water"
            size == WidgetSize.WIDE -> "Fresh water"
            else -> "Water left"
        }
        val subtitle = when {
            r == null -> "Tap to read"
            size == WidgetSize.STRIP && r.consumptionOnly -> "used so far"
            size == WidgetSize.STRIP -> "of ${r.capacity} ${r.unit} · $pct%"
            state.stale -> "$time · no signal"
            r.consumptionOnly -> "used · $time"
            size == WidgetSize.WIDE -> "of ${r.capacity} ${r.unit} · ${r.used} ${r.unit} used · $time"
            else -> "of ${r.capacity} ${r.unit} · $pct%"
        }
        v.setTextViewText(R.id.label, label)
        v.setTextViewText(R.id.subtitle, subtitle)

        val ink = when {
            state.stale -> MUTED
            low -> LOW_INK
            else -> INK
        }
        v.setTextColor(R.id.number, ink)
        v.setTextColor(R.id.label, if (low) LOW_INK else MUTED)
        v.setTextColor(R.id.subtitle, if (low) LOW_INK else MUTED)
        v.setInt(
            R.id.root, "setBackgroundResource",
            when {
                state.stale -> R.drawable.widget_bg_stale
                low -> R.drawable.widget_bg_low
                else -> R.drawable.widget_bg
            },
        )
        val resetBg = when {
            size == WidgetSize.WIDE && low -> R.drawable.button_pill_low
            size == WidgetSize.WIDE -> R.drawable.button_pill
            low -> R.drawable.button_round_low
            else -> R.drawable.button_round
        }
        v.setInt(R.id.reset, "setBackgroundResource", resetBg)

        if (size == WidgetSize.WIDE) {
            v.setImageViewResource(R.id.tank_fill, if (low) R.drawable.tank_fill_low else R.drawable.tank_fill)
            v.setInt(R.id.tank_fill, "setImageLevel", pct * 100) // ClipDrawable: 0..10000
        } else {
            v.setProgressBar(R.id.bar, 100, pct, false)
            v.setColorStateList(R.id.bar, "setProgressTintList", ColorStateList.valueOf(if (low) LOW_FILL else FILL))
        }

        // Tap reading -> refresh now. Tap the drop / "Tank refilled" -> confirm reset.
        val refresh = PendingIntent.getBroadcast(
            context, 0, Intent(context, WidgetRefreshReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val openApp = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val reset = PendingIntent.getActivity(
            context, 2,
            Intent(context, ResetConfirmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        v.setOnClickPendingIntent(R.id.root, if (state.address == null) openApp else refresh)
        v.setOnClickPendingIntent(R.id.label, openApp)
        v.setOnClickPendingIntent(R.id.reset, if (state.address == null) openApp else reset)
        return v
    }
}
