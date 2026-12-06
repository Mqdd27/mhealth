@file:OptIn(ExperimentalMaterial3Api::class)

package id.my.mqdd.mhealth

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

enum class Range { Day, Week, Month }

// ---------- shared bits ----------

@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    content = content,
)

@Composable
fun DetailBar(title: String, onBack: () -> Unit) = TopAppBar(
    title = { Text(title) },
    navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
)

@Composable
private fun RangePicker(range: Range, onChange: (Range) -> Unit) {
    val labels = listOf(R.string.range_day, R.string.range_week, R.string.range_month)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Range.entries.forEachIndexed { i, r ->
            SegmentedButton(
                selected = r == range, onClick = { onChange(r) },
                shape = SegmentedButtonDefaults.itemShape(i, Range.entries.size),
            ) { Text(stringResource(labels[i])) }
        }
    }
}

/** Big number with a label next to it on the same baseline. */
@Composable
private fun Hero(caption: String?, value: String, unit: String?, sub: String?) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    if (caption != null) Text(caption, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onSurface)
        if (unit != null) Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun scoreLabel(c: Context, score: Int) = c.getString(
    when {
        score >= 85 -> R.string.score_great
        score >= 70 -> R.string.score_good
        score >= 50 -> R.string.score_fair
        else -> R.string.score_poor
    }
)

/** "Thursday–Friday, 3–4 Dec" */
private fun nightDates(n: Night, zone: ZoneId): String {
    val a = n.start.atZone(zone).toLocalDate()
    val b = n.end.atZone(zone).toLocalDate()
    if (a == b) return pattern("EEEE, d MMM").format(b)
    val days = pattern("EEEE").format(a) + "–" + pattern("EEEE").format(b)
    return if (a.month == b.month) "$days, ${a.dayOfMonth}–${pattern("d MMM").format(b)}"
    else "$days, ${pattern("d MMM").format(a)} – ${pattern("d MMM").format(b)}"
}

private fun dateRange(a: LocalDate, b: LocalDate) = pattern("d MMM").format(a) + " – " + pattern("d MMM").format(b)

/** Average clock time across midnight: count from 18:00 so 23:30 and 00:30 average to 00:00. */
private fun avgClock(times: List<Instant>, zone: ZoneId): String? {
    if (times.isEmpty()) return null
    val mins = times.map { val t = it.atZone(zone); (t.hour * 60 + t.minute - 18 * 60 + 1440) % 1440 }
    val avg = (mins.average().roundToLong() + 18 * 60) % 1440
    return "%02d:%02d".format(avg / 60, avg % 60)
}

private fun hoursShort(c: Context, minutes: Long): String =
    c.getString(R.string.dur_short, java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(minutes / 60.0))

@Composable
private fun ProgressLine(progress: Float) = Box(
    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
) {
    Box(Modifier.fillMaxWidth(progress).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary))
}

