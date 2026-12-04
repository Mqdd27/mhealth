package id.my.mqdd.mhealth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface PostResult {
    data class Ok(val count: Int) : PostResult
    data object Unauthorized : PostResult
    /** 400 / 413 / bad URL: retrying the same body will not help. */
    data class Rejected(val message: String) : PostResult
    /** 5xx or network: WorkManager backoff should retry. */
    data class Retryable(val message: String) : PostResult
}

/** Maps the server's HTTP answer to what the app should do. Pure, so it is unit-tested. */
fun classify(code: Int, body: String): PostResult = when {
    code == 200 -> PostResult.Ok(
        runCatching { Json.parseToJsonElement(body).jsonObject["count"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: 0,
    )
    code == 401 -> PostResult.Unauthorized
    code in 400..499 -> PostResult.Rejected("HTTP $code: ${body.take(200)}")
    else -> PostResult.Retryable("HTTP $code")
}

object Api {
    private val client = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()

    fun post(baseUrl: String, token: String, body: IngestBody): PostResult {
        val request = try {
            Request.Builder()
                .url("$baseUrl/api/ingest")
                .header("Authorization", "Bearer $token")
                .post(body.toJson().toRequestBody(jsonType))
                .build()
        } catch (e: IllegalArgumentException) {
            return PostResult.Rejected("Invalid server URL: $baseUrl")
        }
        return try {
            client.newCall(request).execute().use { classify(it.code, it.body.string()) }
        } catch (e: IOException) {
            PostResult.Retryable(e.message ?: e.javaClass.simpleName)
        }
    }
}
