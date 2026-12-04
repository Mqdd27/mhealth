package id.my.mqdd.mhealth

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class IngestTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")
    private val t0 = Instant.parse("2026-12-04T01:00:00Z")

    @Test fun rfc3339UsesRecordOffset() {
        assertEquals("2026-12-04T08:00:00+07:00", rfc3339(t0, ZoneOffset.ofHours(7), ZoneId.of("UTC")))
    }

    @Test fun rfc3339FallsBackToPhoneZoneAndKeepsMillis() {
        assertEquals("2026-12-04T08:00:00.123+07:00", rfc3339(t0.plusNanos(123_456_789), null, jakarta))
    }

    @Test fun stepsMapping() {
        val s = stepsSamples(listOf(StepsIn(t0, t0.plusSeconds(3600), ZoneOffset.ofHours(7), 1234, "com.sec.android.app.shealth")), jakarta).single()
        assertEquals(Sample("2026-12-04T08:00:00+07:00", "2026-12-04T09:00:00+07:00", JsonPrimitive(1234L), "com.sec.android.app.shealth"), s)
    }

    @Test fun sleepStagesBecomeDashboardStageNames() {
        val stages = listOf(4, 5, 6, 1, 7, 3, 2, 0).mapIndexed { i, type ->
            StageIn(t0.plusSeconds(i * 600L), t0.plusSeconds((i + 1) * 600L), type)
        }
        val out = sleepSamples(listOf(SleepIn(t0, t0.plusSeconds(4800), null, "src", stages)), jakarta)
        assertEquals(listOf("Core", "Deep", "REM", "Awake", "Awake", "Awake", "Asleep", "Asleep"), out.map { it.value.content })
        assertEquals("2026-12-04T08:10:00+07:00", out[1].start)
        assertEquals("2026-12-04T08:20:00+07:00", out[1].end)
    }

    @Test fun sleepSessionWithoutStagesIsOneAsleepSample() {
        val out = sleepSamples(listOf(SleepIn(t0, t0.plus(Duration.ofHours(7)), ZoneOffset.ofHours(7), "src", emptyList())), jakarta)
        assertEquals(listOf(Sample("2026-12-04T08:00:00+07:00", "2026-12-04T15:00:00+07:00", JsonPrimitive("Asleep"), "src")), out)
    }

    private fun samples(n: Int) = List(n) { Sample("s$it", "e$it", JsonPrimitive(it), "x") }

    @Test fun batchesEmptyStillSendsOneEmptyBody() {
        assertEquals(listOf(IngestBody(emptyList(), emptyList())), batches(emptyList(), emptyList()))
    }

    @Test fun batchesAt500Boundary() {
        assertEquals(1, batches(samples(500), emptyList()).size)
        val two = batches(samples(400), samples(101))
        assertEquals(2, two.size)
        assertEquals(500, two[0].steps.size + two[0].sleep.size)
        assertEquals(400, two[0].steps.size)
        assertEquals(1, two[1].sleep.size)
        assertTrue(two.all { it.via == "android" })
    }

    @Test fun firstRunLooksBack24h() {
        assertEquals(t0.minus(Duration.ofHours(24)), stepsFrom(t0, null))
    }

    @Test fun laterRunsStartAtLastWindowWithOverlap() {
        val last = t0.minusSeconds(900)
        assertEquals(last.minus(STEPS_OVERLAP), stepsFrom(t0, last))
    }

    @Test fun sleepAlwaysLooksBackOverLastNight() {
        assertEquals(t0.minus(Duration.ofHours(36)), sleepFrom(t0))
    }

    @Test fun jsonBodyMatchesServerContract() {
        assertEquals("""{"steps":[],"sleep":[],"via":"android"}""", IngestBody(emptyList(), emptyList()).toJson())
        val body = IngestBody(listOf(Sample("a", "b", JsonPrimitive(5L), "src")), emptyList()).toJson()
        assertEquals("""{"steps":[{"start":"a","end":"b","value":5,"source":"src"}],"sleep":[],"via":"android"}""", body)
    }

    @Test fun classifyServerResponses() {
        assertEquals(PostResult.Ok(3), classify(200, """{"ok":true,"count":3}"""))
        assertEquals(PostResult.Unauthorized, classify(401, ""))
        assertTrue(classify(400, "bad") is PostResult.Rejected)
        assertTrue(classify(413, "") is PostResult.Rejected)
        assertTrue(classify(502, "") is PostResult.Retryable)
    }
}
