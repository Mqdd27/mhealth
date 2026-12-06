package id.my.mqdd.mhealth

// Pulls this phone's history back from the server's GET /api/data (the dashboard's endpoint) after the
// app's storage was wiped. Pure parts below; the HTTP call is in Api.fetch, the writes in Store.restore.

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

@Serializable
data class DataResponse(val steps: List<Sample>, val sleep: List<Sample>)

val DataJson = Json { ignoreUnknownKeys = true }

/**
 * Hourly server samples back to per-minute steps, spread evenly over the hour so a sleeping hour
 * does not get one fake "walking" minute. Hours the phone already has steps for are left alone.
 */
fun restoredMinutes(steps: List<Sample>, localHours: Set<Long>): Map<Long, Long> = buildMap {
    for (s in steps.filter { it.source == PHONE_SOURCE }) {
        val start = Instant.parse(s.start).epochSecond
        val total = s.value.content.toLongOrNull()?.takeIf { it > 0 } ?: continue
        if (start in localHours) continue
        val first = start / 60
        val mins = ((Instant.parse(s.end).epochSecond - start) / 60).coerceAtLeast(1)
        for (i in 0 until mins) put(first + i, total / mins + if (i < total % mins) 1 else 0)
    }
}

/**
 * Server sleep samples back to the screen events that produce the same night: screen off when
 * asleep, on during each awake break and at wake-up. One list per night; nights the phone already has events in are skipped.
 */
fun restoredScreen(sleep: List<Sample>, local: List<ScreenEvent>, zone: ZoneId): List<List<ScreenEvent>> {
    val spans = sleep.filter { it.source == PHONE_SOURCE }
        .map { Triple(Instant.parse(it.start), Instant.parse(it.end), it.value.content == "Awake") }
        .sortedBy { it.first }
    // A night is a run of back-to-back spans.
    val nights = mutableListOf<MutableList<Triple<Instant, Instant, Boolean>>>()
    for (s in spans) {
        val last = nights.lastOrNull()
        if (last != null && last.last().second == s.first) last += s else nights += mutableListOf(s)
    }
    return nights.filter { n -> local.none { it.at >= n.first().first && it.at <= n.last().second } }.map { n ->
        // Screen "on" from the start of the night's window: with no earlier event the evening counts as asleep.
        val window = nightWindow(n.last().second.atZone(zone).toLocalDate(), zone)
        listOf(ScreenEvent(minOf(window.start, n.first().first), true), ScreenEvent(n.first().first, false)) +
            n.filter { it.third }.flatMap { listOf(ScreenEvent(it.first, true), ScreenEvent(it.second, false)) } +
            ScreenEvent(n.last().second, true)
    }
}
