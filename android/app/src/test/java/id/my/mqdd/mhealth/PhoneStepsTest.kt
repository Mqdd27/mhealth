package id.my.mqdd.mhealth

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class PhoneStepsTest {
    private val h0 = Instant.parse("2026-12-04T01:00:00Z") // 08:00 WIB
    private val wib = ZoneId.of("Asia/Jakarta")

    @Test fun firstReadingIsOnlyABaseline() {
        assertEquals(StepState(5000, emptyMap()), StepState().record(5000, h0.plusSeconds(60)))
    }

    @Test fun deltasLandInTheirHour() {
        val s = StepState().record(5000, h0)
            .record(5100, h0.plusSeconds(600))
            .record(5150, h0.plusSeconds(3000))
            .record(5400, h0.plusSeconds(3700)) // next hour
        assertEquals(mapOf(h0.epochSecond to 150L, h0.epochSecond + 3600 to 250L), s.hours)
        assertEquals(5400L, s.lastCount)
    }

    @Test fun rebootResetsCounterAndCountsAllNewSteps() {
        val s = StepState(9000, mapOf(h0.epochSecond to 10L)).record(40, h0.plusSeconds(10))
        assertEquals(50L, s.hours[h0.epochSecond])
    }

    @Test fun oldHoursArePruned() {
        val old = h0.minus(Duration.ofDays(8)).epochSecond
        val s = StepState(100, mapOf(old to 7L)).record(110, h0)
        assertEquals(mapOf(h0.epochSecond to 10L), s.hours)
    }

    @Test fun samplesAreWholeHoursInLocalTime() {
        val hours = mapOf(h0.epochSecond - 7200 to 1L, h0.epochSecond to 321L)
        val out = phoneSamples(hours, h0.plusSeconds(60), wib)
        assertEquals(listOf(Sample("2026-12-04T08:00:00+07:00", "2026-12-04T09:00:00+07:00", JsonPrimitive(321L), PHONE_SOURCE)), out)
    }

    @Test fun stepsToday() {
        assertEquals(321L, stepsSince(mapOf(h0.epochSecond - 3600 to 9L, h0.epochSecond to 321L), h0))
    }
}
