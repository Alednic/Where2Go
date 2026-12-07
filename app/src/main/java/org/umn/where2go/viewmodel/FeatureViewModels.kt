package org.umn.where2go.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import org.umn.where2go.data.Review
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.repository.AccountRepository
import org.umn.where2go.data.repository.AdminRepository
import org.umn.where2go.data.repository.BusinessRepository
import org.umn.where2go.data.repository.FeedbackRepository
import org.umn.where2go.data.repository.RankingRepository
import org.umn.where2go.data.repository.ReviewRepository

/*
 * ViewModel per fitur (MVVM). Layar Compose hanya memanggil fungsi di sini,
 * ViewModel meneruskan ke Repository, Repository ke sumber data (Room / Supabase).
 */

/** Edit Profil, Setup Profil, Lupa & Atur Password. */
class AccountViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = AccountRepository(application)
    suspend fun savePreferences(tags: Set<String>) = repo.savePreferences(tags)
    suspend fun saveProfile(name: String, username: String, bio: String, avatarUrl: String?) = repo.saveProfile(name, username, bio, avatarUrl)
    suspend fun uploadProfilePhoto(uri: Uri) = repo.uploadProfilePhoto(uri)
    suspend fun account() = repo.account()
    suspend fun updateAccount(phone: String, newPassword: String?) = repo.updateAccount(phone, newPassword)
    suspend fun sendPasswordReset(email: String) = repo.sendPasswordReset(email)
    suspend fun setNewPassword(token: String, password: String) = repo.setNewPassword(token, password)
}

/** Dashboard pemilik usaha, Daftarkan Tempat, Statistik, Tag Komunitas, Partner Pro. */
class BusinessViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = BusinessRepository(application)
    suspend fun myOwnedPlaces() = repo.myOwnedPlaces()
    suspend fun submitBusiness(name: String, category: String, address: String, phone: String, description: String,
                               openingHours: String, facilities: Set<String>, cardTags: Set<String>, minOrder: Int,
                               latitude: Double?, longitude: Double?, imageUrl: String?, priceMin: Int? = null, priceMax: Int? = null) =
        repo.submitBusiness(name, category, address, phone, description, openingHours, facilities, cardTags, minOrder,
            latitude, longitude, imageUrl, priceMin, priceMax)
    suspend fun uploadBusinessPhoto(uri: Uri) = repo.uploadBusinessPhoto(uri)
    suspend fun setPlaceActive(placeId: Long, active: Boolean) = repo.setPlaceActive(placeId, active)
    suspend fun deletePlace(placeId: Long) = repo.deletePlace(placeId)
    suspend fun cancelSubmission(id: Long) = repo.cancelSubmission(id)
    suspend fun businessStats() = repo.businessStats()
    suspend fun ownerCheckIns() = repo.ownerCheckIns()
    suspend fun placeRanks() = repo.placeRanks()
    suspend fun partnerSubscriptionExpiry() = repo.partnerSubscriptionExpiry()
    suspend fun startPartnerSubscription(plan: String) = repo.startPartnerSubscription(plan)
}

/** Fitur admin: kelola tempat & tinjau pendaftaran. */
class AdminViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = AdminRepository(application)
    private val business = BusinessRepository(application)
    suspend fun adminPlaces() = repo.adminPlaces()
    suspend fun adminUpdatePlace(place: Where2GoBackend.EditablePlace) = repo.adminUpdatePlace(place)
    suspend fun setPlaceActive(placeId: Long, active: Boolean) = business.setPlaceActive(placeId, active)
    suspend fun deletePlace(placeId: Long) = business.deletePlace(placeId)
    suspend fun uploadBusinessPhoto(uri: Uri) = business.uploadBusinessPhoto(uri)
    suspend fun pendingBusinesses() = repo.pendingBusinesses()
    suspend fun reviewBusiness(id: Long, approve: Boolean) = repo.reviewBusiness(id, approve)
}

/** Kirim masukan, penilaian aplikasi, lapor tempat, dan Kotak Masukan admin. */
class FeedbackViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = FeedbackRepository(application)
    suspend fun submitFeedback(category: String, rating: Int?, message: String, screenshot: Uri?, placeId: Int? = null) =
        repo.submitFeedback(category, rating, message, screenshot, placeId)
    suspend fun feedbackList() = repo.feedbackList()
    suspend fun respondFeedback(id: Long, status: String, reply: String) = repo.respondFeedback(id, status, reply)
    suspend fun feedbackSummary() = repo.feedbackSummary()
}

/** Ranking mingguan dengan state loading/error (Ranking butuh internet, karena dihitung dari semua pengguna). */
class RankingViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = RankingRepository(application)
    var contributors by mutableStateOf<List<Where2GoBackend.ContributorEntry>>(emptyList()); private set
    var places by mutableStateOf<List<Where2GoBackend.PlaceEntry>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set

    init { load() }

    fun load() {
        viewModelScope.launch {
            loading = true
            try {
                contributors = repo.contributorBoard()
                places = repo.placeBoard()
                error = null
            } catch (e: Exception) {
                error = if (e is java.io.IOException) "Ranking butuh koneksi internet. Coba lagi saat online." else e.message
            }
            loading = false
        }
    }
}

/** Ulasan komunitas di halaman detail tempat. */
class PlaceDetailViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ReviewRepository(application)
    suspend fun reviews(placeId: Int): List<Review> = repo.placeReviews(placeId)
}
