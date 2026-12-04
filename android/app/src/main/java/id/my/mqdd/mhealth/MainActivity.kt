package id.my.mqdd.mhealth

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect

private const val HC_PACKAGE = "com.google.android.apps.healthdata"

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose {} }
                Scaffold(Modifier.fillMaxSize()) { pad ->
                    Column(
                        Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                        HomeCard()
                        PhoneStepsCard()
                        HealthConnectCard()
                        SettingsCard()
                    }
                }
            }
        }
    }

    @Composable
    private fun HealthConnectCard() = Section {
        Text(stringResource(R.string.hc_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.hc_intro))
        when {
            vm.sdkStatus != HealthConnectClient.SDK_AVAILABLE -> {
                Text(stringResource(R.string.hc_unavailable))
                Button(onClick = ::openPlayStore) { Text(stringResource(R.string.hc_install)) }
            }
            !vm.granted -> {
                val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { vm.refresh() }
                Text(stringResource(R.string.perm_missing))
                Button(onClick = { launcher.launch(REQUESTED_PERMISSIONS) }) { Text(stringResource(R.string.grant)) }
            }
            else -> Text(stringResource(R.string.perm_ok))
        }
    }

    @Composable
    private fun PhoneStepsCard() = Section {
        Text(stringResource(R.string.steps_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.steps_intro))
        when {
            !vm.hasStepSensor -> Text(stringResource(R.string.steps_no_sensor))
            !vm.stepPermission -> {
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refresh() }
                Button(onClick = { launcher.launch(stepPermissions()) }) { Text(stringResource(R.string.steps_grant)) }
            }
            else -> {
                Text(stringResource(R.string.steps_today, vm.stepsToday))
                if (!vm.batteryUnrestricted) {
                    Text(stringResource(R.string.battery_hint))
                    OutlinedButton(onClick = ::askBatteryUnrestricted) { Text(stringResource(R.string.battery_button)) }
                }
            }
        }
    }

    private fun stepPermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    @SuppressLint("BatteryLife") // sideloaded app; the user asked for background counting
    private fun askBatteryUnrestricted() {
        startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$packageName".toUri()))
    }

    @Composable
    private fun HomeCard() = Section {
        Text(stringResource(R.string.last_sync, vm.lastSync ?: stringResource(R.string.never)))
        if (vm.lastResult.isNotEmpty()) Text(vm.lastResult)
        Button(onClick = vm::syncNow, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (vm.busy) R.string.working else R.string.sync_now))
        }
    }

    @Composable
    private fun SettingsCard() = Section {
        Text(stringResource(R.string.settings), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            vm.baseUrl, { vm.baseUrl = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.server_url)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(
            vm.token, { vm.token = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.token)) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::save, enabled = !vm.busy) { Text(stringResource(R.string.save)) }
            OutlinedButton(onClick = vm::testConnection, enabled = !vm.busy) { Text(stringResource(R.string.test_connection)) }
        }
        vm.testResult?.let { HorizontalDivider(); Text(it) }
    }

    @Composable
    private fun Section(content: @Composable () -> Unit) = Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }

    private fun openPlayStore() {
        val market = "market://details?id=$HC_PACKAGE&url=healthconnect%3A%2F%2Fonboarding".toUri()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, market).setPackage("com.android.vending"))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$HC_PACKAGE".toUri()))
        }
    }
}
