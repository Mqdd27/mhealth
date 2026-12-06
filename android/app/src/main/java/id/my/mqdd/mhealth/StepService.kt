package id.my.mqdd.mhealth

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Counts steps with the phone's step counter and notes when the screen goes on and off (for sleep).
 * Android only delivers sensor events and screen broadcasts to a running app, so this is a foreground
 * service. Its notification is a Live Update with today's steps, so it shows in the Now Bar on the
 * lock screen and AOD (One UI) or as a status bar chip (Android 16+).
 */
class StepService : Service(), SensorEventListener {
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** One thread, first in first out: counter readings must be stored in the order the sensor sent them (issue #2). */
    private val counterWriter = Dispatchers.IO.limitedParallelism(1)
    private val boot by lazy { android.provider.Settings.Global.getLong(contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1) }
    private var notifiedAt = 0L
    private var widgetsAt = 0L

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val on = i.action == Intent.ACTION_SCREEN_ON
            scope.launch {
                Store.of(c).recordScreen(on, Instant.now())
                if (on) refresh(force = true)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("steps") // v0.2's IMPORTANCE_MIN channel; Live Updates need at least LOW
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        ServiceCompat.startForeground(this, ID, notification(stepsToday()), type)

        registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        scope.launch { Store.of(this@StepService).recordScreen(interactive, Instant.now()) }

        val sensor = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        // Batch up to 5 min in the sensor hub: the counter is cumulative, so batching loses nothing.
        if (sensor != null) sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 5 * 60 * 1_000_000)
    }

    override fun onSensorChanged(e: SensorEvent) {
        // e.timestamp is elapsedRealtimeNanos of the step, so batched events land in the right minute.
        val at = Instant.now().minusNanos(SystemClock.elapsedRealtimeNanos() - e.timestamp)
        val count = e.values[0].toLong()
        scope.launch(counterWriter) {
            Store.of(this@StepService).recordCounter(count, at, boot)
            refresh(force = false)
        }
    }

    /** Notification at most once a minute, widgets at most every 5 minutes (or right away when the screen turns on). */
    private suspend fun refresh(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (force || now - notifiedAt >= 60_000) {
            notifiedAt = now
            getSystemService(NotificationManager::class.java).notify(ID, notification(stepsToday()))
        }
        if (force || now - widgetsAt >= 5 * 60_000) {
            widgetsAt = now
            Widgets.refresh(this)
        }
    }

    private fun stepsToday(): Long {
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        return Store.of(this).stepMinutes(midnight, Instant.now().plusSeconds(60)).values.sum()
    }

    private fun notification(steps: Long): Notification {
        val goal = Settings.of(this).stepGoal
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_walk)
            .setContentTitle(getString(R.string.live_title, fmtInt(steps)))
            .setContentText(getString(R.string.live_text, pct(steps, goal), fmtInt(goal.toLong())))
            .setShortCriticalText(fmtInt(steps))
            .setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgressSegments(listOf(NotificationCompat.ProgressStyle.Segment(goal)))
                    .setProgress(steps.coerceAtMost(goal.toLong()).toInt())
                    .setStyledByProgress(true)
            )
            .setRequestPromotedOngoing(true)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        sensors.unregisterListener(this)
        unregisterReceiver(screen)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "live"
        private const val ID = 1

        fun hasSensor(c: Context) =
            c.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

        fun hasPermission(c: Context) = Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

        /** Runs without the step sensor too (sleep only needs screen events), but the "health" service type needs the permission. */
        fun start(c: Context) {
            if (!hasPermission(c)) return
            try {
                ContextCompat.startForegroundService(c, Intent(c, StepService::class.java))
            } catch (e: IllegalStateException) {
                Log.w("mhealth", "step service not started: $e") // e.g. started from the background
            }
        }
    }
}

/** Restarts counting after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = StepService.start(context)
}
