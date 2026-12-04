package id.my.mqdd.mhealth

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.time.Instant

/** Hourly step buckets on disk, shared by the service (writes) and the sync (reads). */
object StepStore {
    private fun prefs(c: Context) = c.getSharedPreferences("steps", Context.MODE_PRIVATE)

    @Synchronized
    fun load(c: Context): StepState {
        val all = prefs(c).all
        val last = all["last"] as? Long
        val hours = all.filterKeys { it.startsWith("h") }.map { (k, v) -> k.drop(1).toLong() to (v as Long) }.toMap()
        return StepState(last, hours)
    }

    @Synchronized
    fun record(c: Context, count: Long, at: Instant) {
        val next = load(c).record(count, at)
        prefs(c).edit {
            clear()
            next.lastCount?.let { putLong("last", it) }
            next.hours.forEach { (h, v) -> putLong("h$h", v) }
        }
    }
}

/**
 * Listens to the phone's step counter. Android only delivers sensor events to apps in the
 * foreground, so this runs as a foreground service with a quiet notification.
 */
class StepService : Service(), SensorEventListener {
    private val sensors by lazy { getSystemService(SensorManager::class.java) }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_MIN))
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(getString(R.string.notif_text))
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        ServiceCompat.startForeground(this, 1, notification, type)
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) stopSelf()
        // Batch up to 5 min in the sensor hub: the counter is cumulative, so batching loses nothing.
        else sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 5 * 60 * 1_000_000)
    }

    override fun onSensorChanged(e: SensorEvent) {
        // e.timestamp is elapsedRealtimeNanos of the step, so batched events land in the right hour.
        val at = Instant.now().minusNanos(SystemClock.elapsedRealtimeNanos() - e.timestamp)
        StepStore.record(this, e.values[0].toLong(), at)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        sensors.unregisterListener(this)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "steps"

        fun hasSensor(c: Context) =
            c.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

        fun hasPermission(c: Context) = Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

        fun start(c: Context) {
            if (!hasSensor(c) || !hasPermission(c)) return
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
