package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class ApiResult<out T> {
    data class Success<T>(
        val data: T,
        val statusCode: Int,
        val rawBody: String
    ) : ApiResult<T>()

    data class Failure(
        val statusCode: Int,
        val message: String,
        val rawBody: String = "",
        val isNetworkError: Boolean = false,
        val isUnauthorized: Boolean = false,
        val isPermissionDenied: Boolean = false
    ) : ApiResult<Nothing>()
}

class StayOsHttpClient(
    val cookieJar: StayOsCookieJar
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    // retryOnConnectionFailure = false prevents duplicate-submission of orders or payments on flaky connections
    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    fun normalizeBaseUrl(raw: String): String {
        return raw.trim().trimEnd('/')
    }

    fun buildUrl(baseUrl: String, route: String, queryParams: Map<String, String> = emptyMap()): HttpUrl? {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val cleanRoute = if (route.startsWith("/")) route else "/$route"
        val parsed = "$cleanBase$cleanRoute".toHttpUrlOrNull() ?: return null
        if (queryParams.isEmpty()) return parsed
        return parsed.newBuilder().apply {
            for ((k, v) in queryParams) {
                if (v.isNotBlank()) addQueryParameter(k, v)
            }
        }.build()
    }

    suspend fun executeRaw(
        baseUrl: String,
        route: String,
        method: String = "GET",
        jsonBody: JSONObject? = null,
        queryParams: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val url = buildUrl(baseUrl, route, queryParams)
            ?: return@withContext ApiResult.Failure(
                statusCode = 0,
                message = "Invalid LunaSynq server URL. Include https:// (or http:// for local dev).",
                isNetworkError = true
            )

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")

        if (!idempotencyKey.isNullOrBlank()) {
            requestBuilder.header("X-Idempotency-Key", idempotencyKey)
        }

        val upperMethod = method.uppercase()
        when (upperMethod) {
            "GET" -> requestBuilder.get()
            "HEAD" -> requestBuilder.head()
            "DELETE" -> {
                if (jsonBody != null) {
                    requestBuilder.delete(jsonBody.toString().toRequestBody(jsonMediaType))
                } else {
                    requestBuilder.delete()
                }
            }
            "POST", "PATCH", "PUT" -> {
                val payload = (jsonBody ?: JSONObject()).toString().toRequestBody(jsonMediaType)
                requestBuilder.method(upperMethod, payload)
            }
            else -> return@withContext ApiResult.Failure(0, "Unsupported HTTP method: $method")
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    ApiResult.Success(
                        data = bodyString,
                        statusCode = response.code,
                        rawBody = bodyString
                    )
                } else {
                    val serverMessage = extractServerErrorMessage(bodyString, response.code, response.message)
                    ApiResult.Failure(
                        statusCode = response.code,
                        message = serverMessage,
                        rawBody = bodyString,
                        isUnauthorized = response.code == 401,
                        isPermissionDenied = response.code == 403
                    )
                }
            }
        } catch (io: IOException) {
            ApiResult.Failure(
                statusCode = 0,
                message = io.localizedMessage ?: "Unable to reach LunaSynq server.",
                isNetworkError = true
            )
        } catch (e: Exception) {
            ApiResult.Failure(
                statusCode = 0,
                message = e.localizedMessage ?: "Unexpected network error.",
                isNetworkError = true
            )
        }
    }

    private fun extractServerErrorMessage(body: String, code: Int, fallbackReason: String): String {
        if (body.isNotBlank()) {
            try {
                val obj = JSONObject(body)
                for (key in listOf("error", "message", "detail", "msg")) {
                    val msg = obj.optString(key, "").trim()
                    if (msg.isNotEmpty() && msg != "null") return "HTTP $code: $msg"
                }
            } catch (_: Exception) {
                if (body.length < 180) return "HTTP $code: $body"
            }
        }
        return when (code) {
            401 -> "HTTP 401: Session expired or invalid credentials."
            403 -> "HTTP 403: Permission denied by LunaSynq server."
            404 -> "HTTP 404: Endpoint not found on LunaSynq server."
            409 -> "HTTP 409: Conflict or duplicate submission rejected by server."
            422 -> "HTTP 422: Validation error from LunaSynq server."
            else -> "HTTP $code: ${fallbackReason.ifBlank { "Request failed" }}"
        }
    }
}
