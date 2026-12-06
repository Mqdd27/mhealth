package id.my.mqdd.mhealth

// Pure Kotlin: the phone's cumulative step counter → per-minute steps → hours, days and derived numbers.

import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

const val PHONE_SOURCE = "Phone"
private const val HOUR = 3600L
/** Every sync re-sends this much; the server upserts the growing current hour. */
val PHONE_LOOKBACK: Duration = Duration.ofHours(48)

/**
 * Steps since the previous counter reading. The first reading is only a baseline.
 * After a reboot the counter restarted at 0, so all of it is new. Within one boot a lower reading is a
 * stale event that arrived late and adds nothing: treating it as a reboot added the whole counter (issue #2).
 */
fun stepDelta(last: Long?, count: Long, rebooted: Boolean): Long = when {
    last == null -> 0
    rebooted -> count
    count < last -> 0
    else -> count - last
}

/** A minute with more steps than this is not walking or running (sprinters reach ~250). */
const val MAX_STEPS_PER_MIN = 250

/** Epoch minute → steps, summed into hours (epoch second of the hour start). UTC-aligned = local hours in whole-hour zones like WIB. */
fun hourly(minutes: Map<Long, Long>): Map<Long, Long> =
    minutes.entries.groupingBy { Math.floorDiv(it.key, 60L) * HOUR }.fold(0L) { acc, e -> acc + e.value }

/** One sample per hour bucket that ends after [since]. */
fun phoneSamples(hours: Map<Long, Long>, since: Instant, zone: ZoneId): List<Sample> =
    hours.filterKeys { it + HOUR > since.epochSecond }.toSortedMap().map { (h, steps) ->
        val start = Instant.ofEpochSecond(h)
        Sample(rfc3339(start, zone), rfc3339(start.plusSeconds(HOUR), zone), JsonPrimitive(steps), PHONE_SOURCE)
    }

/** Steps per local day, oldest first, for the [days] days ending on [today]. */
fun dailyTotals(minutes: Map<Long, Long>, today: LocalDate, days: Int, zone: ZoneId): List<Pair<LocalDate, Long>> {
    val byDay = minutes.entries.groupingBy { Instant.ofEpochSecond(it.key * 60).atZone(zone).toLocalDate() }
        .fold(0L) { acc, e -> acc + e.value }
    return (days - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { it to (byDay[it] ?: 0L) }
}

/** Steps per local hour of [day] (24 values). */
fun hoursOf(minutes: Map<Long, Long>, day: LocalDate, zone: ZoneId): List<Long> {
    val out = LongArray(24)
    for ((m, n) in minutes) {
        val t = Instant.ofEpochSecond(m * 60).atZone(zone)
        if (t.toLocalDate() == day) out[t.hour] += n
    }
    return out.toList()
}

/** ponytail: a minute with this many steps counts as active (brisk walking is ~100/min); tune if the number feels off. */
const val ACTIVE_STEPS_PER_MIN = 60

fun activeMinutes(minutes: Map<Long, Long>): Int = minutes.values.count { it >= ACTIVE_STEPS_PER_MIN }

/** Stride ≈ 0.415 × height, the usual walking estimate. */
fun distanceKm(steps: Long, heightCm: Int): Double = steps * heightCm * 0.415 / 100_000

/** ≈0.035 kcal per step at 70 kg, scaled by weight. */
fun kcal(steps: Long, weightKg: Int): Long = (steps * weightKg * 0.0005).roundToLong()
