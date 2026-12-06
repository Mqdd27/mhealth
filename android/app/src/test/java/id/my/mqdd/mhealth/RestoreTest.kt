package id.my.mqdd.mhealth

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class RestoreTest {
    private val wib = ZoneId.of("Asia/Jakarta")

    @Test fun serverResponseParses() {
        val body = """{"steps":[{"start":"2026-12-04T01:00:00.000Z","end":"2026-12-04T02:00:00.000Z","value":"121","source":"Phone"}],
            "sleep":[],"lastSync":null,"config":{"name":"x"}}"""
        val r = DataJson.decodeFromString(DataResponse.serializer(), body)
        assertEquals("121", r.steps.single().value.content)
    }

    @Test fun hourIsSpreadOverItsMinutesAndLocalHoursWin() {
        val h = Instant.parse("2026-12-04T01:00:00Z").epochSecond
        val steps = listOf(
            Sample("2026-12-04T01:00:00.000Z", "2026-12-04T02:00:00.000Z", JsonPrimitive("121"), PHONE_SOURCE),
            Sample("2026-12-04T02:00:00.000Z", "2026-12-04T03:00:00.000Z", JsonPrimitive("50"), PHONE_SOURCE),
            Sample("2026-12-04T01:00:00.000Z", "2026-12-04T02:00:00.000Z", JsonPrimitive("999"), "iPhone"),
        )
        val out = restoredMinutes(steps, localHours = setOf(h + 3600))
        assertEquals(60, out.size)
        assertEquals(121L, out.values.sum())
        assertEquals(3L, out[h / 60]) // 121 = 60×2 + 1
    }

    @Test fun restoredEventsRebuildTheSameNight() {
        val asleep = listOf(
            Span(Instant.parse("2026-12-03T16:10:00Z"), Instant.parse("2026-12-03T19:00:00Z")),
            Span(Instant.parse("2026-12-03T19:05:00Z"), Instant.parse("2026-12-03T23:34:00Z")),
        )
        val night = Night(asleep)
        val nights = restoredScreen(nightSamples(night, wib), emptyList(), wib)
        assertEquals(1, nights.size)
        val w = nightWindow(LocalDate.of(2026, 12, 4), wib)
        assertEquals(night, detectNight(nights.single(), emptyMap(), w, w.end))
    }

    @Test fun nightsThePhoneAlreadyHasAreSkipped() {
        val night = Night(listOf(Span(Instant.parse("2026-12-03T16:10:00Z"), Instant.parse("2026-12-03T23:34:00Z"))))
        val local = listOf(ScreenEvent(Instant.parse("2026-12-03T20:00:00Z"), true))
        assertTrue(restoredScreen(nightSamples(night, wib), local, wib).isEmpty())
    }
}
