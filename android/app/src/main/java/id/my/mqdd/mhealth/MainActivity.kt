package id.my.mqdd.mhealth

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDate

enum class Tab(val label: Int, val icon: Int) {
    Home(R.string.nav_home, R.drawable.ic_home),
    Sleep(R.string.nav_sleep, R.drawable.ic_bedtime),
    Steps(R.string.nav_steps, R.drawable.ic_walk),
    Profile(R.string.nav_profile, R.drawable.ic_person),
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = colorScheme(LocalContext.current, dark)) { App(vm, ::openBattery) }
        }
    }

    @SuppressLint("BatteryLife") // a step counter is the documented exception: it must run all day
    private fun openBattery() {
        val i = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$packageName".toUri())
        try { startActivity(i) } catch (_: ActivityNotFoundException) {
            startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

@Composable
private fun App(vm: MainViewModel, openBattery: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var sleepRange by rememberSaveable { mutableStateOf(Range.Day) }
    var sleepDay by rememberSaveable { mutableStateOf<LocalDate?>(null) } // null = last night
    var stepsRange by rememberSaveable { mutableStateOf(Range.Week) }
    var stepsDay by rememberSaveable { mutableStateOf<LocalDate?>(null) } // null = today, also after midnight
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose {} }

    val perms = buildList {
        if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refresh() }
    val requestPermission = { if (perms.isEmpty()) vm.refresh() else launcher.launch(perms) }

    BackHandler(tab != Tab.Home) { tab = Tab.Home }
    Scaffold(
        topBar = {
            when (tab) {
                Tab.Sleep -> DetailBar(stringResource(R.string.sleep_title)) { tab = Tab.Home }
                Tab.Steps -> DetailBar(stringResource(R.string.steps_title)) { tab = Tab.Home }
                else -> Unit
            }
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = t == tab, onClick = { tab = t },
                        icon = { Icon(painterResource(t.icon), null) }, label = { Text(stringResource(t.label)) },
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            val s = vm.snap
            when {
                tab == Tab.Profile -> ProfileScreen(vm, requestPermission, openBattery)
                s == null -> Unit // first load takes a few ms; an empty frame beats a spinner flash
                tab == Tab.Home -> HomeScreen(vm, s, requestPermission, openBattery, { tab = Tab.Sleep }, { tab = Tab.Steps })
                tab == Tab.Sleep -> SleepScreen(s, sleepRange, { sleepRange = it }, sleepDay ?: s.today, { sleepDay = it.takeIf { d -> d != s.today } })
                else -> StepsScreen(s, stepsRange, { stepsRange = it }, stepsDay ?: s.today, { stepsDay = it.takeIf { d -> d != s.today } })
            }
        }
    }
}
