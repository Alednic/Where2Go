package org.umn.where2go.data.repository

import org.umn.where2go.data.Place
import org.umn.where2go.data.Vibe
import org.umn.where2go.data.local.CheckInEntity
import org.umn.where2go.data.local.PlaceEntity
import org.umn.where2go.data.local.ProfileEntity
import org.umn.where2go.data.local.SyncState
import org.umn.where2go.data.remote.CheckInDto
import org.umn.where2go.data.remote.PlaceDto
import org.umn.where2go.data.remote.ProfileDto
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/* Pemetaan antar lapisan: DTO (server) → Entity (Room) → model UI. */

fun PlaceDto.toEntity() = PlaceEntity(
    id = id,
    name = name,
    address = address.orEmpty(),
    latitude = latitude,
    longitude = longitude,
    description = description.orEmpty(),
    openingHours = openingHours.orEmpty(),
    imageUrl = imageUrl?.takeIf { it.isNotBlank() },
    facilities = facilities.orEmpty(),
    cardTags = cardTags.orEmpty(),
    category = category ?: "Lainnya",
    vibe = vibe ?: "QUIET",
    rating = rating ?: 0.0,
    minOrder = minOrder ?: 0,
    checkInCount = checkInCount ?: 0,
    priceMin = priceMin,
    priceMax = priceMax,
    priceLevel = priceLevel ?: "MEDIUM",
    isActive = isActive ?: true
)

fun PlaceEntity.toModel() = Place(
    id = id,
    name = name,
    address = address,
    distanceKm = -1.0,
    vibe = when (vibe.uppercase()) {
        "QUIET", "TENANG" -> Vibe.QUIET
        "STUDY", "NUGAS" -> Vibe.STUDY
        "LIVELY", "RAMAI" -> Vibe.LIVELY
        else -> Vibe.UNKNOWN
    },
    quietness = 0,
    wifiMbps = 0,
    hasOutlet = facilities.any { it.contains("colokan", true) },
    rating = rating,
    checkIns = checkInCount,
    openHours = openingHours.ifBlank { "Jam operasional belum tersedia" },
    description = description.ifBlank { "Informasi tempat belum tersedia." },
    facilities = facilities,
    minOrderK = minOrder / 1000,
    tags = cardTags,
    cardTags = cardTags,
    latitude = latitude,
    longitude = longitude,
    imageUrl = imageUrl,
    priceMin = priceMin,
    priceMax = priceMax,
    priceLevel = priceLevel
)

private val isoUtc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

fun parseIsoMillis(value: String): Long = runCatching { isoUtc.parse(value.take(19))?.time }.getOrNull() ?: 0L
fun millisToIso(value: Long): String = isoUtc.format(java.util.Date(value)) + "Z"

fun CheckInDto.toEntity(): CheckInEntity {
    val created = parseIsoMillis(createdAt)
    return CheckInEntity(
        requestId = clientRequestId,
        remoteId = id,
        placeId = placeId,
        vibe = vibe,
        comfortTags = comfortTags,
        activityTags = activityTags,
        priceLevel = priceLevel,
        comment = comment.orEmpty(),
        placeRating = placeRating,
        photoUrl = photoUrl,
        localPhotoPath = null,
        pointsEarned = pointsEarned,
        createdAt = created,
        updatedAt = created,
        syncState = SyncState.SYNCED
    )
}

fun ProfileDto.toEntity() = ProfileEntity(
    id = id,
    name = displayName ?: "Pengguna Where2Go",
    email = email.orEmpty(),
    username = username.orEmpty(),
    bio = bio.orEmpty(),
    role = role ?: "user",
    avatarUrl = avatarUrl.orEmpty(),
    points = points ?: 0,
    createdAt = createdAt.orEmpty()
)
