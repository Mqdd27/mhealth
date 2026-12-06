package id.my.mqdd.mhealth

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PhoneStepsTest {
    private val h0 = Instant.parse("2026-12-04T01:00:00Z") // 08:00 WIB
    private val m0 = h0.epochSecond / 60
    private val wib = ZoneId.of("Asia/Jakarta")
    private val day = LocalDate.of(2026, 12, 4)

    @Test fun counterDeltas() {
        assertEquals(0L, stepDelta(null, 5000, rebooted = false)) // first reading is a baseline
        assertEquals(100L, stepDelta(5000, 5100, rebooted = false))
        assertEquals(40L, stepDelta(9000, 40, rebooted = true)) // reboot reset the counter
    }

    /** Issue #2: batched events stored out of order must not add the whole counter. */
    @Test fun lateEventInSameBootAddsNothing() {
        assertEquals(0L, stepDelta(10_100, 10_050, rebooted = false))
        // Readings 10_000 → 10_100 → (late) 10_050 → 10_200: total is the real 200, not 10_250.
        var last: Long? = null
        var total = 0L
        for (c in listOf(10_000L, 10_100L, 10_050L, 10_200L)) {
            total += stepDelta(last, c, rebooted = false)
            if (last == null || c >= last) last = c
        }
        assertEquals(200L, total)
    }

    @Test fun minutesSumIntoHours() {
        assertEquals(mapOf(h0.epochSecond to 150L, h0.epochSecond + 3600 to 250L), hourly(mapOf(m0 to 100L, m0 + 59 to 50L, m0 + 60 to 250L)))
    }

    @Test fun samplesAreWholeHoursInLocalTime() {
        val hours = mapOf(h0.epochSecond - 7200 to 1L, h0.epochSecond to 321L)
        val out = phoneSamples(hours, h0.plusSeconds(60), wib)
        assertEquals(listOf(Sample("2026-12-04T08:00:00+07:00", "2026-12-04T09:00:00+07:00", JsonPrimitive(321L), PHONE_SOURCE)), out)
    }

    @Test fun dailyTotalsUseLocalDays() {
        val lateYesterday = Instant.parse("2026-12-03T16:30:00Z").epochSecond / 60 // 23:30 WIB on the 3rd
        val earlyToday = Instant.parse("2026-12-03T17:30:00Z").epochSecond / 60 // 00:30 WIB on the 4th
        val out = dailyTotals(mapOf(lateYesterday to 10L, earlyToday to 20L, m0 to 5L), day, 3, wib)
        assertEquals(listOf(day.minusDays(2) to 0L, day.minusDays(1) to 10L, day to 25L), out)
    }

    @Test fun hoursOfDay() {
        val out = hoursOf(mapOf(m0 to 7L, m0 + 1 to 3L), day, wib)
        assertEquals(24, out.size)
        assertEquals(10L, out[8])
        assertEquals(10L, out.sum())
    }

    @Test fun activeMinutesAndDerived() {
        assertEquals(1, activeMinutes(mapOf(1L to 59L, 2L to 60L)))
        assertEquals(7.055, distanceKm(10_000, 170), 0.001)
        assertEquals(350L, kcal(10_000, 70))
    }
}
