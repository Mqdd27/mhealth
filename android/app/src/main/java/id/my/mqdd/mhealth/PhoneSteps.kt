package id.my.mqdd.mhealth

// Pure Kotlin: turns the phone's cumulative step counter into hourly buckets, and buckets into samples.

import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

const val PHONE_SOURCE = "Phone"
private const val HOUR = 3600L
private val KEEP: Duration = Duration.ofDays(7)
/** Every sync re-sends this much; the server upserts the growing current hour. */
val PHONE_LOOKBACK: Duration = Duration.ofHours(48)

/** [lastCount]: last raw counter value (steps since boot). [hours]: epoch second of the hour start → steps. */
data class StepState(val lastCount: Long? = null, val hours: Map<Long, Long> = emptyMap())

/**
 * Adds the steps since the previous reading to the hour of [at]. The first reading is only a baseline.
 * A counter lower than before means the phone rebooted, so all of it is new.
 * ponytail: a reboot followed by more steps than the old counter is missed; Settings.Global.BOOT_COUNT fixes that if it matters.
 * ponytail: hours are UTC-aligned, which matches local hours for whole-hour zones like WIB.
 */
fun StepState.record(count: Long, at: Instant): StepState {
    val delta = when {
        lastCount == null -> 0
        count < lastCount -> count
        else -> count - lastCount
    }
    if (delta == 0L) return copy(lastCount = count)
    val hour = Math.floorDiv(at.epochSecond, HOUR) * HOUR
    val oldest = at.minus(KEEP).epochSecond
    return StepState(count, (hours + (hour to (hours[hour] ?: 0) + delta)).filterKeys { it >= oldest })
}

/** One sample per hour bucket that ends after [since]. */
fun phoneSamples(hours: Map<Long, Long>, since: Instant, zone: ZoneId): List<Sample> =
    hours.filterKeys { it + HOUR > since.epochSecond }.toSortedMap().map { (h, steps) ->
        val start = Instant.ofEpochSecond(h)
        Sample(rfc3339(start, null, zone), rfc3339(start.plusSeconds(HOUR), null, zone), JsonPrimitive(steps), PHONE_SOURCE)
    }

fun stepsSince(hours: Map<Long, Long>, since: Instant): Long =
    hours.filterKeys { it >= since.epochSecond }.values.sum()
