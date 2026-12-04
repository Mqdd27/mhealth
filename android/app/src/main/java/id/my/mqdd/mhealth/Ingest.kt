package id.my.mqdd.mhealth

// Pure Kotlin: the server's ingest contract.

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Serializable
data class Sample(val start: String, val end: String, val value: JsonPrimitive, val source: String)

@Serializable
data class IngestBody(val steps: List<Sample>, val sleep: List<Sample>, val via: String = "android")

/** encodeDefaults so "via":"android" is always sent. */
val IngestJson = Json { encodeDefaults = true }

fun IngestBody.toJson(): String = IngestJson.encodeToString(IngestBody.serializer(), this)

const val BATCH = 500

/** RFC 3339 in the phone's zone, millisecond precision like the server. */
fun rfc3339(t: Instant, zone: ZoneId): String =
    OffsetDateTime.ofInstant(t.truncatedTo(ChronoUnit.MILLIS), zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

/** Splits into requests of at most [BATCH] samples. Nothing to send still yields one empty body, so the server logs the sync. */
fun batches(steps: List<Sample>, sleep: List<Sample>, size: Int = BATCH): List<IngestBody> {
    val all = steps.map { true to it } + sleep.map { false to it }
    if (all.isEmpty()) return listOf(IngestBody(emptyList(), emptyList()))
    return all.chunked(size).map { chunk ->
        IngestBody(chunk.filter { it.first }.map { it.second }, chunk.filterNot { it.first }.map { it.second })
    }
}
