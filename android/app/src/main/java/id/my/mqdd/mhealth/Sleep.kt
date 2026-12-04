package id.my.mqdd.mhealth

// Pure Kotlin: sleep guessed from the phone alone. Without a watch there are no sleep stages,
// only "asleep" and "awake". Asleep = the screen is off and the phone is not walking around.

import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class ScreenEvent(val at: Instant, val on: Boolean)

data class Span(val start: Instant, val end: Instant) {
    val minutes: Long get() = Duration.between(start, end).toMinutes()
}

/** [asleep] spans in order; the gaps between them are the times you were up. */
data class Night(val asleep: List<Span>) {
    val start: Instant get() = asleep.first().start
    val end: Instant get() = asleep.last().end
    val awake: List<Span> get() = asleep.zipWithNext { a, b -> Span(a.end, b.start) }
    val asleepMinutes: Long get() = asleep.sumOf { it.minutes }
    val awakeMinutes: Long get() = awake.sumOf { it.minutes }
}

/** ponytail: these three are guesses about how people use phones at night; tune them if nights look wrong. */
val MAX_AWAKE_GAP: Duration = Duration.ofMinutes(10)
val MIN_NIGHT: Duration = Duration.ofHours(3)
/** A minute with at least this many steps means you were up and walking with the phone. */
const val AWAKE_STEPS_PER_MIN = 15

/** The night that ends on the morning of [wakeDate]: 18:00 the evening before until 12:00. */
fun nightWindow(wakeDate: LocalDate, zone: ZoneId): Span =
    Span(wakeDate.minusDays(1).atTime(18, 0).atZone(zone).toInstant(), wakeDate.atTime(12, 0).atZone(zone).toInstant())

/**
 * The longest stretch in [window] (cut at [now]) with the screen off and no walking, allowing breaks of
 * up to [MAX_AWAKE_GAP]. [events] must include the last event before the window, so the starting state is known
 * (no earlier event = screen off). [stepMinutes]: epoch minute → steps.
 */
fun detectNight(events: List<ScreenEvent>, stepMinutes: Map<Long, Long>, window: Span, now: Instant): Night? {
    val end = minOf(window.end, now)
    if (end <= window.start) return null

    // Times you were up: screen on, plus minutes with steps.
    val up = mutableListOf<Span>()
    var onSince: Instant? = null
    for (e in events.sortedBy { it.at }) {
        val at = e.at.coerceIn(window.start, end)
        if (e.on && onSince == null) onSince = at
        if (!e.on && onSince != null) { up += Span(onSince, at); onSince = null }
    }
    onSince?.let { up += Span(it, end) }
    stepMinutes.filterValues { it >= AWAKE_STEPS_PER_MIN }.keys.forEach {
        val s = Instant.ofEpochSecond(it * 60)
        up += Span(s.coerceIn(window.start, end), s.plusSeconds(60).coerceIn(window.start, end))
    }

    // Rest = the window minus the up times.
    val rest = mutableListOf<Span>()
    var cursor = window.start
    for (u in up.sortedBy { it.start }) {
        if (u.start > cursor) rest += Span(cursor, u.start)
        if (u.end > cursor) cursor = u.end
    }
    if (cursor < end) rest += Span(cursor, end)

    // Join rests separated by short breaks, keep the block with the most sleep.
    val blocks = mutableListOf<MutableList<Span>>()
    for (r in rest) {
        val last = blocks.lastOrNull()
        if (last != null && Duration.between(last.last().end, r.start) <= MAX_AWAKE_GAP) last += r else blocks += mutableListOf(r)
    }
    val best = blocks.maxByOrNull { b -> b.sumOf { it.minutes } } ?: return null
    return Night(best).takeIf { it.asleepMinutes >= MIN_NIGHT.toMinutes() }
}

/** 0–100: time asleep against the goal, minus 5 per time you got up (at most 20). */
fun sleepScore(night: Night, goalMinutes: Int): Int {
    val duration = 100.0 * minOf(1.0, night.asleepMinutes.toDouble() / goalMinutes)
    return (duration - 5 * minOf(night.awake.size, 4)).roundToInt().coerceIn(0, 100)
}

/** Dashboard stage names: "Asleep" (counted as core) and "Awake". */
fun nightSamples(night: Night, zone: ZoneId): List<Sample> {
    fun s(span: Span, v: String) = Sample(rfc3339(span.start, zone), rfc3339(span.end, zone), JsonPrimitive(v), PHONE_SOURCE)
    return (night.asleep.map { s(it, "Asleep") } + night.awake.map { s(it, "Awake") }).sortedBy { it.start }
}
