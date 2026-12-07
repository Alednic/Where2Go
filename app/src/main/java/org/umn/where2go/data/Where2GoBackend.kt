package org.umn.where2go.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.umn.where2go.BuildConfig
import org.umn.where2go.data.remote.toFriendly
import org.umn.where2go.data.session.SessionStore
import org.umn.where2go.data.session.StoredSession
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** Minimal Supabase Auth and PostgREST client. Uses only the app's public publishable key. */
object Where2GoBackend {
    private const val CONNECT_TIMEOUT = 15_000
    private const val READ_TIMEOUT = 20_000

    data class Session(val accessToken: String, val refreshToken: String, val userId: String, val expiresAt: Long, val isAnonymous: Boolean = false)
    data class Profile(val id: String, val name: String, val email: String, val username: String, val bio: String, val role: String, val avatarUrl: String = "", val points: Int = 0, val createdAt: String = "")
    data class PlaceSubmission(val id: Long, val name: String, val category: String, val address: String, val status: String)
    data class Rank(val name: String, val score: Int, val place: String = "")
    data class BusinessStats(val placeId: Long, val name: String, val checkIns: Int, val leadingVibe: String)
    data class CheckInHistory(val id: Long, val placeId: Int, val placeName: String, val placeAddress: String,
                              val imageUrl: String?, val vibe: String, val tags: List<String>, val rating: Int?, val createdAt: String,
                              // Info offline-first: kunci lokal, status sinkron, dan data untuk mengedit.
                              val requestId: String = "", val syncState: String = "SYNCED", val comment: String = "",
                              val localPhotoPath: String? = null, val points: Int? = null, val error: String? = null)
    data class AccountInfo(val email: String, val phone: String)
    data class FavoritePlace(val id: Int, val name: String, val address: String, val imageUrl: String?)
    data class OwnerCheckIn(val placeId: Long, val placeName: String, val createdAt: String, val vibe: String,
                            val tags: List<String>, val rating: Int?, val comment: String, val author: String, val visitorKey: String)

