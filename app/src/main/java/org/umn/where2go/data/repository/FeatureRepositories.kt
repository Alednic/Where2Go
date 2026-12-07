package org.umn.where2go.data.repository

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.umn.where2go.data.Review
import org.umn.where2go.data.Where2GoBackend

/*
 * Repository untuk fitur yang butuh server secara langsung (akun, bisnis, admin, feedback, ranking).
 * Semua berjalan di Dispatchers.IO dan menyembunyikan detail HTTP dari ViewModel.
 * Sumber datanya Where2GoBackend (remote data source untuk Auth, RPC, dan Storage Supabase).
 */

class AccountRepository(context: Context) {
    private val ctx = context.applicationContext
    suspend fun preferences(): Set<String> = io { Where2GoBackend.preferences(ctx) }
    suspend fun savePreferences(tags: Set<String>) = io { Where2GoBackend.savePreferences(ctx, tags) }
    suspend fun saveProfile(name: String, username: String, bio: String, avatarUrl: String?) =
        io { Where2GoBackend.saveProfile(ctx, name, username, bio, avatarUrl) }
    suspend fun uploadProfilePhoto(uri: Uri): String = io { Where2GoBackend.uploadProfilePhoto(ctx, uri) }
    suspend fun account(): Where2GoBackend.AccountInfo = io { Where2GoBackend.account(ctx) }
    suspend fun updateAccount(phone: String, newPassword: String?) = io { Where2GoBackend.updateAccount(ctx, phone, newPassword) }
    suspend fun sendPasswordReset(email: String) = io { Where2GoBackend.sendPasswordReset(email) }
    suspend fun setNewPassword(token: String, password: String) = io { Where2GoBackend.setNewPassword(token, password) }
    suspend fun signIn(email: String, password: String) = io { Where2GoBackend.signIn(ctx, email, password) }
    suspend fun signUp(name: String, email: String, password: String) = io { Where2GoBackend.signUp(ctx, name, email, password) }
    suspend fun signOut() = io { Where2GoBackend.signOut(ctx) }
}

class BusinessRepository(context: Context) {
    private val ctx = context.applicationContext
    suspend fun myOwnedPlaces() = io { Where2GoBackend.myOwnedPlaces(ctx) }
    suspend fun submitBusiness(name: String, category: String, address: String, phone: String, description: String,
                               openingHours: String, facilities: Set<String>, cardTags: Set<String>, minOrder: Int,
                               latitude: Double?, longitude: Double?, imageUrl: String?, priceMin: Int? = null, priceMax: Int? = null) =
        io { Where2GoBackend.submitBusiness(ctx, name, category, address, phone, description, openingHours, facilities,
            cardTags, minOrder, latitude, longitude, imageUrl, priceMin, priceMax) }
    suspend fun uploadBusinessPhoto(uri: Uri): String = io { Where2GoBackend.uploadBusinessPhoto(ctx, uri) }
    suspend fun setPlaceActive(placeId: Long, active: Boolean) = io { Where2GoBackend.setPlaceActive(ctx, placeId, active) }
    suspend fun deletePlace(placeId: Long) = io { Where2GoBackend.deletePlace(ctx, placeId) }
    suspend fun cancelSubmission(id: Long) = io { Where2GoBackend.cancelSubmission(ctx, id) }
    suspend fun businessStats() = io { Where2GoBackend.businessStats(ctx) }
    suspend fun ownerCheckIns() = io { Where2GoBackend.ownerCheckIns(ctx) }
    suspend fun placeRanks() = io { Where2GoBackend.placeRanks(ctx) }
    suspend fun partnerSubscriptionExpiry() = io { Where2GoBackend.partnerSubscriptionExpiry(ctx) }
    suspend fun startPartnerSubscription(plan: String) = io { Where2GoBackend.startPartnerSubscription(ctx, plan) }
}

class AdminRepository(context: Context) {
    private val ctx = context.applicationContext
    suspend fun adminPlaces() = io { Where2GoBackend.adminPlaces(ctx) }
    suspend fun adminUpdatePlace(place: Where2GoBackend.EditablePlace) = io { Where2GoBackend.adminUpdatePlace(ctx, place) }
    suspend fun pendingBusinesses() = io { Where2GoBackend.pendingBusinesses(ctx) }
    suspend fun reviewBusiness(id: Long, approve: Boolean) = io { Where2GoBackend.reviewBusiness(ctx, id, approve) }
}

class FeedbackRepository(context: Context) {
    private val ctx = context.applicationContext
    suspend fun submitFeedback(category: String, rating: Int?, message: String, screenshot: Uri?, placeId: Int? = null) =
        io { Where2GoBackend.submitFeedback(ctx, category, rating, message, screenshot, placeId) }
    suspend fun feedbackList() = io { Where2GoBackend.feedbackList(ctx) }
    suspend fun respondFeedback(id: Long, status: String, reply: String) = io { Where2GoBackend.respondFeedback(ctx, id, status, reply) }
    suspend fun feedbackSummary() = io { Where2GoBackend.feedbackSummary(ctx) }
}

class RankingRepository(context: Context) {
    private val ctx = context.applicationContext
    suspend fun contributorBoard() = io { Where2GoBackend.contributorBoard(ctx) }
    suspend fun placeBoard() = io { Where2GoBackend.placeBoard(ctx) }
}

class ReviewRepository(context: Context) {
    private val ctx = context.applicationContext
    suspend fun placeReviews(placeId: Int): List<Review> = io { Where2GoBackend.placeReviews(ctx, placeId) }
}

private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
