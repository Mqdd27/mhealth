package id.my.mqdd.mhealth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SleepTest {
    private val wib = ZoneId.of("Asia/Jakarta")
    private val window = nightWindow(LocalDate.of(2026, 12, 4), wib) // 3 Dec 18:00 – 4 Dec 12:00 WIB
    private val noon = window.end
    private fun at(s: String) = Instant.parse(s)
    private fun on(s: String) = ScreenEvent(at(s), true)
    private fun off(s: String) = ScreenEvent(at(s), false)

    // Phone on until 23:10 WIB, checked at 02:00 for 3 min, a 5 min glance at 04:00, up at 06:34.
    private val events = listOf(
        on("2026-12-03T11:00:00Z"), off("2026-12-03T16:10:00Z"),
        on("2026-12-03T19:00:00Z"), off("2026-12-03T19:03:00Z"),
        on("2026-12-03T21:00:00Z"), off("2026-12-03T21:05:00Z"),
        on("2026-12-03T23:34:00Z"),
    )

    @Test fun windowIsEveningToNoon() {
        assertEquals(at("2026-12-03T11:00:00Z"), window.start)
        assertEquals(at("2026-12-04T05:00:00Z"), window.end)
    }

    @Test fun shortBreaksStayInOneNight() {
        val n = detectNight(events, emptyMap(), window, noon)!!
        assertEquals(at("2026-12-03T16:10:00Z"), n.start)
        assertEquals(at("2026-12-03T23:34:00Z"), n.end)
        assertEquals(2, n.awake.size)
        assertEquals(8L, n.awakeMinutes)
        assertEquals(7 * 60 + 24 - 8L, n.asleepMinutes)
    }

    @Test fun walkingCountsAsAwake() {
        val walk = at("2026-12-03T20:00:00Z").epochSecond / 60
        val n = detectNight(events, mapOf(walk to 40L, walk + 1 to 5L), window, noon)!!
        assertEquals(3, n.awake.size) // the 5-step minute is just turning over
    }

    @Test fun longBreakSplitsAndLongestWins() {
        // Up for 30 min at 01:00: the part after (01:30 – 06:34) is longer than 23:10 – 01:00.
        val e = events + listOf(on("2026-12-03T18:00:00Z"), off("2026-12-03T18:30:00Z"))
        val n = detectNight(e.sortedBy { it.at }, emptyMap(), window, noon)!!
        assertEquals(at("2026-12-03T18:30:00Z"), n.start)
    }

    @Test fun tooShortIsNoNight() {
        val e = listOf(on("2026-12-03T11:00:00Z"), off("2026-12-03T20:00:00Z"), on("2026-12-03T22:00:00Z"))
        assertNull(detectNight(e, emptyMap(), window, noon))
    }

    @Test fun nightIsCutAtNow() {
        val n = detectNight(listOf(on("2026-12-03T11:00:00Z"), off("2026-12-03T16:00:00Z")), emptyMap(), window, at("2026-12-03T20:00:00Z"))!!
        assertEquals(at("2026-12-03T20:00:00Z"), n.end)
    }

    @Test fun scoreAndSamples() {
        val n = detectNight(events, emptyMap(), window, noon)!!
        assertEquals(81, sleepScore(n, 480)) // 436/480 = 90.8, minus 2 awakenings × 5
        val samples = nightSamples(n, wib)
        assertEquals(listOf("Asleep", "Awake", "Asleep", "Awake", "Asleep"), samples.map { it.value.content })
        assertEquals("2026-12-03T23:10:00+07:00", samples.first().start)
    }
}
