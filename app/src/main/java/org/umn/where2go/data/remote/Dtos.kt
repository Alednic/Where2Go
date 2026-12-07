package org.umn.where2go.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * DTO (Data Transfer Object): bentuk data persis seperti JSON dari/ke Supabase.
 * Dipetakan ke Entity Room (lapisan lokal) di Mapper.kt, lalu ke model UI.
 */

@Serializable
data class PlaceDto(
    val id: Int,
    val name: String = "",
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val description: String? = null,
    @SerialName("opening_hours") val openingHours: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    val facilities: List<String>? = null,
    @SerialName("card_tags") val cardTags: List<String>? = null,
    val category: String? = null,
    val vibe: String? = null,
    val rating: Double? = null,
    @SerialName("min_order") val minOrder: Int? = null,
    @SerialName("check_in_count") val checkInCount: Int? = null,
    @SerialName("price_min") val priceMin: Int? = null,
    @SerialName("price_max") val priceMax: Int? = null,
    @SerialName("price_level") val priceLevel: String? = null,
    @SerialName("is_active") val isActive: Boolean? = null
)

/** Baris check-in dari server. */
@Serializable
data class CheckInDto(
    val id: Long,
    @SerialName("place_id") val placeId: Int,
    @SerialName("user_id") val userId: String,
    val vibe: String,
    @SerialName("comfort_tags") val comfortTags: List<String> = emptyList(),
    @SerialName("activity_tags") val activityTags: List<String> = emptyList(),
    @SerialName("price_level") val priceLevel: String,
    val comment: String? = null,
    @SerialName("place_rating") val placeRating: Int? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("points_earned") val pointsEarned: Int = 10,
    @SerialName("client_request_id") val clientRequestId: String,
    @SerialName("created_at") val createdAt: String
)

/** Data check-in baru yang dikirim ke server. client_request_id mencegah baris ganda saat sinkron diulang. */
@Serializable
data class CheckInInsertDto(
    @SerialName("place_id") val placeId: Int,
    @SerialName("user_id") val userId: String,
    val vibe: String,
    @SerialName("comfort_tags") val comfortTags: List<String>,
    @SerialName("activity_tags") val activityTags: List<String>,
    @SerialName("price_level") val priceLevel: String,
    val comment: String? = null,
    @SerialName("place_rating") val placeRating: Int? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("client_request_id") val clientRequestId: String
)

/** Perubahan check-in milik sendiri (UPDATE). */
@Serializable
data class CheckInUpdateDto(
    val vibe: String,
    @SerialName("comfort_tags") val comfortTags: List<String>,
    @SerialName("activity_tags") val activityTags: List<String>,
    @SerialName("price_level") val priceLevel: String,
    val comment: String,
    @SerialName("place_rating") val placeRating: Int? = null,
    @SerialName("photo_url") val photoUrl: String? = null
)

@Serializable
data class FavoriteDto(
    @SerialName("user_id") val userId: String,
    @SerialName("place_id") val placeId: Int
)

@Serializable
data class ProfileDto(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    val email: String? = null,
    val username: String? = null,
    val bio: String? = null,
    val role: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val points: Int? = null,
    @SerialName("created_at") val createdAt: String? = null
)
