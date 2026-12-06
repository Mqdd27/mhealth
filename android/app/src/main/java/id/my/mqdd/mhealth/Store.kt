package id.my.mqdd.mhealth

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.Duration
import java.time.Instant

/**
 * Everything the phone measures, on disk: steps per minute, screen on/off events, the last counter reading.
 * Written by [StepService], read by the app, the widgets and the sync.
 */
class Store private constructor(context: Context) : SQLiteOpenHelper(context, "health.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE steps (minute INTEGER PRIMARY KEY, n INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE screen (at INTEGER PRIMARY KEY, is_on INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE kv (k TEXT PRIMARY KEY, v INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) {
            // Issue #2: zero the minutes that got a whole counter value added. Hour-start minutes are skipped,
            // they hold v0.2's imported hourly totals. Then re-send all history once so the server gets the fix.
            db.execSQL("UPDATE steps SET n = 0 WHERE n > $MAX_STEPS_PER_MIN AND minute % 60 != 0")
            putLong(db, RESEND, 1)
        }
    }

    /**
     * Adds the steps since the last counter reading to the minute of [at]. [boot] is Settings.Global.BOOT_COUNT
     * (-1 if unknown); a different value than last time means the counter restarted.
     */
    @Synchronized
    fun recordCounter(count: Long, at: Instant, boot: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val last = long(db, "last")
            val lastBoot = long(db, "boot")
            // ponytail: without BOOT_COUNT, a reading under half the last one counts as a reboot (late events differ by far less).
            val rebooted = if (boot >= 0) lastBoot != null && lastBoot != boot else last != null && count < last / 2
            val delta = stepDelta(last, count, rebooted)
            if (rebooted || count >= (last ?: 0)) putLong(db, "last", count)
            if (boot >= 0) putLong(db, "boot", boot)
            if (delta > 0) {
                // No UPSERT: Android 8–10 ship SQLite older than 3.24.
                val minute = at.epochSecond / 60
                val updated = db.compileStatement("UPDATE steps SET n = n + ? WHERE minute = ?").use {
                    it.bindLong(1, delta); it.bindLong(2, minute); it.executeUpdateDelete()
                }
                if (updated == 0) db.execSQL("INSERT INTO steps (minute, n) VALUES (?, ?)", arrayOf(minute, delta))
                putLong(db, "lastStepAt", at.toEpochMilli())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun recordScreen(on: Boolean, at: Instant) {
        writableDatabase.insertWithOnConflict("screen", null, ContentValues().apply {
            put("at", at.toEpochMilli()); put("is_on", if (on) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Epoch minute → steps for minutes in [from, to). */
    fun stepMinutes(from: Instant, to: Instant): Map<Long, Long> =
        readableDatabase.rawQuery("SELECT minute, n FROM steps WHERE minute >= ? AND minute < ?",
            arrayOf((from.epochSecond / 60).toString(), (to.epochSecond / 60).toString())).use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), c.getLong(1)) }
        }

    /** Screen events in [from, to), plus the last one before [from] so the starting state is known. */
    fun screenEvents(from: Instant, to: Instant): List<ScreenEvent> {
        val f = from.toEpochMilli().toString()
        return readableDatabase.rawQuery(
            "SELECT at, is_on FROM (SELECT at, is_on FROM screen WHERE at < ? ORDER BY at DESC LIMIT 1) " +
                "UNION ALL SELECT at, is_on FROM screen WHERE at >= ? AND at < ? ORDER BY at",
            arrayOf(f, f, to.toEpochMilli().toString())).use { c ->
            buildList { while (c.moveToNext()) add(ScreenEvent(Instant.ofEpochMilli(c.getLong(0)), c.getInt(1) == 1)) }
        }
    }

    /** Writes restored history (see Restore.kt); existing rows win. Returns (minutes, screen events) added. */
    @Synchronized
    fun restore(minutes: Map<Long, Long>, events: List<ScreenEvent>): Pair<Int, Int> {
        val db = writableDatabase
        db.beginTransaction()
        try {
            var m = 0
            var e = 0
            for ((minute, n) in minutes) {
                if (db.insertWithOnConflict("steps", null, ContentValues().apply { put("minute", minute); put("n", n) }, SQLiteDatabase.CONFLICT_IGNORE) != -1L) m++
            }
            for (ev in events) {
                if (db.insertWithOnConflict("screen", null, ContentValues().apply {
                        put("at", ev.at.toEpochMilli()); put("is_on", if (ev.on) 1 else 0)
                    }, SQLiteDatabase.CONFLICT_IGNORE) != -1L) e++
            }
            db.setTransactionSuccessful()
            return m to e
        } finally {
            db.endTransaction()
        }
    }

    /** True once after the issue #2 cleanup: the next sync sends all of [KEEP], not just the last 48 h. */
    val resendAll: Boolean get() = long(readableDatabase, RESEND) == 1L
    fun resendDone() { writableDatabase.delete("kv", "k = ?", arrayOf(RESEND)) }

    val lastStepAt: Instant? get() = long(readableDatabase, "lastStepAt")?.let(Instant::ofEpochMilli)

    /** Keeps [KEEP] of history. */
    fun prune(now: Instant) {
        val oldest = now.minus(KEEP)
        writableDatabase.delete("steps", "minute < ?", arrayOf((oldest.epochSecond / 60).toString()))
        writableDatabase.delete("screen", "at < ?", arrayOf(oldest.toEpochMilli().toString()))
    }

    private fun long(db: SQLiteDatabase, k: String): Long? =
        db.rawQuery("SELECT v FROM kv WHERE k = ?", arrayOf(k)).use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun putLong(db: SQLiteDatabase, k: String, v: Long) {
        db.insertWithOnConflict("kv", null, ContentValues().apply { put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    companion object {
        val KEEP: Duration = Duration.ofDays(40)
        private const val RESEND = "resendAll"

        @Volatile private var instance: Store? = null

        fun of(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also {
                instance = it
                it.importOldSteps(context.applicationContext)
            }
        }
    }

    /** v0.2 kept hourly buckets in SharedPreferences "steps"; move them in once, at the hour's first minute. */
    private fun importOldSteps(context: Context) {
        val old = context.getSharedPreferences("steps", Context.MODE_PRIVATE)
        val all = old.all.ifEmpty { return }
        val db = writableDatabase
        db.beginTransaction()
        try {
            (all["last"] as? Long)?.let { putLong(db, "last", it) }
            all.filterKeys { it.startsWith("h") }.forEach { (k, v) ->
                db.execSQL("INSERT OR IGNORE INTO steps (minute, n) VALUES (?, ?)", arrayOf(k.drop(1).toLong() / 60, v as Long))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        old.edit().clear().apply()
    }
}
