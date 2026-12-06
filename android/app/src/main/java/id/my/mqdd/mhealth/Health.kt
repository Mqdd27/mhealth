package id.my.mqdd.mhealth

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything the screens and widgets show, read in one go. Lists are oldest first and end today. */
data class Snapshot(
    val today: LocalDate,
    val zone: ZoneId,
    val name: String,
    val stepGoal: Int,
    val sleepGoalMin: Int,
    val heightCm: Int,
    val weightKg: Int,
    val stepsToday: Long,
    val activeMinToday: Int,
    val updatedAt: Instant?,
    val hoursToday: List<Long>,
    val days: List<Pair<LocalDate, Long>>,
    /** Keyed by the morning the night ended on. */
    val nights: List<Pair<LocalDate, Night?>>,
    /** Epoch minute → steps over the whole history, for any day's detail. */
    val minutes: Map<Long, Long>,
) {
    fun minutesOn(day: LocalDate): Map<Long, Long> {
        val a = day.atStartOfDay(zone).toEpochSecond() / 60
        val b = day.plusDays(1).atStartOfDay(zone).toEpochSecond() / 60
        return minutes.filterKeys { it in a until b }
    }
    val lastNight: Night? get() = nights.last().second
    fun km(steps: Long) = distanceKm(steps, heightCm)
    fun kcal(steps: Long) = kcal(steps, weightKg)
    val progress: Float get() = (stepsToday.toFloat() / stepGoal).coerceIn(0f, 1f)
}

const val HISTORY_DAYS = 30

fun loadSnapshot(context: Context, now: Instant = Instant.now()): Snapshot {
    val zone = ZoneId.systemDefault()
    val today = now.atZone(zone).toLocalDate()
    val store = Store.of(context)
    val s = Settings.of(context)
    val first = nightWindow(today.minusDays(HISTORY_DAYS - 1L), zone)
    val minutes = store.stepMinutes(first.start, now.plusSeconds(60))
    val events = store.screenEvents(first.start, now.plusSeconds(1))
    val midnight = today.atStartOfDay(zone).toInstant().epochSecond / 60
    val todayMinutes = minutes.filterKeys { it >= midnight }
    val nights = (HISTORY_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { date ->
        val w = nightWindow(date, zone)
        date to detectNight(eventsIn(events, w), minutesIn(minutes, w), w, now)
    }
    return Snapshot(
        today = today, zone = zone, name = s.name, stepGoal = s.stepGoal, sleepGoalMin = s.sleepGoalMin,
        heightCm = s.heightCm, weightKg = s.weightKg,
        stepsToday = todayMinutes.values.sum(), activeMinToday = activeMinutes(todayMinutes), updatedAt = store.lastStepAt,
        hoursToday = hoursOf(todayMinutes, today, zone), days = dailyTotals(minutes, today, HISTORY_DAYS, zone), nights = nights,
        minutes = minutes,
    )
}

/** Events inside [w], plus the last one before it. [events] is sorted. */
fun eventsIn(events: List<ScreenEvent>, w: Span): List<ScreenEvent> {
    val before = events.lastOrNull { it.at < w.start }
    return listOfNotNull(before) + events.filter { it.at >= w.start && it.at < w.end }
}

fun minutesIn(minutes: Map<Long, Long>, w: Span): Map<Long, Long> {
    val a = w.start.epochSecond / 60
    val b = w.end.epochSecond / 60
    return minutes.filterKeys { it in a until b }
}