    /** Riwayat check-in milik pengguna yang login, terbaru lebih dulu. */
    fun myCheckIns(context: Context): List<CheckInHistory> {
        val s = currentSession(context) ?: return emptyList()
        val response = request("/rest/v1/check_ins?select=id,place_id,vibe,comfort_tags,activity_tags,place_rating,created_at," +
            "places(name,address,image_url)&user_id=eq.${s.userId}&order=created_at.desc&limit=200", "GET", null, s.accessToken)
        ensureSuccess(response, "Riwayat check-in gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { row ->
            val place = row.optJSONObject("places")
            CheckInHistory(
                id = row.optLong("id"), placeId = row.optInt("place_id"),
                placeName = place?.cleanString("name").orEmpty().ifBlank { "Tempat #${row.optInt("place_id")}" },
                placeAddress = place?.cleanString("address").orEmpty(),
                imageUrl = place?.cleanString("image_url")?.ifBlank { null },
                vibe = row.optString("vibe"),
                tags = row.strings("comfort_tags") + row.strings("activity_tags"),
                rating = row.optInt("place_rating", 0).takeIf { it in 1..5 },
                createdAt = row.optString("created_at")
            )
        } }
    }

    fun account(context: Context): AccountInfo {
        val s = requireSession(context)
        val response = request("/auth/v1/user", "GET", null, s.accessToken)
        ensureSuccess(response, "Data akun gagal dimuat.")
        val json = JSONObject(response.body)
        return AccountInfo(json.cleanString("email"), json.optJSONObject("user_metadata")?.cleanString("phone").orEmpty())
    }

    /** Nomor HP disimpan di metadata akun Supabase; password hanya diubah kalau diisi. */
    fun updateAccount(context: Context, phone: String, newPassword: String?) {
        val s = requireSession(context)
        val body = JSONObject().put("data", JSONObject().put("phone", phone.trim()))
        if (!newPassword.isNullOrBlank()) body.put("password", newPassword)
        val response = request("/auth/v1/user", "PUT", body, s.accessToken)
        ensureSuccess(response, "Data akun gagal disimpan.")
    }

    fun favoritePlaces(context: Context): List<FavoritePlace> {
        val ids = favoritePlaceIds(context)
        if (ids.isEmpty()) return emptyList()
        val s = requireSession(context)
        val response = request("/rest/v1/places?select=id,name,address,image_url&id=in.(${ids.joinToString(",")})&order=name.asc",
            "GET", null, s.accessToken)
        ensureSuccess(response, "Tempat favorit gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let {
            FavoritePlace(it.optInt("id"), it.cleanString("name"), it.cleanString("address"), it.cleanString("image_url").ifBlank { null })
        } }
    }

    /** Check-in di tempat milik pemilik usaha. Butuh supabase/owner_insights_migration.sql. */
    fun ownerCheckIns(context: Context): List<OwnerCheckIn> {
        val s = requireSession(context)
        val response = request("/rest/v1/rpc/owner_place_checkins", "POST", JSONObject(), s.accessToken)
        if (response.status == 404 || response.body.contains("owner_place_checkins")) {
            throw IOException("Statistik belum aktif. Jalankan supabase/owner_insights_migration.sql di Supabase SQL Editor.")
        }
        ensureSuccess(response, "Statistik kunjungan gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { row ->
            OwnerCheckIn(row.optLong("place_id"), row.cleanString("place_name"), row.optString("created_at"),
                row.optString("vibe"), row.strings("tags"), row.optInt("place_rating", 0).takeIf { it in 1..5 },
                row.cleanString("comment"), row.cleanString("author").ifBlank { "Pengguna Where2Go" }, row.optString("visitor_key"))
        } }
    }

    /** Peringkat semua tempat berdasarkan jumlah check-in (1 = terbanyak). */
    fun placeRanks(context: Context): Map<Long, Int> {
        val s = requireSession(context)
        val response = request("/rest/v1/places?select=id,check_in_count&order=check_in_count.desc,id.asc&limit=500",
            "GET", null, s.accessToken)
        ensureSuccess(response, "Peringkat tempat gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.optLong("id") }
            .mapIndexed { index, id -> id to index + 1 }.toMap()
    }

    /** Data lengkap satu tempat untuk form edit admin. */
    data class EditablePlace(
        val id: Long, val name: String, val address: String, val phone: String, val category: String,
        val description: String, val openingHours: String, val imageUrl: String?, val facilities: List<String>,
        val cardTags: List<String>, val minOrder: Int, val priceLevel: String, val latitude: Double?, val longitude: Double?,
        val isActive: Boolean = true,
        val priceMin: Int? = null,
        val priceMax: Int? = null
    )

    fun adminPlaces(context: Context): List<EditablePlace> {
        val s = requireSession(context)
        // select=* supaya tetap jalan walau kolom is_active belum dibuat.
        val response = request("/rest/v1/places?select=*&order=name.asc", "GET", null, s.accessToken)
        ensureSuccess(response, "Daftar tempat gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { r ->
            EditablePlace(
                r.optLong("id"), r.cleanString("name"), r.cleanString("address"), r.cleanString("phone"),
                r.cleanString("category").ifBlank { "Lainnya" }, r.cleanString("description"), r.cleanString("opening_hours"),
                r.cleanString("image_url").ifBlank { null }, r.strings("facilities"), r.strings("card_tags"),
                r.optInt("min_order"), r.cleanString("price_level").ifBlank { "MEDIUM" },
                r.optDouble("latitude", Double.NaN).takeUnless { it.isNaN() },
                r.optDouble("longitude", Double.NaN).takeUnless { it.isNaN() },
                r.optBoolean("is_active", true),
                r.optInt("price_min", -1).takeIf { it >= 0 && !r.isNull("price_min") },
                r.optInt("price_max", -1).takeIf { it >= 0 && !r.isNull("price_max") }
            )
        } }
    }

    /* ---------- Status & hapus tempat (admin atau pemilik) ---------- */

    private fun rpcOrExplain(context: Context, name: String, body: JSONObject, fallback: String): HttpResult {
        val s = requireSession(context)
        val response = request("/rest/v1/rpc/$name", "POST", body, s.accessToken)
        if (response.status == 404 || (response.status !in 200..299 && response.body.contains(name))) {
            throw IOException("Fitur ini belum aktif. Jalankan supabase/places_status_subscription_migration.sql di Supabase.")
        }
        ensureSuccess(response, fallback)
        return response
    }

    fun setPlaceActive(context: Context, placeId: Long, active: Boolean) {
        rpcOrExplain(context, "set_place_active", JSONObject().put("target_id", placeId).put("active", active),
            "Status tempat gagal diubah.")
    }

    fun deletePlace(context: Context, placeId: Long) {
        rpcOrExplain(context, "delete_place", JSONObject().put("target_id", placeId), "Tempat gagal dihapus.")
    }

    fun cancelSubmission(context: Context, submissionId: Long) {
        val s = requireSession(context)
        val response = request("/rest/v1/place_submissions?id=eq.$submissionId", "DELETE", null, s.accessToken)
        ensureSuccess(response, "Pendaftaran gagal dibatalkan.")
    }

    /**
     * Isi "Tempat Anda" di Dashboard: tempat yang sudah tayang diambil dari tabel places (jadi ikut berubah
     * kalau admin mengedit), ditambah pendaftaran yang masih menunggu atau ditolak.
     */
    data class OwnedPlace(val placeId: Long?, val submissionId: Long?, val name: String, val address: String,
                          val status: String, val imageUrl: String?)

    fun myOwnedPlaces(context: Context): List<OwnedPlace> {
        val s = currentSession(context) ?: return emptyList()
        val placesRes = request("/rest/v1/places?select=*&owner_id=eq.${s.userId}&order=name.asc", "GET", null, s.accessToken)
        ensureSuccess(placesRes, "Tempat usaha gagal dimuat.")
        val placeRows = JSONArray(placesRes.body)
        val live = (0 until placeRows.length()).mapNotNull { i -> placeRows.optJSONObject(i)?.let {
            OwnedPlace(it.optLong("id"), null, it.cleanString("name"), it.cleanString("address"),
                if (it.optBoolean("is_active", true)) "ACTIVE" else "INACTIVE", it.cleanString("image_url").ifBlank { null })
        } }
        val subRes = request("/rest/v1/place_submissions?select=id,name,address,status,image_url&owner_id=eq.${s.userId}" +
            "&status=neq.APPROVED&order=created_at.desc", "GET", null, s.accessToken)
        ensureSuccess(subRes, "Pendaftaran gagal dimuat.")
        val subRows = JSONArray(subRes.body)
        val pending = (0 until subRows.length()).mapNotNull { i -> subRows.optJSONObject(i)?.let {
            OwnedPlace(null, it.optLong("id"), it.cleanString("name"), it.cleanString("address"),
                it.cleanString("status"), it.cleanString("image_url").ifBlank { null })
        } }
        return pending + live
    }

    /* ---------- Langganan Partner Pro ---------- */

    /** Tanggal berakhir langganan (ISO) kalau masih aktif, null kalau belum berlangganan. */
    fun partnerSubscriptionExpiry(context: Context): String? {
        val s = currentSession(context) ?: return null
        val response = request("/rest/v1/partner_subscriptions?select=expires_at&user_id=eq.${s.userId}" +
            "&expires_at=gt.now&limit=1", "GET", null, s.accessToken)
        if (response.status !in 200..299) return null
        return JSONArray(response.body).optJSONObject(0)?.cleanString("expires_at")?.ifBlank { null }
    }

    /** MODE DEMO: langsung aktif tanpa pembayaran. Mengembalikan tanggal berakhir (ISO). */
    fun startPartnerSubscription(context: Context, plan: String): String {
        val response = rpcOrExplain(context, "start_partner_subscription", JSONObject().put("plan_code", plan),
            "Langganan gagal diaktifkan.")
        return response.body.trim().trim('"')
    }

    /** Simpan perubahan tempat. Server menolak kalau yang login bukan admin. */
    fun adminUpdatePlace(context: Context, place: EditablePlace) {
        val s = requireSession(context)
        val body = JSONObject()
            .put("name", place.name.trim()).put("address", place.address.trim()).put("phone", place.phone.trim())
            .put("category", place.category).put("description", place.description.trim())
            .put("opening_hours", place.openingHours.trim()).put("image_url", place.imageUrl ?: JSONObject.NULL)
            .put("facilities", JSONArray(place.facilities)).put("card_tags", JSONArray(place.cardTags))
            .put("min_order", place.minOrder).put("price_level", place.priceLevel)
            .put("latitude", place.latitude ?: JSONObject.NULL).put("longitude", place.longitude ?: JSONObject.NULL)
            .put("price_min", place.priceMin ?: JSONObject.NULL).put("price_max", place.priceMax ?: JSONObject.NULL)
        val response = request("/rest/v1/rpc/admin_update_place", "POST",
            JSONObject().put("target_id", place.id).put("changes", body), s.accessToken)
        if (response.status == 404 || response.body.contains("admin_update_place")) {
            throw IOException("Fitur edit belum aktif. Jalankan supabase/admin_edit_places_migration.sql di Supabase SQL Editor.")
        }
        ensureSuccess(response, "Perubahan tempat gagal disimpan.")
    }

    data class ContributorEntry(val rank: Int, val name: String, val avatarUrl: String, val points: Int,
                                val tags: Int, val checkIns: Int, val isMe: Boolean)
    data class PlaceEntry(val rank: Int, val placeId: Long, val name: String, val address: String, val imageUrl: String?, val checkIns: Int)

    /** Ranking kontributor (butuh supabase/ranking_board_migration.sql; kalau belum ada pakai data lama). */
    fun contributorBoard(context: Context): List<ContributorEntry> {
        val s = currentSession(context) ?: return emptyList()
        val response = request("/rest/v1/rpc/weekly_contributor_board", "POST", JSONObject(), s.accessToken)
        if (response.status !in 200..299) {
            return rankings(context, true).mapIndexed { i, r -> ContributorEntry(i + 1, r.name, "", 0, r.score, r.score, false) }
        }
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let {
            ContributorEntry(it.optInt("rank"), it.cleanString("display_name"), it.cleanString("avatar_url"),
                it.optInt("points"), it.optInt("tags"), it.optInt("check_ins"), it.optBoolean("is_me"))
        } }
    }

    fun placeBoard(context: Context): List<PlaceEntry> {
        val s = currentSession(context) ?: return emptyList()
        val response = request("/rest/v1/rpc/weekly_place_board", "POST", JSONObject(), s.accessToken)
        if (response.status !in 200..299) {
            return rankings(context, false).mapIndexed { i, r -> PlaceEntry(i + 1, 0, r.name, r.place, null, r.score) }
        }
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let {
            PlaceEntry(it.optInt("rank"), it.optLong("place_id"), it.cleanString("name"), it.cleanString("address"),
                it.cleanString("image_url").ifBlank { null }, it.optInt("check_ins"))
        } }
    }

    private fun JSONObject.cleanString(key: String): String = optString(key).takeUnless { it == "null" }.orEmpty()
    private fun JSONObject.strings(key: String): List<String> = optJSONArray(key)?.let { a ->
        (0 until a.length()).mapNotNull { a.optString(it).takeIf { v -> v.isNotBlank() && v != "null" } }
    } ?: emptyList()

    fun signIn(context: Context, email: String, password: String): Session {
        val result = request("/auth/v1/token?grant_type=password", "POST", JSONObject()
            .put("email", email.trim()).put("password", password), null)
        return parseAndSave(context, result)
    }

    fun signUp(context: Context, name: String, email: String, password: String): Session? {
        val result = request("/auth/v1/signup", "POST", JSONObject()
            .put("email", email.trim()).put("password", password)
            .put("data", JSONObject().put("display_name", name.trim())), null)
        val json = parseSuccess(result)
        // Supabase may require email confirmation; in that case it returns a user but no tokens.
        if (json.optString("access_token").isBlank()) return null
        return saveSession(context, json)
    }

    /** Link reset password dari email akan membuka aplikasi lewat alamat ini. */
    const val RESET_REDIRECT = "where2go://reset-password"

    /** Kirim email berisi link reset password. */
    fun sendPasswordReset(email: String) {
        val redirect = URLEncoder.encode(RESET_REDIRECT, Charsets.UTF_8.name())
        val result = request("/auth/v1/recover?redirect_to=$redirect", "POST", JSONObject().put("email", email.trim()), null)
        ensureSuccess(result, "Email reset password gagal dikirim.")
    }

    /** Simpan password baru memakai token sementara dari link reset password. */
    fun setNewPassword(recoveryAccessToken: String, newPassword: String) {
        val result = request("/auth/v1/user", "PUT", JSONObject().put("password", newPassword), recoveryAccessToken)
        ensureSuccess(result, "Password gagal diubah. Link mungkin sudah kedaluwarsa, minta link baru.")
    }

    fun signOut(context: Context) {
        val session = currentSession(context)
        if (session != null) runCatching { request("/auth/v1/logout", "POST", null, session.accessToken) }
        SessionStore.clearBlocking(context)
        // Data lokal milik akun ini ikut dihapus supaya akun lain tidak melihatnya.
        org.umn.where2go.data.local.AppDatabase.get(context).clearAllTables()
    }

    /**
     * Sesi login dari DataStore. Token kedaluwarsa diperbarui otomatis.
     * Saat offline (refresh gagal karena jaringan), sesi lama tetap dipakai supaya aplikasi tetap bisa dipakai;
     * sesi baru dianggap habis kalau server benar-benar menolaknya.
     */
    fun currentSession(context: Context): Session? {
        val stored = SessionStore.getBlocking(context) ?: return null
        val session = Session(stored.accessToken, stored.refreshToken, stored.userId, stored.expiresAtMillis, stored.isAnonymous)
        if (stored.expiresAtMillis > System.currentTimeMillis() + 60_000) return session
        val result = try {
            request("/auth/v1/token?grant_type=refresh_token", "POST",
                JSONObject().put("refresh_token", stored.refreshToken), null)
        } catch (offline: IOException) {
            return session
        }
        return if (result.status in 200..299) runCatching { parseAndSave(context, result) }.getOrNull() else null
    }

    fun saveProfile(context: Context, name: String, username: String, bio: String, avatarUrl: String? = null) {
        val s = requireSession(context)
        val body = JSONObject().put("id", s.userId).put("display_name", name.trim())
            .put("username", username.trim()).put("bio", bio.trim())
        avatarUrl?.let { body.put("avatar_url", it) }
        val response = request("/rest/v1/profiles?on_conflict=id", "POST", body, s.accessToken,
            "resolution=merge-duplicates,return=minimal")
        ensureSuccess(response, "Profil gagal disimpan.")
    }

    fun preferences(context: Context): Set<String> {
        val s = requireSession(context)
        val response = request("/rest/v1/user_preferences?select=tags&user_id=eq.${s.userId}&limit=1", "GET", null, s.accessToken)
        ensureSuccess(response, "Preferensi gagal dimuat.")
        return JSONArray(response.body).optJSONObject(0)?.optJSONArray("tags")?.let { a ->
            (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }.toSet()
        } ?: emptySet()
    }

    fun savePreferences(context: Context, tags: Set<String>) {
        val s = requireSession(context)
        val body = JSONObject().put("user_id", s.userId).put("tags", JSONArray(tags.toList()))
        val response = request("/rest/v1/user_preferences?on_conflict=user_id", "POST", body, s.accessToken,
            "resolution=merge-duplicates,return=minimal")
        ensureSuccess(response, "Preferensi gagal disimpan.")
    }

    fun profile(context: Context): Profile? {
        val s = currentSession(context) ?: return null
        val response = request("/rest/v1/profiles?select=id,display_name,email,username,bio,role,avatar_url,points,created_at&id=eq.${s.userId}&limit=1",
            "GET", null, s.accessToken)
        ensureSuccess(response, "Profil gagal dimuat.")
        val row = JSONArray(response.body).optJSONObject(0) ?: return null
        return Profile(row.optString("id"), row.optString("display_name", "Pengguna Where2Go"),
            row.cleanString("email"), row.cleanString("username"), row.cleanString("bio"), row.optString("role", "user"),
            row.cleanString("avatar_url"), row.optInt("points"), row.cleanString("created_at"))
    }

    fun favoritePlaceIds(context: Context): Set<Int> {
        val s = currentSession(context) ?: return emptySet()
        val response = request("/rest/v1/favorite_places?select=place_id&user_id=eq.${s.userId}", "GET", null, s.accessToken)
        ensureSuccess(response, "Favorit gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.optInt("place_id") }.toSet()
    }

    fun setFavorite(context: Context, placeId: Int, favorite: Boolean) {
        val s = requireSession(context)
        val response = if (favorite) {
            request("/rest/v1/favorite_places?on_conflict=user_id,place_id", "POST",
                JSONObject().put("user_id", s.userId).put("place_id", placeId), s.accessToken,
                "resolution=ignore-duplicates,return=minimal")
        } else {
            request("/rest/v1/favorite_places?user_id=eq.${s.userId}&place_id=eq.$placeId", "DELETE", null, s.accessToken)
        }
        ensureSuccess(response, "Favorit gagal disimpan.")
    }

    fun placeReviews(context: Context, placeId: Int): List<org.umn.where2go.data.Review> {
        val s = currentSession(context) ?: return emptyList()
        val response = request("/rest/v1/rpc/place_reviews", "POST",
            JSONObject().put("requested_place_id", placeId), s.accessToken)
        ensureSuccess(response, "Ulasan gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { index ->
            rows.optJSONObject(index)?.let { row ->
                val createdAt = row.optString("created_at")
                org.umn.where2go.data.Review(
                    id = row.optLong("review_id").toInt(), placeId = placeId,
                    author = row.optString("author", "Pengguna Where2Go"),
                    vibe = when (row.optString("vibe")) {
                        "QUIET" -> org.umn.where2go.data.Vibe.QUIET
                        "STUDY" -> org.umn.where2go.data.Vibe.STUDY
                        "LIVELY" -> org.umn.where2go.data.Vibe.LIVELY
                        else -> org.umn.where2go.data.Vibe.UNKNOWN
                    },
                    comment = row.cleanString("comment"), timeAgo = createdAt,
                    photoUrl = row.cleanString("photo_url").ifBlank { null },
                    points = row.optInt("points_earned", 10),
                    rating = row.optInt("place_rating", 0).takeIf { it in 1..5 }
                )
            }
        }
    }

    fun uploadProfilePhoto(context: Context, uri: Uri): String = uploadPhoto(context, uri, "profile-photos")
    fun uploadCheckInPhoto(context: Context, uri: Uri): String = uploadPhoto(context, uri, "checkin-photos")

    /* ---------- Feedback ke developer ---------- */

    data class Feedback(
        val id: Long, val category: String, val rating: Int?, val message: String, val screenshotUrl: String?,
        val placeId: Int?, val placeName: String?, val status: String, val reply: String?, val createdAt: String,
        val deviceInfo: String, val appVersion: String
    )
    data class FeedbackSummary(val total: Int, val newCount: Int, val bugs: Int, val ideas: Int, val placeReports: Int,
                               val avgRating: Double?, val ratingCount: Int)

    fun submitFeedback(context: Context, category: String, rating: Int?, message: String,
                       screenshot: Uri?, placeId: Int? = null) {
        val s = requireSession(context)
        val shot = screenshot?.let { uploadPhoto(context, it, "feedback-screenshots") }
        val body = JSONObject().put("user_id", s.userId).put("category", category)
            .put("rating", rating ?: JSONObject.NULL).put("message", message.trim())
            .put("screenshot_url", shot ?: JSONObject.NULL).put("place_id", placeId ?: JSONObject.NULL)
            .put("app_version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            .put("device_info", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        val response = request("/rest/v1/app_feedback", "POST", body, s.accessToken, "return=minimal")
        if (response.status == 404 || response.body.contains("app_feedback")) {
            throw IOException("Fitur masukan belum aktif. Jalankan supabase/reviews_budget_feedback_migration.sql di Supabase.")
        }
        ensureSuccess(response, "Masukan gagal dikirim.")
    }

    /** Masukan milik pengguna sendiri; untuk admin semua masukan (RLS yang menentukan). */
    fun feedbackList(context: Context): List<Feedback> {
        val s = requireSession(context)
        val response = request("/rest/v1/app_feedback?select=*,places(name)&order=created_at.desc&limit=200",
            "GET", null, s.accessToken)
        ensureSuccess(response, "Masukan gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { r ->
            Feedback(r.optLong("id"), r.cleanString("category"), r.optInt("rating", 0).takeIf { it in 1..5 },
                r.cleanString("message"), r.cleanString("screenshot_url").ifBlank { null },
                r.optInt("place_id", -1).takeIf { it >= 0 && !r.isNull("place_id") },
                r.optJSONObject("places")?.cleanString("name")?.ifBlank { null },
                r.cleanString("status"), r.cleanString("admin_reply").ifBlank { null }, r.cleanString("created_at"),
                r.cleanString("device_info"), r.cleanString("app_version"))
        } }
    }

    fun respondFeedback(context: Context, id: Long, status: String, reply: String) {
        rpcOrExplain(context, "admin_respond_feedback",
            JSONObject().put("feedback_id", id).put("new_status", status).put("reply", reply), "Balasan gagal disimpan.")
    }

    fun feedbackSummary(context: Context): FeedbackSummary? {
        val s = requireSession(context)
        val response = request("/rest/v1/rpc/feedback_summary", "POST", JSONObject(), s.accessToken)
        if (response.status !in 200..299) return null
        val r = JSONArray(response.body).optJSONObject(0) ?: return null
        return FeedbackSummary(r.optInt("total"), r.optInt("new_count"), r.optInt("bug_count"), r.optInt("idea_count"),
            r.optInt("place_count"), r.optDouble("avg_rating", Double.NaN).takeUnless { it.isNaN() }, r.optInt("rating_count"))
    }

    fun submitBusiness(context: Context, name: String, category: String, address: String,
                       phone: String, description: String, openingHours: String, facilities: Set<String>,
                       cardTags: Set<String>, minOrder: Int, latitude: Double?, longitude: Double?, imageUrl: String?,
                       priceMin: Int? = null, priceMax: Int? = null) {
        val s = requireSession(context)
        val body = JSONObject().put("owner_id", s.userId).put("name", name.trim())
            .put("category", category).put("address", address.trim()).put("phone", phone.trim())
            .put("description", description.trim())
            .put("opening_hours", openingHours.trim())
            .put("facilities", JSONArray(facilities.toList()))
            .put("card_tags", JSONArray(cardTags.toList()))
            .put("min_order", minOrder)
            .put("image_url", imageUrl ?: JSONObject.NULL)
            .put("latitude", latitude ?: JSONObject.NULL).put("longitude", longitude ?: JSONObject.NULL)
            .put("status", "PENDING")
        // Range budget hanya dikirim kalau diisi, supaya tetap jalan sebelum migration dijalankan.
        if (priceMin != null) body.put("price_min", priceMin)
        if (priceMax != null) body.put("price_max", priceMax)
        val response = request("/rest/v1/place_submissions", "POST", body, s.accessToken, "return=minimal")
        ensureSuccess(response, "Pendaftaran tempat gagal disimpan.")
    }

    fun uploadBusinessPhoto(context: Context, uri: Uri): String {
        return uploadPhoto(context, uri, "place-photos")
    }

    private fun uploadPhoto(context: Context, uri: Uri, bucket: String): String {
        val session = requireSession(context)
        val contentType = context.contentResolver.getType(uri)?.takeIf { it == "image/jpeg" || it == "image/png" }
            ?: throw IOException("Foto harus berformat JPG atau PNG.")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Foto tidak dapat dibaca.")
        if (bytes.size > 5 * 1024 * 1024) throw IOException("Ukuran foto maksimal 5 MB.")
        val ext = if (contentType == "image/png") "png" else "jpg"
        val objectPath = "${session.userId}/${UUID.randomUUID()}.$ext"
        val base = BuildConfig.SUPABASE_URL.trimEnd('/')
        val conn = (URL("$base/storage/v1/object/$bucket/$objectPath").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = CONNECT_TIMEOUT; readTimeout = READ_TIMEOUT; doOutput = true
            setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer ${session.accessToken}")
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("x-upsert", "false")
        }
        try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val error = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val detail = runCatching { JSONObject(error).optString("message") }.getOrNull().orEmpty()
                throw IOException(detail.ifBlank { "Upload foto gagal (HTTP $code)." })
            }
        } catch (e: IOException) {
            throw e.toFriendly()
        } finally { conn.disconnect() }
        return "$base/storage/v1/object/public/$bucket/$objectPath"
    }

    fun myBusinesses(context: Context): List<PlaceSubmission> {
        val s = currentSession(context) ?: return emptyList()
        val response = request("/rest/v1/place_submissions?select=id,name,category,address,status&owner_id=eq.${s.userId}&order=created_at.desc",
            "GET", null, s.accessToken)
        ensureSuccess(response, "Daftar usaha gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { PlaceSubmission(
            it.optLong("id"), it.optString("name"), it.optString("category"), it.optString("address"), it.optString("status")) } }
    }

    fun pendingBusinesses(context: Context): List<PlaceSubmission> {
        val s = requireSession(context)
        val response = request("/rest/v1/place_submissions?select=id,name,category,address,status&status=eq.PENDING&order=created_at.asc",
            "GET", null, s.accessToken)
        ensureSuccess(response, "Daftar peninjauan gagal dimuat.")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { PlaceSubmission(
            it.optLong("id"), it.optString("name"), it.optString("category"), it.optString("address"), it.optString("status")) } }
    }

    fun reviewBusiness(context: Context, id: Long, approve: Boolean) {
        val s = requireSession(context)
        val result = request("/rest/v1/rpc/review_place_submission", "POST",
            JSONObject().put("submission_id", id).put("approved", approve), s.accessToken)
        ensureSuccess(result, "Perubahan status tidak berhasil disimpan.")
    }

    fun businessStats(context: Context): List<BusinessStats> {
        val s = requireSession(context)
        val result = request("/rest/v1/rpc/owner_dashboard_stats", "POST", JSONObject(), s.accessToken)
        ensureSuccess(result, "Statistik usaha gagal dimuat.")
        val rows = JSONArray(result.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { row ->
            BusinessStats(row.optLong("place_id"), row.optString("name"), row.optInt("check_ins"), row.optString("leading_vibe", "Belum ada"))
        } }
    }

    fun rankings(context: Context, contributors: Boolean): List<Rank> {
        val session = currentSession(context) ?: return emptyList()
        val rpc = if (contributors) "weekly_top_contributors" else "weekly_top_places"
        val result = request("/rest/v1/rpc/$rpc", "POST", JSONObject(), session.accessToken)
        ensureSuccess(result, "Ranking gagal dimuat.")
        val rows = JSONArray(result.body)
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { row ->
            Rank(row.optString(if (contributors) "display_name" else "name", "Tempat"),
                row.optInt("check_ins"), row.optString("address"))
        } }
    }

    private fun requireSession(context: Context) = currentSession(context)
        ?: throw IOException("Sesi tidak tersedia. Silakan masuk kembali.")

    private fun parseAndSave(context: Context, result: HttpResult): Session = saveSession(context, parseSuccess(result))

    private fun saveSession(context: Context, json: JSONObject): Session {
        val user = json.optJSONObject("user") ?: throw IOException("Supabase tidak mengembalikan data akun.")
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        val id = user.optString("id")
        if (access.isBlank() || refresh.isBlank() || id.isBlank()) throw IOException("Sesi masuk tidak lengkap.")
        val exp = json.optLong("expires_at").takeIf { it > 0 } ?: System.currentTimeMillis()/1000 + json.optLong("expires_in", 3600)
        val isAnonymous = user.optBoolean("is_anonymous") || user.optJSONObject("app_metadata")?.optString("provider") == "anonymous"
        SessionStore.saveBlocking(context, StoredSession(access, refresh, id, exp * 1000, isAnonymous))
        return Session(access, refresh, id, exp * 1000, isAnonymous)
    }

    private data class HttpResult(val status: Int, val body: String)
    private fun parseSuccess(result: HttpResult): JSONObject {
        ensureSuccess(result, "Autentikasi Supabase gagal.")
        return JSONObject(result.body)
    }
    private fun ensureSuccess(result: HttpResult, fallback: String) {
        if (result.status !in 200..299) {
            val message = runCatching {
                val json = JSONObject(result.body)
                json.optString("message")
                    .ifBlank { json.optString("msg") }
                    .ifBlank { json.optString("error_description") }
                    .ifBlank { json.optString("error") }
            }.getOrNull().orEmpty()
            throw IOException(message.ifBlank { fallback })
        }
    }
    private fun request(path: String, method: String, body: JSONObject?, token: String?, prefer: String? = null): HttpResult {
        val base = BuildConfig.SUPABASE_URL.trimEnd('/')
        val key = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        require(base.startsWith("https://") && key.isNotBlank()) { "Konfigurasi Supabase belum tersedia." }
        val c = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = CONNECT_TIMEOUT; readTimeout = READ_TIMEOUT
            setRequestProperty("apikey", key); setRequestProperty("Accept", "application/json")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (prefer != null) setRequestProperty("Prefer", prefer)
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json") }
        }
        try {
            body?.let { c.outputStream.use { out -> out.write(it.toString().toByteArray(Charsets.UTF_8)) } }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            return HttpResult(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } catch (e: IOException) {
            // "Unable to resolve host …" dll. diganti pesan yang bisa dipahami pengguna.
            throw e.toFriendly()
        } finally { c.disconnect() }
    }
}
