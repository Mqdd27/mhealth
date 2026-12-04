package id.my.mqdd.mhealth

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class IngestTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")
    private val t0 = Instant.parse("2026-12-04T01:00:00Z")

    @Test fun rfc3339UsesPhoneZoneAndKeepsMillis() {
        assertEquals("2026-12-04T08:00:00+07:00", rfc3339(t0, jakarta))
        assertEquals("2026-12-04T08:00:00.123+07:00", rfc3339(t0.plusNanos(123_456_789), jakarta))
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
