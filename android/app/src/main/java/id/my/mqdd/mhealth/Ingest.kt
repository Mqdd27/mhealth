package id.my.mqdd.mhealth

// Pure Kotlin: Health Connect records are converted to these inputs first, so everything here is unit-testable.

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Serializable
data class Sample(val start: String, val end: String, val value: JsonPrimitive, val source: String)

@Serializable
data class IngestBody(val steps: List<Sample>, val sleep: List<Sample>, val via: String = "android")

data class StepsIn(val start: Instant, val end: Instant, val offset: ZoneOffset?, val count: Long, val source: String)
data class StageIn(val start: Instant, val end: Instant, val type: Int)
data class SleepIn(val start: Instant, val end: Instant, val offset: ZoneOffset?, val source: String, val stages: List<StageIn>)

/** encodeDefaults so "via":"android" is always sent. */
val IngestJson = Json { encodeDefaults = true }

fun IngestBody.toJson(): String = IngestJson.encodeToString(IngestBody.serializer(), this)

const val BATCH = 500
val FIRST_RUN_LOOKBACK: Duration = Duration.ofHours(24)
/**
 * Samsung Health writes to Health Connect late (sometimes hours), with the original timestamps,
 * so every run re-reads 24 h before the last window. The server dedupes the repeats.
 */
val STEPS_OVERLAP: Duration = Duration.ofHours(24)
/** Sleep lands in Health Connect after you wake up, so always look back over the last night. */
val SLEEP_LOOKBACK: Duration = Duration.ofHours(36)

/** RFC 3339 with the record's own offset (falls back to the phone's zone), millisecond precision like the server. */
fun rfc3339(t: Instant, offset: ZoneOffset?, zone: ZoneId): String =
    OffsetDateTime.ofInstant(t.truncatedTo(ChronoUnit.MILLIS), offset ?: zone.rules.getOffset(t))
        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

fun stepsSamples(records: List<StepsIn>, zone: ZoneId): List<Sample> = records.map {
    Sample(rfc3339(it.start, it.offset, zone), rfc3339(it.end, it.offset, zone), JsonPrimitive(it.count), it.source)
}

/**
 * Stage names match what the dashboard reads (Apple Health's names). Ints are Health Connect's
 * SleepSessionRecord.STAGE_TYPE_* values.
 */
fun stageName(type: Int): String = when (type) {
    1, 3, 7 -> "Awake" // AWAKE, OUT_OF_BED, AWAKE_IN_BED
    4 -> "Core" // LIGHT
    5 -> "Deep"
    6 -> "REM"
    else -> "Asleep" // SLEEPING, UNKNOWN
}

/** One sample per stage; a session without stages becomes a single "Asleep" sample. */
fun sleepSamples(sessions: List<SleepIn>, zone: ZoneId): List<Sample> = sessions.flatMap { s ->
    val parts = s.stages.ifEmpty { listOf(StageIn(s.start, s.end, 2)) }
    parts.map { Sample(rfc3339(it.start, s.offset, zone), rfc3339(it.end, s.offset, zone), JsonPrimitive(stageName(it.type)), s.source) }
}

/** Splits into requests of at most [BATCH] samples. Nothing to send still yields one empty body, so the server logs the sync. */
fun batches(steps: List<Sample>, sleep: List<Sample>, size: Int = BATCH): List<IngestBody> {
    val all = steps.map { true to it } + sleep.map { false to it }
    if (all.isEmpty()) return listOf(IngestBody(emptyList(), emptyList()))
    return all.chunked(size).map { chunk ->
        IngestBody(chunk.filter { it.first }.map { it.second }, chunk.filterNot { it.first }.map { it.second })
    }
}

/** Steps query start: 24 h back on the first run, otherwise from the last uploaded window (minus a small overlap). */
fun stepsFrom(now: Instant, lastWindowEnd: Instant?): Instant =
    lastWindowEnd?.minus(STEPS_OVERLAP)?.coerceAtMost(now) ?: now.minus(FIRST_RUN_LOOKBACK)

fun sleepFrom(now: Instant): Instant = now.minus(SLEEP_LOOKBACK)
