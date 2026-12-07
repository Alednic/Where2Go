package org.umn.where2go.data.remote

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.umn.where2go.BuildConfig
import org.umn.where2go.data.Where2GoBackend
import java.io.IOException

/** Error dari server Supabase (bukan masalah koneksi). [status] = kode HTTP. */
class RemoteException(val status: Int, message: String) : IOException(message)

/**
 * Klien HTTP Ktor untuk Supabase (PostgREST & Storage) dengan kotlinx.serialization.
 * - apikey (publishable key) selalu dikirim; token login ditambahkan per request lewat [authorize].
 * - ignoreUnknownKeys: kolom baru di database tidak membuat aplikasi lama error.
 * - explicitNulls = false: properti null tidak dikirim (kolom opsional tetap aman).
 */
object SupabaseHttp {
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    val client: HttpClient by lazy {
        HttpClient(Android) {
            expectSuccess = false
            install(ContentNegotiation) { json(json) }
            // Error jaringan mentah ("Unable to resolve host …") diganti pesan ramah OfflineException.
            HttpResponseValidator {
                handleResponseExceptionWithRequest { exception, _ -> throw exception.toFriendly() }
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 25_000
                socketTimeoutMillis = 25_000
            }
            defaultRequest {
                url(BuildConfig.SUPABASE_URL.trimEnd('/') + "/")
                header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            }
        }
    }

    /** Tambahkan token login. Dipanggil dari Dispatchers.IO. */
    fun HttpRequestBuilder.authorize(context: Context): String {
        val session = Where2GoBackend.currentSession(context) ?: throw RemoteException(401, "Sesi login habis. Silakan masuk lagi.")
        header(HttpHeaders.Authorization, "Bearer ${session.accessToken}")
        return session.userId
    }

    /** Lempar [RemoteException] berisi pesan dari Supabase kalau status bukan 2xx. */
    suspend fun HttpResponse.ensureOk(fallback: String): HttpResponse {
        if (status.isSuccess()) return this
        val body = runCatching { bodyAsText() }.getOrDefault("")
        val message = runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            listOf("message", "msg", "error_description", "error")
                .firstNotNullOfOrNull { k -> obj[k]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } }
        }.getOrNull()
        throw RemoteException(status.value, message ?: "$fallback (HTTP ${status.value})")
    }
}
