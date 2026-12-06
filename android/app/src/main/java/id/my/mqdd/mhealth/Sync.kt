package id.my.mqdd.mhealth

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

sealed interface SyncOutcome {
    data class Ok(val steps: Int, val sleep: Int) : SyncOutcome
    data object Unauthorized : SyncOutcome
    data class Failed(val message: String, val retry: Boolean) : SyncOutcome
}

/** Uploads phone data in batches and records the result in [Settings]. Used by "Sync now" and the worker. */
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

/** Nights are sent only once their window has closed (noon), so the server never gets a half-finished night. */
private const val SLEEP_DAYS = 3L

private suspend fun upload(context: Context, settings: Settings): SyncOutcome {
    if (settings.token.isBlank()) return SyncOutcome.Failed(context.getString(R.string.no_token), retry = false)
    val now = Instant.now()
    val zone = ZoneId.systemDefault()
    val store = Store.of(context)
    store.prune(now)
    val resend = store.resendAll
    val since = now.minus(if (resend) Store.KEEP else PHONE_LOOKBACK)
    val steps = phoneSamples(hourly(store.stepMinutes(since, now.plusSeconds(60))), since, zone)
    val today = LocalDate.now(zone)
    val sleep = (0..SLEEP_DAYS).map { today.minusDays(it) }.map { nightWindow(it, zone) }.filter { it.end <= now }.flatMap { w ->
        val night = detectNight(store.screenEvents(w.start, w.end), store.stepMinutes(w.start, w.end), w, now)
        night?.let { nightSamples(it, zone) }.orEmpty()
    }

    StepService.start(context) // no-op if running; restarts it after Samsung killed it, when allowed
    for (body in batches(steps, sleep)) {
        when (val r = Api.post(settings.baseUrl, settings.token, body)) {
            is PostResult.Ok -> Unit
            PostResult.Unauthorized -> return SyncOutcome.Unauthorized
            is PostResult.Rejected -> return SyncOutcome.Failed(r.message, retry = false)
            is PostResult.Retryable -> return SyncOutcome.Failed(r.message, retry = true)
        }
    }
    if (resend) store.resendDone()
    settings.lastSuccessAt = now
    return SyncOutcome.Ok(steps.size, sleep.size)
}
