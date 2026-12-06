package id.my.mqdd.mhealth

import android.app.Application
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings.of(app)
    private val ctx get() = getApplication<Application>()

    var snap by mutableStateOf<Snapshot?>(null); private set

    // Profile form
    var name by mutableStateOf(settings.name)
    var height by mutableStateOf(settings.heightCm.toString())
    var weight by mutableStateOf(settings.weightKg.toString())
    var stepGoal by mutableStateOf(settings.stepGoal.toString())
    var sleepGoal by mutableStateOf(hours(settings.sleepGoalMin))
    var profileSaved by mutableStateOf(false); private set

    // Server form
    var baseUrl by mutableStateOf(settings.baseUrl)
    var token by mutableStateOf(settings.token)
    var lastSync by mutableStateOf<String?>(null); private set
    var lastResult by mutableStateOf(""); private set
    var testResult by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set

    var hasStepSensor by mutableStateOf(true); private set
    var permission by mutableStateOf(false); private set
    var batteryUnrestricted by mutableStateOf(true); private set

    private val fmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())

    /** Re-reads permissions, data and stored results; called on every resume. */
    fun refresh() {
        hasStepSensor = StepService.hasSensor(ctx)
        permission = StepService.hasPermission(ctx)
        if (permission) StepService.start(ctx)
        batteryUnrestricted = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
        lastSync = settings.lastSuccessAt?.let(fmt::format)
        lastResult = settings.lastResult
        if (settings.token.isNotBlank() && !settings.authFailed) SyncWorker.schedule(ctx)
        viewModelScope.launch { snap = withContext(Dispatchers.IO) { loadSnapshot(ctx) } }
    }

    fun saveProfile() {
        settings.name = name
        height.toIntOrNull()?.takeIf { it in 100..250 }?.let { settings.heightCm = it }
        weight.toIntOrNull()?.takeIf { it in 30..300 }?.let { settings.weightKg = it }
        stepGoal.toIntOrNull()?.takeIf { it in 100..100_000 }?.let { settings.stepGoal = it }
        sleepGoal.replace(',', '.').toDoubleOrNull()?.takeIf { it in 3.0..14.0 }?.let { settings.sleepGoalMin = (it * 60).toInt() }
        name = settings.name
        height = settings.heightCm.toString()
        weight = settings.weightKg.toString()
        stepGoal = settings.stepGoal.toString()
        sleepGoal = hours(settings.sleepGoalMin)
        profileSaved = true
        refresh()
        viewModelScope.launch { Widgets.refresh(ctx) }
    }

    private fun hours(min: Int) = (min / 60.0).toString().removeSuffix(".0")

    fun profileEdited() { profileSaved = false }

    fun saveServer() {
        settings.baseUrl = baseUrl.ifBlank { Settings.DEFAULT_URL }
        settings.token = token
        settings.authFailed = false
        baseUrl = settings.baseUrl
        testResult = null
        refresh()
    }

    fun testConnection() = work {
        saveServer()
        val r = withContext(Dispatchers.IO) { Api.post(settings.baseUrl, settings.token, IngestBody(emptyList(), emptyList())) }
        testResult = when (r) {
            is PostResult.Ok -> ctx.getString(R.string.test_ok)
            PostResult.Unauthorized -> ctx.getString(R.string.auth_error)
            is PostResult.Rejected -> r.message
            is PostResult.Retryable -> r.message
        }
    }

    fun syncNow() = work {
        saveServer()
        withContext(Dispatchers.IO) { runSync(ctx) }
        refresh()
    }

    var restoreResult by mutableStateOf<String?>(null); private set

    /** Restores up to [Store.KEEP] of steps and sleep from the server; what the phone already has stays. */
    fun restore(user: String, password: String) = work {
        saveServer()
        restoreResult = withContext(Dispatchers.IO) {
            val now = java.time.Instant.now()
            val from = now.minus(Store.KEEP)
            when (val r = Api.fetch(settings.baseUrl, user, password, from, now)) {
                FetchResult.Unauthorized -> ctx.getString(R.string.restore_auth)
                is FetchResult.Failed -> ctx.getString(R.string.result_error, r.message)
                is FetchResult.Ok -> {
                    val store = Store.of(ctx)
                    val localHours = store.stepMinutes(from, now).keys.map { it / 60 * 3600 }.toSet()
                    val minutes = restoredMinutes(r.data.steps, localHours)
                    val nights = restoredScreen(r.data.sleep, store.screenEvents(from, now), java.time.ZoneId.systemDefault())
                    store.restore(minutes, nights.flatten())
                    ctx.getString(R.string.restore_ok, minutes.keys.map { it / 60 }.toSet().size, nights.size)
                }
            }
        }
        refresh()
        Widgets.refresh(ctx)
    }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { block() } finally { busy = false }
        }
    }
}
