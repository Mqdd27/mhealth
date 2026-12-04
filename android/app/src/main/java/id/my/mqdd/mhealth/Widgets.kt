package id.my.mqdd.mhealth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Widgets {
    /** Redraws every placed widget from the current data. Cheap when none are placed. */
    suspend fun refresh(context: Context) {
        StepsWidget().updateAll(context)
        SleepWidget().updateAll(context)
        SummaryWidget().updateAll(context)
        StripWidget().updateAll(context)
    }
}

/** Shared base: loads the snapshot, applies the theme, opens the app on tap. */
abstract class MhWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = withContext(Dispatchers.IO) { loadSnapshot(context) }
        provideContent { GlanceTheme { Content(s) } }
    }

    @Composable abstract fun Content(s: Snapshot)
}

class StepsWidget : MhWidget() {
    @Composable override fun Content(s: Snapshot) = StepsTile(s, GlanceModifier.fillMaxSize().open().cornerRadius(24.dp), big = true)
}

class SleepWidget : MhWidget() {
    @Composable override fun Content(s: Snapshot) = SleepTile(s, GlanceModifier.fillMaxSize().open().cornerRadius(24.dp))
}

class SummaryWidget : MhWidget() {
    @Composable override fun Content(s: Snapshot) = Row(
        GlanceModifier.fillMaxSize().open().cornerRadius(28.dp).background(GlanceTheme.colors.widgetBackground).padding(8.dp),
    ) {
        StepsTile(s, GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(20.dp), big = false)
        Spacer(GlanceModifier.width(8.dp))
        SleepTile(s, GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(20.dp))
    }
}

class StripWidget : MhWidget() {
    @Composable override fun Content(s: Snapshot) {
        val c = LocalContext.current
        val night = s.lastNight
        Row(
            GlanceModifier.fillMaxSize().open().cornerRadius(40.dp).background(GlanceTheme.colors.widgetBackground).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StripHalf(
                R.drawable.ic_walk, GlanceTheme.colors.primaryContainer, GlanceTheme.colors.onPrimaryContainer, GlanceTheme.colors.primary,
                fmtInt(s.stepsToday), c.getString(R.string.unit_steps), s.progress, GlanceModifier.defaultWeight(),
            )
            Box(GlanceModifier.width(1.dp).height(40.dp).background(GlanceTheme.colors.outline)) {}
            StripHalf(
                R.drawable.ic_bedtime, GlanceTheme.colors.tertiaryContainer, GlanceTheme.colors.onTertiaryContainer, GlanceTheme.colors.tertiary,
                night?.let { fmtDuration(c, it.asleepMinutes) } ?: "–", c.getString(R.string.unit_sleep),
                night?.let { (it.asleepMinutes.toFloat() / s.sleepGoalMin).coerceIn(0f, 1f) } ?: 0f, GlanceModifier.defaultWeight(),
            )
        }
    }
}

class StepsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = StepsWidget() }
class SleepWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = SleepWidget() }
class SummaryWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = SummaryWidget() }
class StripWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = StripWidget() }

// ---------- tiles ----------

private fun GlanceModifier.open() = clickable(actionStartActivity<MainActivity>())

@Composable
private fun Label(text: String, color: ColorProvider, size: TextUnit = 12.sp, bold: Boolean = false) =
    Text(text, style = TextStyle(color = color, fontSize = size, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal), maxLines = 1)

@Composable
private fun TileHeader(icon: Int, title: String, color: ColorProvider) = Row(verticalAlignment = Alignment.CenterVertically) {
    Image(ImageProvider(icon), null, GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(color))
    Spacer(GlanceModifier.width(6.dp))
    Label(title, color, 14.sp, bold = true)
}

