package id.my.mqdd.mhealth

import android.content.Context
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Wallpaper colors on Android 12+, the Material baseline (the Figma palette) before that. Widgets use it too. */
fun colorScheme(context: Context, dark: Boolean): ColorScheme = when {
    Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    dark -> darkColorScheme()
    else -> lightColorScheme()
}

private val CardShape = RoundedCornerShape(24.dp)

@Composable
fun SectionCard(modifier: Modifier = Modifier, gap: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(gap),
    content = content,
)

@Composable
fun CardTitle(title: String, subtitle: String?, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Icon badge + title + subtitle + optional trailing content. */
@Composable
fun CardHeader(@DrawableRes icon: Int, badge: Color, tint: Color, title: String, subtitle: String?, trailing: @Composable RowScope.() -> Unit = {}) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(badge), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(24.dp), tint = tint)
        }
        CardTitle(title, subtitle, Modifier.weight(1f))
        trailing()
    }

@Composable
fun Chip(text: String, container: Color, content: Color) = Text(
    text,
    Modifier.clip(RoundedCornerShape(8.dp)).background(container).padding(horizontal = 12.dp, vertical = 6.dp),
    style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1,
)

@Composable
fun StatTile(@DrawableRes icon: Int, value: String, label: String, tint: Color, modifier: Modifier = Modifier) = Column(
    modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    Icon(painterResource(icon), null, Modifier.size(24.dp), tint = tint)
    Spacer(Modifier.height(4.dp))
    // A third of a phone is ~85dp of text: "312 kkal" at 22sp does not always fit, so it shrinks instead of clipping.
    BasicText(
        value, style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface), maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize),
    )
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
}

/** Tiles share the height of the tallest, so a label that wraps does not make the row ragged. */
@Composable
fun StatRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** Ring progress; the stroke is 7% of the size like the Figma ring. */
@Composable
fun Ring(progress: Float, size: Dp, track: Color, color: Color, content: @Composable () -> Unit) =
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = this.size.width * 0.07f
            val inset = w / 2
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            if (progress > 0f) drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }

/** Horizontal stacked bar with 2dp gaps between parts. */
@Composable
fun StageBar(parts: List<Pair<Float, Color>>, height: Dp, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        parts.filter { it.first > 0f }.forEach { (w, c) -> Box(Modifier.weight(w).height(height).background(c)) }
    }

@Composable
fun LegendDot(color: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

data class Bar(val label: String, val value: Long, val valueLabel: String?, val strong: Boolean, val current: Boolean)

/**
 * Vertical bars with a dashed goal line. Strong bars use primary, others primary container;
 * the current bar has a bold label.
 */
@Composable
fun BarChart(
    bars: List<Bar>, goal: Long, strong: Color, weak: Color, modifier: Modifier = Modifier, plotHeight: Dp = 143.dp,
    onBarClick: ((Int) -> Unit)? = null,
) {
    val max = maxOf(goal, bars.maxOfOrNull { it.value } ?: 0L, 1L).toFloat()
    val outline = MaterialTheme.colorScheme.outline
    val thin = bars.size > 10
    Box(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().align(Alignment.BottomStart), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            bars.forEachIndexed { i, b ->
                // Each bar owns an equal slot, so even a 6dp bar in the month view has a full-width tap area.
                val slot = Modifier.weight(1f).then(if (onBarClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable { onBarClick(i) } else Modifier)
                Column(slot, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (b.valueLabel != null) Text(
                        b.valueLabel, style = MaterialTheme.typography.labelSmall,
                        color = if (b.current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                    val h = (plotHeight * (b.value / max)).coerceAtLeast(if (b.value > 0) 4.dp else 2.dp)
                    Box(
                        Modifier.width(if (thin) 6.dp else 32.dp).height(h)
                            .clip(RoundedCornerShape(topStart = if (thin) 3.dp else 8.dp, topEnd = if (thin) 3.dp else 8.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(if (b.strong) strong else weak)
                    )
                    Text(
                        b.label, Modifier.height(20.dp).wrapContentWidth(unbounded = true), maxLines = 1, textAlign = TextAlign.Center,
                        style = if (b.current) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                        fontWeight = if (b.current) FontWeight.Medium else null,
                        color = if (b.current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Goal line, measured from the bottom of the plot (above the 20dp day label + 6dp gap).
        if (goal > 0) Canvas(Modifier.fillMaxWidth().height(plotHeight + 26.dp).align(Alignment.BottomStart)) {
            val y = size.height - 26.dp.toPx() - plotHeight.toPx() * (goal / max)
            drawLine(outline, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
        }
    }
}

@Composable
fun Legend(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
fun LegendSquare(color: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
