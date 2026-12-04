package id.my.mqdd.mhealth

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.health.connect.client.HealthConnectClient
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

    var sdkStatus by mutableStateOf(HealthConnectClient.SDK_UNAVAILABLE); private set
    var granted by mutableStateOf(false); private set
    var baseUrl by mutableStateOf(settings.baseUrl)
    var token by mutableStateOf(settings.token)
    var lastSync by mutableStateOf<String?>(null); private set
    var lastResult by mutableStateOf(""); private set
    var testResult by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set

    private val fmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())

    /** Re-reads Health Connect status and stored results; called on every resume. */
    fun refresh() {
        val ctx = getApplication<Application>()
        sdkStatus = HealthConnectClient.getSdkStatus(ctx)
        lastSync = settings.lastSuccessAt?.let(fmt::format)
        lastResult = settings.lastResult
        if (sdkStatus != HealthConnectClient.SDK_AVAILABLE) return
        viewModelScope.launch {
            granted = runCatching {
                HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions().containsAll(READ_PERMISSIONS)
            }.getOrDefault(false)
            if (granted && settings.token.isNotBlank() && !settings.authFailed) SyncWorker.schedule(ctx)
        }
    }

    fun save() {
        settings.baseUrl = baseUrl.ifBlank { Settings.DEFAULT_URL }
        settings.token = token
        settings.authFailed = false
        baseUrl = settings.baseUrl
        testResult = null
        refresh()
    }

    fun testConnection() = work {
        save()
        val ctx = getApplication<Application>()
        val r = withContext(Dispatchers.IO) { Api.post(settings.baseUrl, settings.token, IngestBody(emptyList(), emptyList())) }
        testResult = when (r) {
            is PostResult.Ok -> ctx.getString(R.string.test_ok)
            PostResult.Unauthorized -> ctx.getString(R.string.auth_error)
            is PostResult.Rejected -> r.message
            is PostResult.Retryable -> r.message
        }
    }

    fun syncNow() = work {
        save()
        withContext(Dispatchers.IO) { runSync(getApplication()) }
        refresh()
    }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { block() } finally { busy = false }
        }
    }
}
