package org.umn.where2go.data.local

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/*
 * Database lokal Room = SATU-SATUNYA sumber data untuk UI (single source of truth).
 * Layar selalu membaca dari sini; data online hanya masuk lewat sinkronisasi (SyncWorker).
 */

/** Status sinkron sebuah baris lokal. */
object SyncState {
    const val SYNCED = "SYNCED"                  // sama dengan server
    const val PENDING_CREATE = "PENDING_CREATE"  // dibuat di HP, belum terkirim
    const val PENDING_UPDATE = "PENDING_UPDATE"  // diubah di HP, belum terkirim
    const val PENDING_DELETE = "PENDING_DELETE"  // dihapus di HP (disembunyikan), belum terkirim
    const val FAILED = "FAILED"                  // ditolak server (mis. aturan tidak terpenuhi), perlu tindakan
}

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val description: String,
    val openingHours: String,
    val imageUrl: String?,
    val facilities: List<String>,
    val cardTags: List<String>,
    val category: String,
    val vibe: String,
    val rating: Double,
    val minOrder: Int,
    val checkInCount: Int,
    val priceMin: Int?,
    val priceMax: Int?,
    val priceLevel: String,
    val isActive: Boolean
)

/** Favorit; pendingOp = ADD/REMOVE kalau perubahan belum terkirim ke server. */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val placeId: Int,
    val pendingOp: String? = null
)

/**
 * Check-in milik pengguna. Kunci utama = clientRequestId (UUID dibuat di HP), sehingga
 * check-in yang dibuat offline punya identitas tetap dan tidak terkirim dua kali.
 */
@Entity(tableName = "check_ins")
data class CheckInEntity(
    @PrimaryKey val requestId: String,
    val remoteId: Long?,
    val placeId: Int,
    val vibe: String,
    val comfortTags: List<String>,
    val activityTags: List<String>,
    val priceLevel: String,
    val comment: String,
    val placeRating: Int?,
    val photoUrl: String?,
    val localPhotoPath: String?,
    val pointsEarned: Int?,
    val createdAt: Long,
    val updatedAt: Long,
    val syncState: String,
    val lastError: String? = null,
    val createdOffline: Boolean = false
)

/** Cache profil sendiri supaya halaman Profil tetap tampil saat offline. */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val email: String,
    val username: String,
    val bio: String,
    val role: String,
    val avatarUrl: String,
    val points: Int,
    val createdAt: String
)

/** Check-in + nama/foto tempatnya (hasil JOIN) untuk riwayat di Profil. */
data class CheckInWithPlace(
    @Embedded val checkIn: CheckInEntity,
    @ColumnInfo(name = "placeName") val placeName: String?,
    @ColumnInfo(name = "placeAddress") val placeAddress: String?,
    @ColumnInfo(name = "placeImage") val placeImage: String?
)

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places WHERE isActive = 1 ORDER BY id")
    fun observeActive(): Flow<List<PlaceEntity>>

    @Query("SELECT COUNT(*) FROM places")
    suspend fun count(): Int

    @Upsert
    suspend fun upsertAll(places: List<PlaceEntity>)

    @Query("DELETE FROM places WHERE id NOT IN (:keepIds)")
    suspend fun deleteNotIn(keepIds: List<Int>)

    /** Ganti isi cache tempat dengan data terbaru dari server dalam satu transaksi. */
    @Transaction
    suspend fun replaceAll(places: List<PlaceEntity>) {
        upsertAll(places)
        deleteNotIn(places.map { it.id })
    }
}

@Dao
interface FavoriteDao {
    @Query("SELECT placeId FROM favorites WHERE pendingOp IS NULL OR pendingOp = 'ADD'")
    fun observeIds(): Flow<List<Int>>

    @Query("SELECT * FROM favorites WHERE placeId = :placeId")
    suspend fun get(placeId: Int): FavoriteEntity?

    @Query("SELECT * FROM favorites WHERE pendingOp IS NOT NULL")
    suspend fun pending(): List<FavoriteEntity>

    @Query("SELECT COUNT(*) FROM favorites WHERE pendingOp IS NOT NULL")
    fun observePendingCount(): Flow<Int>

    @Upsert
    suspend fun upsert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE placeId = :placeId")
    suspend fun delete(placeId: Int)

    @Query("DELETE FROM favorites WHERE pendingOp IS NULL AND placeId NOT IN (:keepIds)")
    suspend fun deleteSyncedNotIn(keepIds: List<Int>)

    /** Terapkan daftar favorit dari server tanpa menimpa perubahan lokal yang belum terkirim. */
    @Transaction
    suspend fun mergeRemote(remoteIds: List<Int>) {
        deleteSyncedNotIn(remoteIds)
        remoteIds.forEach { id -> if (get(id) == null) upsert(FavoriteEntity(id, null)) }
    }
}

@Dao
interface CheckInDao {
    @Query(
        "SELECT c.*, p.name AS placeName, p.address AS placeAddress, p.imageUrl AS placeImage " +
            "FROM check_ins c LEFT JOIN places p ON p.id = c.placeId " +
            "WHERE c.syncState != 'PENDING_DELETE' ORDER BY c.createdAt DESC"
    )
    fun observeVisible(): Flow<List<CheckInWithPlace>>

    @Query("SELECT * FROM check_ins WHERE syncState != 'SYNCED' AND syncState != 'FAILED' ORDER BY createdAt")
    suspend fun pending(): List<CheckInEntity>

    @Query("SELECT COUNT(*) FROM check_ins WHERE syncState != 'SYNCED' AND syncState != 'FAILED'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM check_ins WHERE syncState = 'FAILED'")
    fun observeFailedCount(): Flow<Int>

    @Query("SELECT * FROM check_ins WHERE requestId = :requestId")
    suspend fun get(requestId: String): CheckInEntity?

    @Upsert
    suspend fun upsert(checkIn: CheckInEntity)

    @Query("DELETE FROM check_ins WHERE requestId = :requestId")
    suspend fun delete(requestId: String)

    @Query("DELETE FROM check_ins WHERE syncState = 'SYNCED' AND requestId NOT IN (:keepRequestIds)")
    suspend fun deleteSyncedNotIn(keepRequestIds: List<String>)

    /**
     * Terapkan data server: baris yang tidak punya perubahan lokal ditimpa versi server;
     * baris yang masih menunggu sinkron (dibuat/diubah/dihapus di HP) dibiarkan.
     */
    @Transaction
    suspend fun mergeRemote(remote: List<CheckInEntity>) {
        remote.forEach { r ->
            val local = get(r.requestId)
            if (local == null || local.syncState == SyncState.SYNCED) {
                upsert(r.copy(localPhotoPath = local?.localPhotoPath))
            }
        }
        deleteSyncedNotIn(remote.map { it.requestId })
    }
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile LIMIT 1")
    fun observe(): Flow<ProfileEntity?>

    @Upsert
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profile")
    suspend fun clear()
}

/** Daftar teks (tag, fasilitas) disimpan sebagai JSON di SQLite. */
class Converters {
    private val list = ListSerializer(String.serializer())
    @TypeConverter fun fromList(value: List<String>): String = Json.encodeToString(list, value)
    @TypeConverter fun toList(value: String): List<String> = runCatching { Json.decodeFromString(list, value) }.getOrDefault(emptyList())
}

@Database(
    entities = [PlaceEntity::class, FavoriteEntity::class, CheckInEntity::class, ProfileEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun placeDao(): PlaceDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun checkInDao(): CheckInDao
    abstract fun profileDao(): ProfileDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "where2go.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build().also { instance = it }
        }
    }
}