/** Big: ring with the count inside (2×2). Small: ring with % beside the count (half of 4×2). */
@Composable
private fun StepsTile(s: Snapshot, modifier: GlanceModifier, big: Boolean) {
    val c = LocalContext.current
    val fg = GlanceTheme.colors.onPrimaryContainer
    Column(modifier.background(GlanceTheme.colors.primaryContainer).padding(14.dp)) {
        TileHeader(R.drawable.ic_walk, c.getString(R.string.widget_steps), fg)
        Spacer(GlanceModifier.defaultWeight())
        if (big) {
            Box(GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                WidgetRing(92.dp, s.progress, GlanceTheme.colors.primary)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(fmtInt(s.stepsToday), fg, 22.sp)
                    Label(c.getString(R.string.unit_steps), fg, 11.sp)
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Box(GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Label(c.getString(R.string.pct_of, pct(s.stepsToday, s.stepGoal), fmtInt(s.stepGoal.toLong())), fg, 12.sp, bold = true)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    WidgetRing(56.dp, s.progress, GlanceTheme.colors.primary)
                    Label("${pct(s.stepsToday, s.stepGoal)}%", fg, 12.sp)
                }
                Spacer(GlanceModifier.width(12.dp))
                Column {
                    Label(fmtInt(s.stepsToday), fg, 22.sp)
                    Label("/ " + fmtInt(s.stepGoal.toLong()), fg, 11.sp)
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Label(
                c.getString(R.string.unit_km, fmtKm(s.km(s.stepsToday))) + " · " + c.getString(R.string.unit_kcal, fmtInt(s.kcal(s.stepsToday))),
                fg, 11.sp,
            )
        }
    }
}

@Composable
private fun SleepTile(s: Snapshot, modifier: GlanceModifier) {
    val c = LocalContext.current
    val fg = GlanceTheme.colors.onTertiaryContainer
    val night = s.lastNight
    Column(modifier.background(GlanceTheme.colors.tertiaryContainer).padding(14.dp)) {
        TileHeader(R.drawable.ic_bedtime, c.getString(R.string.widget_sleep), fg)
        Spacer(GlanceModifier.defaultWeight())
        if (night == null) {
            Label("–", fg, 28.sp)
            Label(c.getString(R.string.no_data), fg, 11.sp)
            Spacer(GlanceModifier.defaultWeight())
            return@Column
        }
        val score = sleepScore(night, s.sleepGoalMin)
        Label(fmtDuration(c, night.asleepMinutes), fg, 28.sp)
        Label(c.getString(R.string.score_chip, score, scoreName(c, score)), fg, 11.sp)
        Spacer(GlanceModifier.defaultWeight())
        // Tile width minus padding; in the 4×2 widget the tile is half the width minus the gaps.
        val size = LocalSize.current
        val w = if (size.width > 250.dp) (size.width - 16.dp - 8.dp) / 2 - 28.dp else size.width - 28.dp
        Image(ImageProvider(nightBar(c, night, w, 6.dp)), null, GlanceModifier.width(w).height(6.dp), colorFilter = ColorFilter.tint(fg))
        Spacer(GlanceModifier.height(8.dp))
        Label(fmtClock(night.start, s.zone) + " – " + fmtClock(night.end, s.zone), fg, 11.sp)
    }
}

@Composable
private fun StripHalf(
    icon: Int, badge: ColorProvider, badgeFg: ColorProvider, line: ColorProvider,
    value: String, unit: String, progress: Float, modifier: GlanceModifier,
) {
    val c = LocalContext.current
    Row(modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(44.dp).cornerRadius(22.dp).background(badge), contentAlignment = Alignment.Center) {
            Image(ImageProvider(icon), null, GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(badgeFg))
        }
        Spacer(GlanceModifier.width(10.dp))
        Column {
            Label(value, GlanceTheme.colors.onSurface, 15.sp, bold = true)
            Label(unit, GlanceTheme.colors.onSurfaceVariant, 11.sp)
            Spacer(GlanceModifier.height(4.dp))
            Image(ImageProvider(progressLine(c, 84.dp, 4.dp, progress)), null, GlanceModifier.width(84.dp).height(4.dp), colorFilter = ColorFilter.tint(line))
        }
    }
}

private fun scoreName(c: Context, score: Int) = c.getString(
    when {
        score >= 85 -> R.string.score_great
        score >= 70 -> R.string.score_good
        score >= 50 -> R.string.score_fair
        else -> R.string.score_poor
    }
)

// ---------- bitmaps ----------
// Glance has no canvas, so rings and bars are white bitmaps with alpha for the faint parts,
// tinted with a theme color. The tint follows dynamic color and dark mode like the rest of the widget.

private const val FAINT = 70

@Composable
private fun WidgetRing(size: Dp, progress: Float, color: ColorProvider) {
    val c = LocalContext.current
    Image(ImageProvider(ringBitmap(c, size, progress)), null, GlanceModifier.size(size), colorFilter = ColorFilter.tint(color))
}

private fun px(c: Context, d: Dp) = (d.value * c.resources.displayMetrics.density).toInt().coerceAtLeast(1)

private fun ringBitmap(c: Context, size: Dp, progress: Float): Bitmap {
    val n = px(c, size)
    val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val stroke = n * 0.07f
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = android.graphics.Color.WHITE }
    val r = RectF(stroke / 2, stroke / 2, n - stroke / 2, n - stroke / 2)
    Canvas(bmp).apply {
        p.alpha = FAINT; drawArc(r, 0f, 360f, false, p)
        if (progress > 0f) { p.alpha = 255; p.strokeCap = Paint.Cap.ROUND; drawArc(r, -90f, 360f * progress, false, p) }
    }
    return bmp
}

/** Rounded bar: [progress] solid, the rest faint. */
private fun progressLine(c: Context, width: Dp, height: Dp, progress: Float): Bitmap =
    segments(c, width, height, listOf(progress to 255, (1 - progress) to FAINT), gap = 0.dp)

/** The night in order: asleep solid, awake faint, 2dp apart. */
private fun nightBar(c: Context, night: Night, width: Dp, height: Dp): Bitmap {
    val parts = (night.asleep.map { it to 255 } + night.awake.map { it to FAINT })
        .sortedBy { it.first.start }.map { (span, a) -> span.minutes.toFloat() to a }
    return segments(c, width, height, parts, gap = 2.dp)
}

private fun segments(c: Context, width: Dp, height: Dp, parts: List<Pair<Float, Int>>, gap: Dp): Bitmap {
    val w = px(c, width)
    val h = px(c, height)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    val visible = parts.filter { it.first > 0f }
    val g = px(c, gap).toFloat().takeIf { gap > 0.dp } ?: 0f
    val total = visible.sumOf { it.first.toDouble() }.toFloat().takeIf { it > 0f } ?: return bmp
    val free = w - g * (visible.size - 1)
    val minW = h.toFloat() // awake breaks are often a few minutes; keep them visible
    var x = 0f
    // Clip to a pill so the ends are round like the design.
    canvas.clipPath(android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), h / 2f, h / 2f, android.graphics.Path.Direction.CW) })
    visible.forEachIndexed { i, (v, a) ->
        val segW = if (i == visible.lastIndex) w - x else maxOf(minW, free * v / total)
        p.alpha = a
        canvas.drawRect(x, 0f, (x + segW).coerceAtMost(w.toFloat()), h.toFloat(), p)
        x += segW + g
    }
    return bmp
}
