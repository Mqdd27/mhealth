package id.my.mqdd.mhealth

import android.content.Context
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Locale-aware formatting shared by the screens, widgets and the notification. */
fun fmtInt(n: Long): String = NumberFormat.getIntegerInstance().format(n)

fun fmtKm(km: Double): String = NumberFormat.getNumberInstance().apply {
    maximumFractionDigits = if (km < 10) 1 else 0
    minimumFractionDigits = if (km < 10) 1 else 0
}.format(km)

/** 7842 → "7,8k" (or "7.8k"), for chart labels. */
fun fmtK(n: Long): String = if (n < 1000) n.toString() else NumberFormat.getNumberInstance().apply {
    maximumFractionDigits = 1; minimumFractionDigits = 1
}.format(n / 1000.0) + "k"

fun fmtDuration(c: Context, minutes: Long): String =
    if (minutes >= 60) c.getString(R.string.dur_hm, minutes / 60, minutes % 60) else c.getString(R.string.dur_m, minutes)

fun fmtHours(c: Context, minutes: Int): String =
    if (minutes % 60 == 0) c.getString(R.string.dur_h, minutes / 60) else fmtDuration(c, minutes.toLong())

private val clock = DateTimeFormatter.ofPattern("HH:mm")
fun fmtClock(t: Instant, zone: ZoneId): String = clock.format(t.atZone(zone))

fun pct(part: Long, whole: Int): Int = if (whole <= 0) 0 else (100.0 * part / whole).roundToInt()

fun pattern(p: String): DateTimeFormatter = DateTimeFormatter.ofPattern(p, Locale.getDefault())
