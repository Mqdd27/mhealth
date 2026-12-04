package id.my.mqdd.mhealth

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.time.Instant

/** All app state, encrypted with a Keystore-backed key (the token is the part that matters). */
class Settings private constructor(private val prefs: SharedPreferences) {
    var baseUrl: String
        get() = prefs.getString("baseUrl", null) ?: DEFAULT_URL
        set(v) = prefs.edit { putString("baseUrl", v.trim().trimEnd('/')) }

    var token: String
        get() = prefs.getString("token", null).orEmpty()
        set(v) = prefs.edit { putString("token", v.trim()) }

    var name: String
        get() = prefs.getString("name", null).orEmpty()
        set(v) = prefs.edit { putString("name", v.trim()) }

    var heightCm: Int
        get() = prefs.getInt("heightCm", 170)
        set(v) = prefs.edit { putInt("heightCm", v) }

    var weightKg: Int
        get() = prefs.getInt("weightKg", 70)
        set(v) = prefs.edit { putInt("weightKg", v) }

    var stepGoal: Int
        get() = prefs.getInt("stepGoal", 10_000)
        set(v) = prefs.edit { putInt("stepGoal", v) }

    var sleepGoalMin: Int
        get() = prefs.getInt("sleepGoalMin", 480)
        set(v) = prefs.edit { putInt("sleepGoalMin", v) }

    var lastSuccessAt: Instant?
        get() = instant("lastSuccessAt")
        set(v) = putInstant("lastSuccessAt", v)

    var lastResult: String
        get() = prefs.getString("lastResult", null).orEmpty()
        set(v) = prefs.edit { putString("lastResult", v) }

    /** Set after a 401 so the schedule stays off until a new token is saved. */
    var authFailed: Boolean
        get() = prefs.getBoolean("authFailed", false)
        set(v) = prefs.edit { putBoolean("authFailed", v) }

    private fun instant(k: String) = prefs.getLong(k, -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)
    private fun putInstant(k: String, v: Instant?) = prefs.edit { if (v == null) remove(k) else putLong(k, v.toEpochMilli()) }

    companion object {
        const val DEFAULT_URL = "https://health.mqdd.my.id"

        @Volatile private var instance: Settings? = null

        fun of(context: Context): Settings = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                @Suppress("DEPRECATION")
                val prefs = EncryptedSharedPreferences.create(
                    app, "mhealth", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
                Settings(prefs).also { instance = it }
            }
        }
    }
}
