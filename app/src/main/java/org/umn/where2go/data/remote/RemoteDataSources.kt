package org.umn.where2go.data.remote

import android.content.Context
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.contentType
import org.umn.where2go.data.remote.SupabaseHttp.authorize
import org.umn.where2go.data.remote.SupabaseHttp.ensureOk
import java.io.File
import java.util.UUID

/** Sumber data online untuk tempat (tabel places). Hanya membaca; tempat dikelola admin/pemilik. */
class PlacesRemoteDataSource(private val context: Context) {
    suspend fun fetchAll(): List<PlaceDto> =
        SupabaseHttp.client.get("rest/v1/places") {
            runCatching { authorize(context) }  // tempat boleh dibaca tanpa login
            parameter("select", "*")
            parameter("order", "id.asc")
        }.ensureOk("Gagal memuat tempat").body()
}

/** Sumber data online untuk check-in milik pengguna (CRUD). */
class CheckInRemoteDataSource(private val context: Context) {

    suspend fun fetchMine(): List<CheckInDto> {
        var uid = ""
        return SupabaseHttp.client.get("rest/v1/check_ins") {
            uid = authorize(context)
            parameter("select", "id,place_id,user_id,vibe,comfort_tags,activity_tags,price_level,comment,place_rating," +
                "photo_url,points_earned,client_request_id,created_at")
            parameter("user_id", "eq.$uid")
            parameter("order", "created_at.desc")
            parameter("limit", 300)
        }.ensureOk("Gagal memuat riwayat check-in").body()
    }

    /**
     * CREATE yang idempoten: kalau baris dengan client_request_id yang sama sudah ada (sinkron diulang
     * setelah koneksi putus), server tidak membuat baris kedua; baris lama diambil dan dikembalikan.
     */
    suspend fun insert(build: (userId: String) -> CheckInInsertDto): CheckInDto {
        lateinit var dto: CheckInInsertDto
        val created: List<CheckInDto> = SupabaseHttp.client.post("rest/v1/check_ins") {
            val uid = authorize(context)
            dto = build(uid)
            parameter("on_conflict", "user_id,client_request_id")
            header("Prefer", "resolution=ignore-duplicates,return=representation")
            contentType(ContentType.Application.Json)
            setBody(dto)
        }.ensureOk("Check-in gagal disimpan").body()
        return created.firstOrNull() ?: findByRequestId(dto.clientRequestId)
            ?: throw RemoteException(409, "Check-in tidak ditemukan setelah disimpan.")
    }

    suspend fun findByRequestId(requestId: String): CheckInDto? =
        SupabaseHttp.client.get("rest/v1/check_ins") {
            val uid = authorize(context)
            parameter("select", "*")
            parameter("user_id", "eq.$uid")
            parameter("client_request_id", "eq.$requestId")
            parameter("limit", 1)
        }.ensureOk("Gagal mengecek check-in").body<List<CheckInDto>>().firstOrNull()

    /** UPDATE. Mengembalikan null kalau baris sudah tidak ada di server (dihapus dari perangkat lain). */
    suspend fun update(remoteId: Long, changes: CheckInUpdateDto): CheckInDto? =
        SupabaseHttp.client.patch("rest/v1/check_ins") {
            authorize(context)
            parameter("id", "eq.$remoteId")
            header("Prefer", "return=representation")
            contentType(ContentType.Application.Json)
            setBody(changes)
        }.ensureOk("Perubahan check-in gagal disimpan").body<List<CheckInDto>>().firstOrNull()

    /** DELETE bersifat idempoten: menghapus baris yang sudah tidak ada tetap dianggap berhasil. */
    suspend fun delete(remoteId: Long) {
        SupabaseHttp.client.delete("rest/v1/check_ins") {
            authorize(context)
            parameter("id", "eq.$remoteId")
        }.ensureOk("Check-in gagal dihapus")
    }

    /** Upload foto ulasan dari file lokal ke Storage, kembalikan URL publiknya. */
    suspend fun uploadPhoto(file: File): String {
        var path = ""
        SupabaseHttp.client.post {
            val uid = authorize(context)
            val ext = if (file.extension.equals("png", true)) "png" else "jpg"
            path = "checkin-photos/$uid/${UUID.randomUUID()}.$ext"
            url("storage/v1/object/$path")
            header("x-upsert", "false")
            contentType(if (ext == "png") ContentType.Image.PNG else ContentType.Image.JPEG)
            setBody(file.readBytes())
        }.ensureOk("Upload foto gagal")
        return org.umn.where2go.BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1/object/public/$path"
    }
}

/** Sumber data online untuk tempat favorit. */
class FavoriteRemoteDataSource(private val context: Context) {
    suspend fun fetchMine(): List<FavoriteDto> =
        SupabaseHttp.client.get("rest/v1/favorite_places") {
            val uid = authorize(context)
            parameter("select", "user_id,place_id")
            parameter("user_id", "eq.$uid")
        }.ensureOk("Gagal memuat favorit").body()

    /** Idempoten: menambah favorit yang sudah ada tidak membuat duplikat. */
    suspend fun add(placeId: Int) {
        SupabaseHttp.client.post("rest/v1/favorite_places") {
            val uid = authorize(context)
            parameter("on_conflict", "user_id,place_id")
            header("Prefer", "resolution=ignore-duplicates,return=minimal")
            contentType(ContentType.Application.Json)
            setBody(FavoriteDto(uid, placeId))
        }.ensureOk("Favorit gagal disimpan")
    }

    suspend fun remove(placeId: Int) {
        SupabaseHttp.client.delete("rest/v1/favorite_places") {
            val uid = authorize(context)
            parameter("user_id", "eq.$uid")
            parameter("place_id", "eq.$placeId")
        }.ensureOk("Favorit gagal dihapus")
    }
}

/** Sumber data online untuk profil sendiri (dibaca untuk cache offline). */
class ProfileRemoteDataSource(private val context: Context) {
    suspend fun fetch(): ProfileDto? =
        SupabaseHttp.client.get("rest/v1/profiles") {
            val uid = authorize(context)
            parameter("select", "id,display_name,email,username,bio,role,avatar_url,points,created_at")
            parameter("id", "eq.$uid")
            parameter("limit", 1)
        }.ensureOk("Gagal memuat profil").body<List<ProfileDto>>().firstOrNull()
}
