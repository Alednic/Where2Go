package org.umn.where2go.data.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.umn.where2go.MainActivity
import org.umn.where2go.R
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.local.AppDatabase
import org.umn.where2go.data.local.SyncState
import org.umn.where2go.data.remote.CheckInInsertDto
import org.umn.where2go.data.remote.CheckInRemoteDataSource
import org.umn.where2go.data.remote.CheckInUpdateDto
import org.umn.where2go.data.remote.FavoriteRemoteDataSource
import org.umn.where2go.data.remote.RemoteException
import org.umn.where2go.data.repository.PlaceRepository
import org.umn.where2go.data.repository.ProfileRepository
import org.umn.where2go.data.repository.toEntity
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/* ================================ KONEKSI ================================ */

object ConnectivityObserver {
    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Status online/offline yang berubah otomatis saat jaringan putus atau tersambung lagi. */
    fun observe(context: Context): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(isOnline(context)) }
            override fun onLost(network: Network) { trySend(isOnline(context)) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(isOnline(context)) }
        }
        trySend(isOnline(context))
        cm?.registerDefaultNetworkCallback(callback)
        awaitClose { cm?.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()
}

/* ================================ JADWAL SINKRON ================================ */

object SyncScheduler {
    private const val UNIQUE_NOW = "where2go-sync"
    private const val UNIQUE_PERIODIC = "where2go-sync-periodic"

    private val onlineOnly = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /**
     * Minta sinkron. Karena syarat "butuh internet", WorkManager menahan pekerjaan ini selama offline
     * dan menjalankannya OTOMATIS begitu koneksi kembali, tanpa tombol apa pun.
     */
    fun requestSync(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(onlineOnly)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Sinkron berkala (tiap ±1 jam saat online) supaya data tempat & poin tetap segar. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).setConstraints(onlineOnly).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun isRunning(context: Context): Flow<Boolean> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(UNIQUE_NOW)
            .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING } }
}

/* ================================ STATUS UNTUK UI ================================ */

sealed interface SyncStatus {
    data class Offline(val pending: Int) : SyncStatus
    data object Syncing : SyncStatus
    data class Pending(val count: Int) : SyncStatus
    data class Failed(val count: Int) : SyncStatus
    data object Synced : SyncStatus
}

object SyncStatusRepository {
    fun observe(context: Context): Flow<SyncStatus> {
        val db = AppDatabase.get(context)
        val pending = combine(db.checkInDao().observePendingCount(), db.favoriteDao().observePendingCount()) { a, b -> a + b }
        return combine(ConnectivityObserver.observe(context), pending, db.checkInDao().observeFailedCount(),
            SyncScheduler.isRunning(context)) { online, count, failed, running ->
            when {
                !online -> SyncStatus.Offline(count)
                running -> SyncStatus.Syncing
                count > 0 -> SyncStatus.Pending(count)
                failed > 0 -> SyncStatus.Failed(failed)
                else -> SyncStatus.Synced
            }
        }.distinctUntilChanged()
    }
}

/* ================================ PEKERJA SINKRON ================================ */

/**
 * Urutan: (1) kirim antrean perubahan lokal (push), (2) ambil data terbaru (pull).
 * Strategi konflik:
 *  - CREATE check-in idempoten lewat client_request_id → sinkron diulang tidak membuat data ganda.
 *  - UPDATE/DELETE: perubahan terakhir menang (last-write-wins) untuk data milik sendiri.
 *    Kalau baris sudah dihapus di server, perubahan lokal dibuang.
 *  - Favorit: tambah/hapus idempoten (ignore-duplicates; hapus yang tidak ada = tetap berhasil).
 *  - Saat pull, baris lokal yang masih PENDING tidak ditimpa data server.
 *  - Error jaringan → retry otomatis (backoff); ditolak server (4xx) → FAILED, ditampilkan ke pengguna.
 */
class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (Where2GoBackend.currentSession(context)?.isAnonymous != false) return Result.success()
        val db = AppDatabase.get(context)
        val checkIns = CheckInRemoteDataSource(context)
        val favorites = FavoriteRemoteDataSource(context)
        var syncedOfflineCreates = 0
        var pointsFromOffline = 0

        return try {
            // 1a. Favorit
            for (fav in db.favoriteDao().pending()) {
                if (fav.pendingOp == "ADD") favorites.add(fav.placeId) else favorites.remove(fav.placeId)
                if (fav.pendingOp == "REMOVE") db.favoriteDao().delete(fav.placeId)
                else db.favoriteDao().upsert(fav.copy(pendingOp = null))
            }

            // 1b. Check-in
            for (item in db.checkInDao().pending()) {
                try {
                    when (item.syncState) {
                        SyncState.PENDING_CREATE -> {
                            val photoUrl = item.photoUrl ?: item.localPhotoPath?.let { File(it) }?.takeIf { it.exists() }
                                ?.let { checkIns.uploadPhoto(it) }
                            val saved = checkIns.insert { uid ->
                                CheckInInsertDto(item.placeId, uid, item.vibe, item.comfortTags, item.activityTags,
                                    item.priceLevel, item.comment.ifBlank { null }, item.placeRating, photoUrl, item.requestId)
                            }
                            db.checkInDao().upsert(saved.toEntity().copy(localPhotoPath = item.localPhotoPath))
                            if (item.createdOffline) { syncedOfflineCreates++; pointsFromOffline += saved.pointsEarned }
                        }
                        SyncState.PENDING_UPDATE -> {
                            val saved = checkIns.update(item.remoteId!!, CheckInUpdateDto(item.vibe, item.comfortTags,
                                item.activityTags, item.priceLevel, item.comment, item.placeRating, item.photoUrl))
                            if (saved == null) db.checkInDao().delete(item.requestId)  // sudah dihapus di server
                            else db.checkInDao().upsert(saved.toEntity().copy(localPhotoPath = item.localPhotoPath))
                        }
                        SyncState.PENDING_DELETE -> {
                            item.remoteId?.let { checkIns.delete(it) }
                            item.localPhotoPath?.let { File(it).delete() }
                            db.checkInDao().delete(item.requestId)
                        }
                    }
                } catch (rejected: RemoteException) {
                    // 401 = sesi habis → coba lagi nanti; 4xx lain = data ditolak server → tandai FAILED.
                    if (rejected.status == 401 || rejected.status >= 500) throw rejected
                    db.checkInDao().upsert(item.copy(syncState = SyncState.FAILED, lastError = rejected.message))
                }
            }

            // 2. Pull data terbaru
            PlaceRepository(context).refresh()
            db.favoriteDao().mergeRemote(favorites.fetchMine().map { it.placeId })
            db.checkInDao().mergeRemote(checkIns.fetchMine().map { it.toEntity() })
            runCatching { ProfileRepository(context).refresh() }

            if (syncedOfflineCreates > 0) SyncNotifier.notifySynced(context, syncedOfflineCreates, pointsFromOffline)
            Result.success()
        } catch (network: IOException) {
            if (network is RemoteException && network.status in 400..499 && network.status != 401) Result.failure()
            else Result.retry()
        }
    }
}

/* ================================ NOTIFIKASI ================================ */

object SyncNotifier {
    private const val CHANNEL = "where2go_sync"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Sinkronisasi", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Kabar saat check-in yang dibuat offline sudah terkirim." }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notifySynced(context: Context, count: Int, points: Int) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_map_cafe_pin)
            .setContentTitle("Check-in offline sudah terkirim")
            .setContentText("$count check-in tersinkron, kamu dapat +$points poin Where2Go.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(1001, notification) }
    }
}