@Composable
private fun Avatar(name: String) = Box(
    Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center,
) {
    val initial = name.firstOrNull()?.uppercase()
    if (initial != null) Text(initial, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
    else Icon(painterResource(R.drawable.ic_person), null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
}

@Composable
private fun Banner(text: String, action: String, onClick: () -> Unit) = SectionCard(gap = 12.dp) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    FilledTonalButton(onClick) { Text(action) }
}

// ---------- 01 · Ringkasan ----------

@Composable
fun HomeScreen(vm: MainViewModel, s: Snapshot, requestPermission: () -> Unit, openBattery: () -> Unit, openSleep: () -> Unit, openSteps: () -> Unit) = Page {
    val c = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(pattern("EEEE, d MMMM").format(s.today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (s.name.isBlank()) stringResource(R.string.hello_anon) else stringResource(R.string.hello, s.name.substringBefore(' ')),
                style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Avatar(s.name)
    }
    if (!vm.permission) Banner(stringResource(R.string.grant_banner), stringResource(R.string.steps_grant), requestPermission)
    else if (!vm.batteryUnrestricted) Banner(stringResource(R.string.battery_hint), stringResource(R.string.battery_button), openBattery)

    // Steps
    SectionCard(Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = openSteps)) {
        CardHeader(
            R.drawable.ic_walk, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer,
            stringResource(R.string.steps_title),
            s.updatedAt?.let { stringResource(R.string.steps_updated, fmtClock(it, s.zone)) } ?: stringResource(R.string.today),
        ) { Icon(painterResource(R.drawable.ic_schedule), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Ring(s.progress, 144.dp, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.primary) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(fmtInt(s.stepsToday), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("/ " + fmtInt(s.stepGoal.toLong()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${pct(s.stepsToday, s.stepGoal)}%", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.of_goal), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val left = s.stepGoal - s.stepsToday
                Chip(
                    if (left > 0) stringResource(R.string.steps_left, fmtInt(left)) else stringResource(R.string.goal_reached),
                    MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        StatRow {
            StatTile(R.drawable.ic_straighten, stringResource(R.string.unit_km, fmtKm(s.km(s.stepsToday))), stringResource(R.string.distance), tint, Modifier.weight(1f))
            StatTile(R.drawable.ic_bolt, stringResource(R.string.unit_kcal, fmtInt(s.kcal(s.stepsToday))), stringResource(R.string.calories), tint, Modifier.weight(1f))
            StatTile(R.drawable.ic_schedule, stringResource(R.string.unit_min, s.activeMinToday), stringResource(R.string.active_min), tint, Modifier.weight(1f))
        }
    }

    // Sleep
    val night = s.lastNight
    SectionCard(Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = openSleep)) {
        CardHeader(
            R.drawable.ic_bedtime, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer,
            stringResource(R.string.sleep_title), stringResource(R.string.last_night),
        ) {
            if (night != null) {
                val score = sleepScore(night, s.sleepGoalMin)
                Chip(stringResource(R.string.score_chip, score, scoreLabel(c, score)), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
        if (night == null) {
            Text(stringResource(R.string.sleep_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(fmtDuration(c, night.asleepMinutes), Modifier.alignByBaseline(), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(stringResource(R.string.of_sleep_goal, fmtHours(c, s.sleepGoalMin)), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val asleepColor = MaterialTheme.colorScheme.tertiary
        val awakeColor = MaterialTheme.colorScheme.outlineVariant
        StageBar(listOf(night.asleepMinutes.toFloat() to asleepColor, night.awakeMinutes.toFloat() to awakeColor), 12.dp)
        Legend {
            LegendDot(asleepColor, stringResource(R.string.stage_asleep))
            LegendDot(awakeColor, stringResource(R.string.stage_awake))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeTile(R.drawable.ic_bedtime, fmtClock(night.start, s.zone), stringResource(R.string.bedtime), Modifier.weight(1f))
            TimeTile(R.drawable.ic_alarm, fmtClock(night.end, s.zone), stringResource(R.string.wake), Modifier.weight(1f))
        }
    }
}

@Composable
private fun TimeTile(icon: Int, time: String, label: String, modifier: Modifier) = Row(
    modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.tertiary)
    Column {
        Text(time, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- 02 · Tidur ----------

@Composable
fun SleepScreen(s: Snapshot, range: Range, onRange: (Range) -> Unit, day: LocalDate, onDay: (LocalDate) -> Unit) = Page {
    val c = LocalContext.current
    RangePicker(range, onRange)
    val tint = MaterialTheme.colorScheme.tertiary
    if (range == Range.Day) {
        // [day] is the morning the night ended on.
        val night = s.nights.firstOrNull { it.first == day }?.second
        DayPicker(
            night?.let { nightDates(it, s.zone) } ?: pattern("EEEE, d MMMM").format(day),
            canBack = day > s.nights.first().first, canForward = day < s.today, day, onDay,
        )
        if (night == null) {
            Hero(null, "–", null, null)
            SectionCard { Text(stringResource(R.string.sleep_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            return@Page
        }
        val score = sleepScore(night, s.sleepGoalMin)
        Hero(
            null, fmtDuration(c, night.asleepMinutes), null,
            stringResource(R.string.sleep_hero_sub, fmtClock(night.start, s.zone), fmtClock(night.end, s.zone), score, scoreLabel(c, score)),
        )
        SectionCard {
            CardTitle(stringResource(R.string.sleep_stages), stringResource(R.string.sleep_pattern))
            Hypnogram(night, s.zone)
        }
        SectionCard(gap = 4.dp) {
            CardTitle(stringResource(R.string.stage_breakdown), stringResource(R.string.total, fmtDuration(c, night.asleepMinutes)), Modifier.padding(bottom = 8.dp))
            val total = (night.asleepMinutes + night.awakeMinutes).coerceAtLeast(1)
            StageRow(MaterialTheme.colorScheme.tertiary, stringResource(R.string.stage_asleep), fmtDuration(c, night.asleepMinutes), pct(night.asleepMinutes, total.toInt()))
            StageRow(MaterialTheme.colorScheme.outlineVariant, stringResource(R.string.stage_awake), fmtDuration(c, night.awakeMinutes), pct(night.awakeMinutes, total.toInt()))
        }
        StatRow {
            StatTile(R.drawable.ic_bedtime, fmtClock(night.start, s.zone), stringResource(R.string.sleep_start), tint, Modifier.weight(1f))
            StatTile(R.drawable.ic_alarm, fmtClock(night.end, s.zone), stringResource(R.string.wake), tint, Modifier.weight(1f))
            StatTile(R.drawable.ic_flag, fmtHours(c, s.sleepGoalMin), stringResource(R.string.target), tint, Modifier.weight(1f))
        }
        return@Page
    }

    val n = if (range == Range.Week) 7 else 30
    val nights = s.nights.takeLast(n)
    val found = nights.mapNotNull { it.second }
    Hero(
        dateRange(nights.first().first, nights.last().first),
        if (found.isEmpty()) "–" else fmtDuration(c, found.map { it.asleepMinutes }.average().roundToLong()),
        stringResource(R.string.sleep_avg), null,
    )
    SectionCard {
        CardTitle(stringResource(R.string.sleep_durations), stringResource(R.string.tap_night, fmtHours(c, s.sleepGoalMin)))
        if (found.isEmpty()) Text(stringResource(R.string.no_nights), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            BarChart(
                nights.mapIndexed { i, (date, night) ->
                    val m = night?.asleepMinutes ?: 0
                    Bar(dayLabel(date, i, n), m, if (n == 7 && night != null) hoursShort(c, m) else null, m >= s.sleepGoalMin, i == nights.lastIndex)
                },
                s.sleepGoalMin.toLong(), MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiaryContainer,
                onBarClick = { i -> onDay(nights[i].first); onRange(Range.Day) },
            )
            Legend {
                LegendSquare(MaterialTheme.colorScheme.tertiary, stringResource(R.string.goal_met))
                LegendSquare(MaterialTheme.colorScheme.tertiaryContainer, stringResource(R.string.legend_below))
            }
        }
    }
    StatRow {
        StatTile(R.drawable.ic_bedtime, avgClock(found.map { it.start }, s.zone) ?: "–", stringResource(R.string.avg_bedtime), tint, Modifier.weight(1f))
        StatTile(R.drawable.ic_alarm, avgClock(found.map { it.end }, s.zone) ?: "–", stringResource(R.string.avg_wake), tint, Modifier.weight(1f))
        StatTile(R.drawable.ic_flag, "${found.count { it.asleepMinutes >= s.sleepGoalMin }}/$n", stringResource(R.string.goal_met), tint, Modifier.weight(1f))
    }
}

/** Week: weekday names. Month: day of month every 7 days, ending today. */
private fun dayLabel(date: LocalDate, i: Int, n: Int): String =
    if (n == 7) pattern("EEE").format(date).removeSuffix(".") else if ((n - 1 - i) % 7 == 0) date.dayOfMonth.toString() else ""

@Composable
private fun StageRow(color: Color, name: String, duration: String, share: Int) = Row(
    Modifier.fillMaxWidth().height(40.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(color))
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    Text(duration, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    Text("$share%", Modifier.width(36.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
}

/** Two lanes (awake on top, asleep below) over the night, with clock labels underneath. */
@Composable
private fun Hypnogram(night: Night, zone: ZoneId) = BoxWithConstraints(Modifier.fillMaxWidth().height(88.dp)) {
    val label = 60.dp
    val plotW = maxWidth - label
    val total = (night.end.epochSecond - night.start.epochSecond).coerceAtLeast(1).toFloat()
    fun x(t: Instant) = (t.epochSecond - night.start.epochSecond) / total
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val asleep = MaterialTheme.colorScheme.tertiary
    val awake = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelMedium
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Text(stringResource(R.string.stage_awake), Modifier.offset(y = 8.dp), style = labelStyle, color = labelColor)
    Text(stringResource(R.string.stage_asleep), Modifier.offset(y = 40.dp), style = labelStyle, color = labelColor)
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val left = label.toPx()
        val w = size.width - left
        listOf(16.dp, 48.dp).forEach { drawRect(grid, Offset(left, it.toPx()), Size(w, 1.dp.toPx())) }
        fun lane(spans: List<Span>, top: Float, color: Color) = spans.forEach {
            val x0 = left + w * x(it.start)
            val width = (w * (x(it.end) - x(it.start))).coerceAtLeast(6.dp.toPx())
            drawRoundRect(color, Offset(x0.coerceAtMost(size.width - width), top), Size(width, 20.dp.toPx()), CornerRadius(4.dp.toPx()))
        }
        lane(night.awake, 6.dp.toPx(), awake)
        lane(night.asleep, 38.dp.toPx(), asleep)
    }
    // Start, end, and every second full hour in between that has room.
    val start = night.start.atZone(zone)
    val ticks = generateSequence(start.withMinute(0).withSecond(0).withNano(0).plusHours(1)) { it.plusHours(1) }
        .takeWhile { it.toInstant() < night.end }.filter { it.hour % 2 == 0 }.map { it.toInstant() }
        .filter { val f = x(it); plotW * f > 44.dp && plotW * (1 - f) > 44.dp }.toList()
    (listOf(night.start) + ticks + night.end).forEachIndexed { i, t ->
        val f = x(t)
        val dx = when (i) { 0 -> label; ticks.size + 1 -> label + plotW - 34.dp; else -> label + plotW * f - 17.dp }
        Text(fmtClock(t, zone), Modifier.offset(x = dx, y = 70.dp), style = labelStyle, color = labelColor)
    }
}

// ---------- 03 · Langkah ----------

@Composable
fun StepsScreen(s: Snapshot, range: Range, onRange: (Range) -> Unit, day: LocalDate, onDay: (LocalDate) -> Unit) = Page {
    val c = LocalContext.current
    RangePicker(range, onRange)
    val tint = MaterialTheme.colorScheme.primary
    val strong = MaterialTheme.colorScheme.primary
    val weak = MaterialTheme.colorScheme.primaryContainer

    if (range == Range.Day) {
        val isToday = day == s.today
        val minutes = s.minutesOn(day)
        val steps = minutes.values.sum()
        DayPicker(pattern("EEEE, d MMMM").format(day), canBack = day > s.days.first().first, canForward = !isToday, day, onDay)
        Hero(null, fmtInt(steps), stringResource(if (isToday) R.string.steps_today_hero else R.string.unit_steps), null)
        DayProgress(s, if (isToday) stringResource(R.string.today) else pattern("EEEE").format(day), steps)
        val hourNow = if (isToday) java.time.LocalTime.now(s.zone).hour else -1
        SectionCard {
            CardTitle(stringResource(R.string.per_hour), null)
            BarChart(
                hoursOf(minutes, day, s.zone).mapIndexed { h, v -> Bar(if (h % 6 == 0) "%02d".format(h) else "", v, null, !isToday || h == hourNow, false) },
                0, strong, weak,
            )
            if (isToday) Legend {
                LegendSquare(strong, stringResource(R.string.legend_now))
                LegendSquare(weak, stringResource(R.string.legend_other))
            }
        }
        StatRow {
            StatTile(R.drawable.ic_straighten, stringResource(R.string.unit_km, fmtKm(s.km(steps))), stringResource(R.string.distance), tint, Modifier.weight(1f))
            StatTile(R.drawable.ic_bolt, stringResource(R.string.unit_kcal, fmtInt(s.kcal(steps))), stringResource(R.string.calories), tint, Modifier.weight(1f))
            StatTile(R.drawable.ic_schedule, stringResource(R.string.unit_min, activeMinutes(minutes)), stringResource(R.string.active_min), tint, Modifier.weight(1f))
        }
        return@Page
    }

    val n = if (range == Range.Week) 7 else 30
    val days = s.days.takeLast(n)
    val total = days.sumOf { it.second }
    Hero(dateRange(days.first().first, days.last().first), fmtInt(total / n), stringResource(R.string.steps_avg), null)
    DayProgress(s, stringResource(R.string.today), s.stepsToday)
    SectionCard {
        CardTitle(stringResource(if (n == 7) R.string.last_7 else R.string.last_30), stringResource(R.string.tap_day, fmtInt(s.stepGoal.toLong())))
        BarChart(
            days.mapIndexed { i, (date, v) ->
                val today = i == days.lastIndex
                Bar(dayLabel(date, i, n), v, if (n == 7) fmtK(v) else null, v >= s.stepGoal || today, today)
            },
            s.stepGoal.toLong(), strong, weak,
            onBarClick = { i -> onDay(days[i].first); onRange(Range.Day) },
        )
        Legend {
            LegendSquare(strong, stringResource(R.string.legend_met))
            LegendSquare(weak, stringResource(R.string.legend_below))
        }
    }
    StatRow {
        StatTile(R.drawable.ic_walk, fmtInt(total), stringResource(if (n == 7) R.string.total_7 else R.string.total_30), tint, Modifier.weight(1f))
        StatTile(R.drawable.ic_straighten, stringResource(R.string.unit_km, fmtKm(s.km(total))), stringResource(R.string.total_distance), tint, Modifier.weight(1f))
        StatTile(R.drawable.ic_flag, "${days.count { it.second >= s.stepGoal }}/$n", stringResource(R.string.goal_met), tint, Modifier.weight(1f))
    }
}

/** ‹ Jumat, 4 Des › — steps back through the stored history. */
@Composable
private fun DayPicker(label: String, canBack: Boolean, canForward: Boolean, day: LocalDate, onDay: (LocalDate) -> Unit) = Row(
    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
) {
    IconButton({ onDay(day.minusDays(1)) }, enabled = canBack) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.prev_day)) }
    Text(
        label, Modifier.weight(1f), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
    )
    IconButton({ onDay(day.plusDays(1)) }, enabled = canForward) { Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.next_day)) }
}

@Composable
private fun DayProgress(s: Snapshot, title: String, steps: Long) = SectionCard(gap = 10.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text("${fmtInt(steps)} / ${fmtInt(s.stepGoal.toLong())}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    ProgressLine((steps.toFloat() / s.stepGoal).coerceIn(0f, 1f))
    val left = s.stepGoal - steps
    Text(
        if (left > 0) stringResource(R.string.steps_left_long, fmtInt(left)) else stringResource(R.string.goal_reached),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---------- 04 · Profil ----------

@Composable
fun ProfileScreen(vm: MainViewModel, requestPermission: () -> Unit, openBattery: () -> Unit) = Page {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.profile), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        Avatar(vm.name)
    }

    SectionCard(gap = 12.dp) {
        CardTitle(stringResource(R.string.you), stringResource(R.string.profile_hint))
        fun edit(set: () -> Unit) { set(); vm.profileEdited() }
        OutlinedTextField(vm.name, { v -> edit { vm.name = v } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name)) }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(vm.height, { v -> edit { vm.height = v } }, R.string.height, Modifier.weight(1f))
            NumberField(vm.weight, { v -> edit { vm.weight = v } }, R.string.weight, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(vm.stepGoal, { v -> edit { vm.stepGoal = v } }, R.string.step_goal, Modifier.weight(1f))
            NumberField(vm.sleepGoal, { v -> edit { vm.sleepGoal = v } }, R.string.sleep_goal, Modifier.weight(1f), decimal = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(vm::saveProfile) { Text(stringResource(R.string.save)) }
            if (vm.profileSaved) Text(stringResource(R.string.saved), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    SectionCard(gap = 12.dp) {
        CardTitle(stringResource(R.string.tracking), null)
        Body(stringResource(R.string.tracking_intro))
        if (!vm.hasStepSensor) Body(stringResource(R.string.steps_no_sensor))
        if (!vm.permission) Button(requestPermission) { Text(stringResource(R.string.steps_grant)) }
        else Body(stringResource(R.string.steps_on))
        if (!vm.batteryUnrestricted) {
            Body(stringResource(R.string.battery_hint))
            OutlinedButton(openBattery) { Text(stringResource(R.string.battery_button)) }
        }
    }

    SectionCard(gap = 12.dp) {
        CardTitle(stringResource(R.string.settings), stringResource(R.string.server_intro))
        OutlinedTextField(vm.baseUrl, { vm.baseUrl = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.server_url)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(vm.token, { vm.token = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.token)) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(vm::saveServer, enabled = !vm.busy) { Text(stringResource(R.string.save)) }
            OutlinedButton(vm::testConnection, enabled = !vm.busy) { Text(stringResource(R.string.test_connection)) }
        }
        vm.testResult?.let { Body(it) }
        Body(stringResource(R.string.last_sync, vm.lastSync ?: stringResource(R.string.never)))
        if (vm.lastResult.isNotBlank()) Body(vm.lastResult)
        Button(vm::syncNow, enabled = !vm.busy) { Text(stringResource(if (vm.busy) R.string.working else R.string.sync_now)) }
    }

    SectionCard(gap = 12.dp) {
        CardTitle(stringResource(R.string.restore_title), stringResource(R.string.restore_hint))
        var user by rememberSaveable { mutableStateOf("") }
        var password by remember { mutableStateOf("") } // never saved: only needed for this one request
        OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.dash_user)) }, singleLine = true)
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.dash_pass)) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        OutlinedButton({ vm.restore(user, password) }, enabled = !vm.busy) { Text(stringResource(if (vm.busy) R.string.working else R.string.restore)) }
        vm.restoreResult?.let { Body(it) }
    }
}

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: Int, modifier: Modifier, decimal: Boolean = false) = OutlinedTextField(
    value, onChange, modifier, label = { Text(stringResource(label)) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
)
