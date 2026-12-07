package org.umn.where2go.data.repository

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.umn.where2go.data.Place
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.local.AppDatabase
import org.umn.where2go.data.local.CheckInEntity
import org.umn.where2go.data.local.CheckInWithPlace
import org.umn.where2go.data.local.FavoriteEntity
import org.umn.where2go.data.local.ProfileEntity
import org.umn.where2go.data.local.SyncState
import org.umn.where2go.data.remote.PlacesRemoteDataSource
import org.umn.where2go.data.remote.ProfileRemoteDataSource
import org.umn.where2go.data.sync.ConnectivityObserver
import org.umn.where2go.data.sync.SyncScheduler
import java.io.File
import java.util.UUID

/*
 * Repository = satu pintu data untuk ViewModel.
 * Pola offline-first:
 *  - BACA selalu dari Room (Flow), jadi UI tetap jalan tanpa internet.
 *  - TULIS ke Room dulu dengan status PENDING_*, lalu minta SyncWorker mengirimnya.
 *  - Data server masuk ke Room lewat refresh()/SyncWorker, tidak langsung ke UI.
 */

class PlaceRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = AppDatabase.get(appContext).placeDao()
    private val remote = PlacesRemoteDataSource(appContext)

    val places: Flow<List<Place>> = dao.observeActive().map { list -> list.map { it.toModel() } }

    suspend fun hasCache(): Boolean = withContext(Dispatchers.IO) { dao.count() > 0 }

    /** Ambil data terbaru dari server lalu simpan ke Room. Gagal (offline) tidak menghapus cache. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        dao.replaceAll(remote.fetchAll().map { it.toEntity() })
    }
}

class FavoriteRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = AppDatabase.get(appContext).favoriteDao()

    val favoriteIds: Flow<Set<Int>> = dao.observeIds().map { it.toSet() }

    /** Ubah favorit secara lokal (langsung tampil), lalu antrekan sinkron. */
    suspend fun toggle(placeId: Int) = withContext(Dispatchers.IO) {
        val current = dao.get(placeId)
        val isFavorite = current != null && current.pendingOp != "REMOVE"
        when {
            // Batal sebelum sempat terkirim: cukup hapus perubahan lokalnya.
            isFavorite && current?.pendingOp == "ADD" -> dao.delete(placeId)
            isFavorite -> dao.upsert(FavoriteEntity(placeId, "REMOVE"))
            current?.pendingOp == "REMOVE" -> dao.upsert(FavoriteEntity(placeId, null))
            else -> dao.upsert(FavoriteEntity(placeId, "ADD"))
        }
        SyncScheduler.requestSync(appContext)
    }
}

/** Data input check-in dari form. */
data class CheckInInput(
    val placeId: Int,
    val vibe: String,
    val comfortTags: List<String>,
    val activityTags: List<String>,
    val priceLevel: String,
    val comment: String,
    val placeRating: Int?,
    val photo: Uri? = null
)

class CheckInRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = AppDatabase.get(appContext).checkInDao()

    val myCheckIns: Flow<List<CheckInWithPlace>> = dao.observeVisible()

    /** CREATE offline-first: simpan di Room (PENDING_CREATE) lalu antrekan sinkron. */
    suspend fun create(input: CheckInInput): String = withContext(Dispatchers.IO) {
        val requestId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.upsert(
            CheckInEntity(
                requestId = requestId, remoteId = null, placeId = input.placeId, vibe = input.vibe,
                comfortTags = input.comfortTags, activityTags = input.activityTags, priceLevel = input.priceLevel,
                comment = input.comment.trim(), placeRating = input.placeRating, photoUrl = null,
                localPhotoPath = input.photo?.let { copyPhoto(it) }, pointsEarned = null,
                createdAt = now, updatedAt = now, syncState = SyncState.PENDING_CREATE,
                createdOffline = !ConnectivityObserver.isOnline(appContext)
            )
        )
        SyncScheduler.requestSync(appContext)
        requestId
    }

    /** UPDATE: ubah lokal; kalau belum pernah terkirim tetap PENDING_CREATE (dikirim sebagai data baru). */
    suspend fun update(requestId: String, vibe: String, comment: String, placeRating: Int?) = withContext(Dispatchers.IO) {
        val current = dao.get(requestId) ?: return@withContext
        val nextState = if (current.syncState == SyncState.PENDING_CREATE || current.remoteId == null) SyncState.PENDING_CREATE
        else SyncState.PENDING_UPDATE
        dao.upsert(current.copy(vibe = vibe, comment = comment.trim(), placeRating = placeRating,
            updatedAt = System.currentTimeMillis(), syncState = nextState, lastError = null))
        SyncScheduler.requestSync(appContext)
    }

    /** DELETE: yang belum pernah terkirim langsung dibuang; yang sudah di server ditandai PENDING_DELETE. */
    suspend fun delete(requestId: String) = withContext(Dispatchers.IO) {
        val current = dao.get(requestId) ?: return@withContext
        if (current.remoteId == null) {
            current.localPhotoPath?.let { File(it).delete() }
            dao.delete(requestId)
        } else {
            dao.upsert(current.copy(syncState = SyncState.PENDING_DELETE, updatedAt = System.currentTimeMillis()))
            SyncScheduler.requestSync(appContext)
        }
    }

    /** Coba kirim ulang check-in yang sebelumnya ditolak server. */
    suspend fun retry(requestId: String) = withContext(Dispatchers.IO) {
        val current = dao.get(requestId) ?: return@withContext
        dao.upsert(current.copy(syncState = if (current.remoteId == null) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE, lastError = null))
        SyncScheduler.requestSync(appContext)
    }

    /** Foto disalin ke penyimpanan aplikasi, karena izin baca URI galeri bisa hilang sebelum sinkron. */
    private fun copyPhoto(uri: Uri): String {
        val type = appContext.contentResolver.getType(uri)
        val ext = if (type == "image/png") "png" else "jpg"
        val dir = File(appContext.filesDir, "checkin_photos").apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.$ext")
        appContext.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
            ?: throw java.io.IOException("Foto tidak dapat dibaca.")
        if (file.length() > 5 * 1024 * 1024) { file.delete(); throw java.io.IOException("Ukuran foto maksimal 5 MB.") }
        return file.absolutePath
    }
}

class ProfileRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = AppDatabase.get(appContext).profileDao()
    private val remote = ProfileRemoteDataSource(appContext)

    val profile: Flow<ProfileEntity?> = dao.observe()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        remote.fetch()?.let { dao.upsert(it.toEntity()) }
    }

    /** Simpan profil langsung ke cache lokal setelah berhasil diubah online. */
    suspend fun cache(profile: Where2GoBackend.Profile) = withContext(Dispatchers.IO) {
        dao.upsert(ProfileEntity(profile.id, profile.name, profile.email, profile.username, profile.bio,
            profile.role, profile.avatarUrl, profile.points, profile.createdAt))
    }
}
