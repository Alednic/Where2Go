package org.umn.where2go.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.Where2GoBackend.CheckInHistory
import org.umn.where2go.data.repository.CheckInRepository
import org.umn.where2go.data.repository.ProfileRepository
import org.umn.where2go.data.repository.millisToIso
import org.umn.where2go.data.sync.SyncScheduler
import org.umn.where2go.data.sync.SyncStatus
import org.umn.where2go.data.sync.SyncStatusRepository

/**
 * ViewModel halaman Profil (MVVM): layar hanya membaca state dari sini dan memanggil aksinya.
 * Profil & riwayat check-in dibaca dari Room, jadi tetap tampil saat offline.
 */
class ProfileViewModel(application: Application) : AndroidViewModel(application) {
    private val profileRepository = ProfileRepository(application)
    private val checkInRepository = CheckInRepository(application)
    private val accountRepository = org.umn.where2go.data.repository.AccountRepository(application)

    val profile: StateFlow<Where2GoBackend.Profile?> = profileRepository.profile
        .map { e -> e?.let { Where2GoBackend.Profile(it.id, it.name, it.email, it.username, it.bio, it.role, it.avatarUrl, it.points, it.createdAt) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Riwayat check-in dari Room, termasuk yang belum tersinkron (dengan statusnya). */
    val history: StateFlow<List<CheckInHistory>> = checkInRepository.myCheckIns
        .map { rows ->
            rows.map { row ->
                val c = row.checkIn
                CheckInHistory(
                    id = c.remoteId ?: 0L, placeId = c.placeId,
                    placeName = row.placeName ?: "Tempat #${c.placeId}", placeAddress = row.placeAddress.orEmpty(),
                    imageUrl = c.photoUrl ?: row.placeImage, vibe = c.vibe, tags = c.comfortTags + c.activityTags,
                    rating = c.placeRating, createdAt = millisToIso(c.createdAt),
                    requestId = c.requestId, syncState = c.syncState, comment = c.comment,
                    localPhotoPath = c.localPhotoPath, points = c.pointsEarned, error = c.lastError
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Tempat favorit = id favorit (Room) digabung data tempat (Room). */
    val favoritePlaces = kotlinx.coroutines.flow.combine(
        org.umn.where2go.data.repository.FavoriteRepository(application).favoriteIds,
        org.umn.where2go.data.repository.PlaceRepository(application).places
    ) { ids, places ->
        places.filter { it.id in ids }.map { Where2GoBackend.FavoritePlace(it.id, it.name, it.address, it.imageUrl) }
    }

    val syncStatus: StateFlow<SyncStatus> = SyncStatusRepository.observe(application)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus.Synced)

    var preferences by mutableStateOf<Set<String>>(emptySet()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set

    init { refresh() }

    /** Perbarui cache profil & preferensi dari server; saat offline data tersimpan tetap dipakai. */
    fun refresh() {
        viewModelScope.launch {
            loading = true
            runCatching { profileRepository.refresh() }
                .onFailure { if (profile.value == null) error = "Profil belum tersimpan di HP. Sambungkan internet sekali untuk memuatnya." }
                .onSuccess { error = null }
            runCatching { accountRepository.preferences() }
                .onSuccess { preferences = it }
            loading = false
            SyncScheduler.requestSync(getApplication())
        }
    }

    fun onProfileSaved(updated: Where2GoBackend.Profile?, prefs: Set<String>) {
        preferences = prefs
        if (updated != null) viewModelScope.launch { profileRepository.cache(updated) }
    }

    fun updateCheckIn(requestId: String, vibe: String, comment: String, rating: Int?) {
        viewModelScope.launch { checkInRepository.update(requestId, vibe, comment, rating) }
    }

    fun deleteCheckIn(requestId: String) {
        viewModelScope.launch { checkInRepository.delete(requestId) }
    }

    fun retryCheckIn(requestId: String) {
        viewModelScope.launch { checkInRepository.retry(requestId) }
    }

    fun signOut(onDone: () -> Unit) {
        viewModelScope.launch {
            accountRepository.signOut()
            onDone()
        }
    }
}
