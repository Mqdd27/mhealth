package id.my.mqdd.mhealth

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.ZoneId
import kotlin.reflect.KClass

val READ_PERMISSIONS = setOf(
    HealthPermission.getReadPermission(StepsRecord::class),
    HealthPermission.getReadPermission(SleepSessionRecord::class),
)

/** Asked for together with [READ_PERMISSIONS]; Health Connect skips it where unsupported. */
val REQUESTED_PERMISSIONS = READ_PERMISSIONS + HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

sealed interface SyncOutcome {
    data class Ok(val steps: Int, val sleep: Int) : SyncOutcome
    data object Unauthorized : SyncOutcome
    data class Failed(val message: String, val retry: Boolean) : SyncOutcome
}

/** Reads Health Connect, uploads in batches, and records the result in [Settings]. Used by "Sync now" and the worker. */
suspend fun runSync(context: Context): SyncOutcome {
    val settings = Settings.of(context)
    val outcome = upload(context, settings)
    settings.authFailed = outcome == SyncOutcome.Unauthorized
    settings.lastResult = when (outcome) {
        is SyncOutcome.Ok ->
            if (outcome.steps + outcome.sleep == 0) context.getString(R.string.result_empty)
            else context.getString(R.string.result_ok, outcome.steps, outcome.sleep)
        SyncOutcome.Unauthorized -> context.getString(R.string.auth_error)
        is SyncOutcome.Failed -> context.getString(R.string.result_error, outcome.message)
    }
    return outcome
}

private suspend fun upload(context: Context, settings: Settings): SyncOutcome {
    if (settings.token.isBlank()) return SyncOutcome.Failed(context.getString(R.string.no_token), retry = false)
    val now = Instant.now()
    val zone = ZoneId.systemDefault()
    val phone = phoneSamples(StepStore.load(context).hours, now.minus(PHONE_LOOKBACK), zone)
    val (hcSteps, sleep) = readHealthConnect(context, settings, now, zone)
    val steps = phone + hcSteps

    StepService.start(context) // no-op if running; restarts it after Samsung killed it, when allowed
    for (body in batches(steps, sleep)) {
        when (val r = Api.post(settings.baseUrl, settings.token, body)) {
            is PostResult.Ok -> Unit
            PostResult.Unauthorized -> return SyncOutcome.Unauthorized
            is PostResult.Rejected -> return SyncOutcome.Failed(r.message, retry = false)
            is PostResult.Retryable -> return SyncOutcome.Failed(r.message, retry = true)
        }
    }
    settings.lastWindowEnd = now
    settings.lastSuccessAt = now
    return SyncOutcome.Ok(steps.size, sleep.size)
}

/** Health Connect is optional (phone steps work without it): unavailable, not granted, or denied means nothing from it. */
private suspend fun readHealthConnect(context: Context, settings: Settings, now: Instant, zone: ZoneId): Pair<List<Sample>, List<Sample>> {
    if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) return emptyList<Sample>() to emptyList()
    val hc = HealthConnectClient.getOrCreate(context)
    return try {
        if (!hc.permissionController.getGrantedPermissions().containsAll(READ_PERMISSIONS)) return emptyList<Sample>() to emptyList()
        val steps = readAll(hc, StepsRecord::class, stepsFrom(now, settings.lastWindowEnd), now).map {
            StepsIn(it.startTime, it.endTime, it.startZoneOffset, it.count, it.metadata.dataOrigin.packageName)
        }
        val sleep = readAll(hc, SleepSessionRecord::class, sleepFrom(now), now).map { s ->
            SleepIn(s.startTime, s.endTime, s.startZoneOffset, s.metadata.dataOrigin.packageName,
                s.stages.map { StageIn(it.startTime, it.endTime, it.stage) })
        }
        stepsSamples(steps, zone) to sleepSamples(sleep, zone)
    } catch (e: SecurityException) {
        // e.g. background read without READ_HEALTH_DATA_IN_BACKGROUND; phone steps still go out
        Log.w("mhealth", "Health Connect read denied: ${e.message}")
        emptyList<Sample>() to emptyList()
    }
}

private suspend fun <T : Record> readAll(hc: HealthConnectClient, type: KClass<T>, from: Instant, to: Instant): List<T> {
    val out = mutableListOf<T>()
    var page: String? = null
    do {
        val res = hc.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(from, to), pageToken = page))
        out += res.records
        page = res.pageToken
    } while (page != null)
    return out
}
