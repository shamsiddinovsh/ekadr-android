package uz.ekadr.employee.core.network

import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.serializer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import uz.ekadr.employee.BuildConfig
import uz.ekadr.employee.core.l10n.Localizer
import uz.ekadr.employee.core.security.TokenStore
import uz.ekadr.employee.data.model.AuthSession
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Placeholder for requests / responses without a body. */
@Serializable
class Empty

/**
 * Typed HTTP client for the eKadr API (`docs/api/EMPLOYEE_API.md`).
 *
 * * Envelope `{"data": …}`; errors `{"error": {"code", "message", "fields"}}`.
 * * JSON keys are snake_case on the wire, camelCase in Kotlin. Dates are ISO 8601.
 * * Bearer token from [TokenStore]; an expired access token is refreshed once (single flight),
 *   and a failed refresh ends the session ([onSessionExpired]).
 * * 404 / 405 / 501 without an error body → `not_implemented`: the endpoint is not built yet.
 * * Nothing is logged: no tokens, bodies, coordinates or face images.
 */
class APIClient(val baseURL: String?, val tokens: TokenStore) {
    /** Called when the session can no longer be refreshed (logout everywhere, revoked, expired). */
    var onSessionExpired: (() -> Unit)? = null

    // No disk cache / cookies for personal data.
    private val http = OkHttpClient.Builder()
        .cache(null)
        .callTimeout(20, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private var refreshTask: CompletableDeferred<Unit>? = null

    companion object {
        val json = Json {
            namingStrategy = JsonNamingStrategy.SnakeCase
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
            coerceInputValues = true
        }

        private val clientHeader: String =
            "android-employee/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE})"
    }

    // MARK: Requests

    suspend inline fun <reified T> get(path: String, query: Map<String, String> = emptyMap(), auth: Boolean = true): T =
        perform(serializer<T>(), "GET", path, query, null, null, auth, null, false)

    suspend inline fun <reified T, reified B> post(path: String, body: B, auth: Boolean = true, idempotencyKey: String? = null): T =
        perform(serializer<T>(), "POST", path, emptyMap(), encode(body), "application/json", auth, idempotencyKey, false)

    suspend inline fun <reified T, reified B> patch(path: String, body: B): T =
        perform(serializer<T>(), "PATCH", path, emptyMap(), encode(body), "application/json", true, null, false)

    suspend fun delete(path: String) {
        perform(Empty.serializer(), "DELETE", path, emptyMap(), null, null, true, null, false)
    }

    /** Sends without expecting a body back (204 or any `data`). */
    suspend inline fun <reified B> postVoid(path: String, body: B, auth: Boolean = true) {
        perform(Empty.serializer(), "POST", path, emptyMap(), encode(body), "application/json", auth, null, false)
    }

    inline fun <reified B> encode(body: B): ByteArray = json.encodeToString(serializer<B>(), body).toByteArray()

    data class UploadFile(val name: String, val filename: String, val mime: String, val data: ByteArray)

    /**
     * `multipart/form-data` upload kept in memory (face captures are never written to disk).
     * Several files go in ONE request (face enrollment sends front, left and right together).
     */
    suspend inline fun <reified T> upload(path: String, fields: Map<String, String>, files: List<UploadFile>): T {
        val boundary = "ek-${UUID.randomUUID()}"
        val builder = MultipartBody.Builder(boundary).setType(MultipartBody.FORM)
        fields.forEach { (k, v) -> builder.addFormDataPart(k, v) }
        files.forEach { f -> builder.addFormDataPart(f.name, f.filename, f.data.toRequestBody(f.mime.toMediaType())) }
        return performBody(serializer<T>(), "POST", path, emptyMap(), builder.build(), true, null, false)
    }

    suspend fun <T> perform(
        ser: KSerializer<T>, method: String, path: String, query: Map<String, String>, body: ByteArray?,
        contentType: String?, auth: Boolean, idempotencyKey: String?, retried: Boolean,
    ): T {
        val rb = body?.toRequestBody((contentType ?: "application/json").toMediaType())
        return performBody(ser, method, path, query, rb, auth, idempotencyKey, retried, body, contentType)
    }

    suspend fun <T> performBody(
        ser: KSerializer<T>, method: String, path: String, query: Map<String, String>, body: RequestBody?,
        auth: Boolean, idempotencyKey: String?, retried: Boolean,
        rawBody: ByteArray? = null, rawContentType: String? = null,
    ): T {
        val base = baseURL ?: throw APIError.notConfigured
        if (auth && tokens.isAccessTokenExpiring && tokens.refreshToken != null && !retried) {
            refreshSession()
        }
        val urlBuilder = (base + path).toHttpUrlOrNull()?.newBuilder() ?: throw APIError.notConfigured
        query.toSortedMap().forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val url = urlBuilder.build()

        val req = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("Accept-Language", Localizer.language.name)
            .header("X-EKadr-Client", clientHeader)
        idempotencyKey?.let { req.header("Idempotency-Key", it) }
        if (auth) {
            val token = tokens.accessToken ?: throw APIError.sessionExpired
            req.header("Authorization", "Bearer $token")
        }
        val methodBody = body ?: if (method == "POST" || method == "PATCH") ByteArray(0).toRequestBody(null) else null
        req.method(method, methodBody)

        val (status, text) = withContext(Dispatchers.IO) {
            try {
                http.newCall(req.build()).execute().use { it.code to (it.body?.string() ?: "") }
            } catch (e: SocketTimeoutException) {
                throw APIError.timeout
            } catch (e: IOException) {
                throw APIError.offline
            }
        }
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val errorBody = runCatching { root?.get("error")?.let { json.decodeFromJsonElement<ErrorBody>(it) } }.getOrNull()

        if (status in 200..299) {
            @Suppress("UNCHECKED_CAST")
            if (ser == Empty.serializer()) return Empty() as T
            root?.get("data")?.let { d -> runCatching { return json.decodeFromJsonElement(ser, d) } }
            return try { json.decodeFromString(ser, text) } catch (e: Exception) { throw APIError.decoding }
        }

        if (status == 401 && auth && !retried && errorBody?.code != "invalid_credentials") {
            refreshSession()
            val again = rawBody?.toRequestBody((rawContentType ?: "application/json").toMediaType()) ?: body
            return performBody(ser, method, path, query, again, auth, idempotencyKey, true, rawBody, rawContentType)
        }
        if (errorBody != null) {
            if (status == 401 && auth) expireSession()
            throw APIError(errorBody.code, status, errorBody.fields ?: emptyMap())
        }
        if (status in setOf(404, 405, 501)) throw APIError.notImplemented("$method $path")
        if (status == 401) { expireSession(); throw APIError.sessionExpired }
        if (status >= 500) throw APIError.server(status)
        throw APIError("unknown", status)
    }

    // MARK: Session refresh

    /** One refresh at a time; concurrent 401s wait for the same refresh. */
    suspend fun refreshSession() {
        refreshTask?.let { return it.await() }
        val refresh = tokens.refreshToken ?: run { expireSession(); throw APIError.sessionExpired }
        val task = CompletableDeferred<Unit>()
        refreshTask = task
        try {
            val s = perform(AuthSession.serializer(), "POST", "auth/refresh", emptyMap(),
                encode(RefreshBody(refresh)), "application/json", false, null, true)
            tokens.save(s.accessToken, s.refreshToken, s.expiresIn)
            task.complete(Unit)
        } catch (e: APIError) {
            val err = if (e.isTransient) e else { expireSession(); APIError.sessionExpired } // keep the session if the network is down
            task.completeExceptionally(err)
            throw err
        } catch (e: Exception) {
            expireSession()
            task.completeExceptionally(APIError.sessionExpired)
            throw APIError.sessionExpired
        } finally {
            refreshTask = null
        }
    }

    private fun expireSession() {
        tokens.clear()
        onSessionExpired?.invoke()
    }

    @Serializable
    data class RefreshBody(val refreshToken: String)

    @Serializable
    data class ErrorBody(val code: String, val message: String? = null, val fields: Map<String, String>? = null)
}

@Suppress("unused")
private fun JsonObject.has(key: String) = containsKey(key)
