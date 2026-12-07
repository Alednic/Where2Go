package org.umn.where2go.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.where2go.data.DeviceLocationProvider
import org.umn.where2go.data.Place
import org.umn.where2go.data.SupabasePlacesRepository
import org.umn.where2go.data.Vibe
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.budgetRange
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val LOCATION_PREFS = "where2go_location"
/** Batas atas slider budget; nilai ini berarti "ke atas" (tanpa batas). */
const val BUDGET_SLIDER_MAX = 200_000

enum class ExploreFilter(val label: String) {
    ALL("Semua"), QUIET("Tenang"), STUDY("Nugas"), BUDGET("Budget")
}

class ExploreViewModel : ViewModel() {
    var isLoading by mutableStateOf(true); private set
    var places by mutableStateOf<List<Place>>(emptyList()); private set
    var errorMessage by mutableStateOf<String?>(null); private set
    var query by mutableStateOf(""); private set
    var filter by mutableStateOf(ExploreFilter.ALL); private set
    private var userLocation by mutableStateOf<Pair<Double, Double>?>(null)
    val hasUserLocation: Boolean get() = userLocation != null
    /** true selama aplikasi sedang mencari lokasi; false + tanpa lokasi = gagal ditemukan. */
    var isLocating by mutableStateOf(false); private set
    val favorites = mutableStateListOf<Int>()

    /**
     * Ambil lokasi pengguna untuk menghitung jarak di Explore:
     * GPS/jaringan kalau izinnya ada, kalau gagal pakai lokasi manual terakhir dari "Atur Lokasi Manual".
     */
    /* ---------- Preferensi (dari Setup/Edit Profil) untuk Surprise Me ---------- */
    var preferences by mutableStateOf<Set<String>>(emptySet()); private set

    fun loadPreferences(context: Context) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { Where2GoBackend.preferences(context) } }
                .onSuccess { preferences = it }
        }
    }

    data class SurprisePick(val place: Place, val matched: List<String>, val radiusKm: Double?)

    /** Preferensi pengguna yang cocok dengan sebuah tempat (dari tag, fasilitas, vibe, minimum order). */
    fun matchedPreferences(place: Place): List<String> {
        val terms = (place.cardTags + place.facilities + place.tags).map { it.lowercase() }.toSet()
        fun has(vararg words: String) = words.any { w -> terms.any { it.contains(w.lowercase()) } }
        return preferences.filter { pref ->
            when (pref) {
                "Tenang" -> place.vibe == Vibe.QUIET || has("tenang")
                "Ramai" -> place.vibe == Vibe.LIVELY || has("ramai")
                "Cocok Nugas" -> place.vibe == Vibe.STUDY || has("nugas")
                "Ngopi" -> has("ngopi", "kopi", "kafe", "coffee")
                "Date" -> has("date")
                "Outdoor" -> has("outdoor", "taman", "rooftop")
                "Nightlife" -> has("buka malam", "live music", "nightlife")
                "Hangout", "Nongkrong" -> has("nongkrong", "hangout")
                "Premium" -> has("premium") || place.minOrderK >= 75
                "Affordable" -> has("budget", "gratis", "murah") || place.minOrderK in 1..25
                "Colokan" -> has("colokan")
                "Wi-Fi" -> has("wi-fi", "wifi")
                "Kreatif" -> has("seni", "kreatif", "instagramable")
                "Nyaman" -> has("ac", "nyaman", "tenang")
                else -> has(pref)
            }
        }
    }

    /**
     * Surprise Me: acak dari tempat di sekitar (radius 5 km, melebar ke 10/25 km kalau terlalu sedikit),
     * diutamakan yang paling cocok dengan preferensi. Ikut filter & pencarian yang sedang aktif.
     */
    fun pickSurprise(excludeId: Int? = null): SurprisePick? {
        val pool = filteredPlaces.filter { it.id != excludeId }.ifEmpty { filteredPlaces }
        if (pool.isEmpty()) return null
        var radius: Double? = null
        var candidates = pool
        if (userLocation != null) {
            for (km in listOf(5.0, 10.0, 25.0)) {
                val near = pool.filter { it.distanceKm in 0.0..km }
                if (near.size >= 3 || km == 25.0) { if (near.isNotEmpty()) { candidates = near; radius = km }; break }
            }
        }
        val scored = candidates.map { it to matchedPreferences(it) }
        val best = scored.maxOf { it.second.size }
        // Ambil yang skornya paling tinggi (atau selisih 1), lalu acak di antara mereka.
        val top = scored.filter { it.second.size >= (best - 1).coerceAtLeast(if (best > 0) 1 else 0) }
        val (place, matched) = top.random()
        return SurprisePick(place, matched, radius)
    }

    /** Tempat terdekat dari lokasi pengguna (untuk tombol Check-in). */
    fun nearestPlace(): Place? = places.filter { it.distanceKm >= 0 }.minByOrNull { it.distanceKm }

    fun ensureUserLocation(context: Context, force: Boolean = false, onDone: (() -> Unit)? = null) {
        if (userLocation != null && !force) { onDone?.invoke(); return }
        if (isLocating) return
        val prefs = context.getSharedPreferences(LOCATION_PREFS, Context.MODE_PRIVATE)
        val savedLat = prefs.getString("manual_lat", null)?.toDoubleOrNull()
        val savedLon = prefs.getString("manual_lon", null)?.toDoubleOrNull()
        isLocating = true
        DeviceLocationProvider.requestCurrentLocation(context) { location ->
            when {
                location != null -> updateUserLocation(location.latitude, location.longitude)
                savedLat != null && savedLon != null -> updateUserLocation(savedLat, savedLon)
            }
            isLocating = false
            onDone?.invoke()
        }
    }

    /** Simpan lokasi pilihan manual supaya tetap dipakai saat aplikasi dibuka lagi. */
    fun saveManualLocation(context: Context, latitude: Double, longitude: Double) {
        context.getSharedPreferences(LOCATION_PREFS, Context.MODE_PRIVATE).edit()
            .putString("manual_lat", latitude.toString()).putString("manual_lon", longitude.toString()).apply()
        updateUserLocation(latitude, longitude)
    }

    fun loadFavorites(context: Context) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { Where2GoBackend.favoritePlaceIds(context) } }
                .onSuccess { saved -> favorites.clear(); favorites.addAll(saved) }
        }
    }

    fun toggleFavorite(context: Context, id: Int) {
        val wasFavorite = id in favorites
        if (wasFavorite) favorites.remove(id) else favorites.add(id)
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { Where2GoBackend.setFavorite(context, id, !wasFavorite) } }
                .onFailure {
                    if (wasFavorite) favorites.add(id) else favorites.remove(id)
                }
        }
    }

    init {
        refreshPlaces()
    }

    fun updateUserLocation(latitude: Double, longitude: Double) {
        userLocation = latitude to longitude
        places = withDistances(places, latitude, longitude)
    }

    fun refreshPlaces() {
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            try {
                val loadedPlaces = withContext(Dispatchers.IO) {
                    SupabasePlacesRepository.fetchPlaces()
                }
                places = userLocation?.let { (latitude, longitude) ->
                    withDistances(loadedPlaces, latitude, longitude)
                } ?: loadedPlaces
                if (places.isEmpty()) {
                    errorMessage = "Belum ada tempat di database."
                }
            } catch (error: Exception) {
                places = emptyList()
                errorMessage = when {
                    error.message?.contains("HTTP 401") == true ||
                        error.message?.contains("HTTP 403") == true ->
                        "Supabase menolak akses. Periksa izin SELECT dan kebijakan RLS tabel places."
                    else -> error.message ?: "Gagal memuat tempat dari Supabase."
                }
            } finally {
                isLoading = false
            }
        }
    }

    val filteredPlaces: List<Place>
        get() = places.filter { place ->
            val byFilter = when (filter) {
                ExploreFilter.ALL -> true
                ExploreFilter.QUIET -> place.vibe == Vibe.QUIET
                ExploreFilter.STUDY -> place.vibe == Vibe.STUDY
                ExploreFilter.BUDGET -> place.budgetRange().let { (lo, hi) ->
                    // Rentang tempat bersinggungan dengan rentang budget pengguna.
                    lo <= (if (budgetMax >= BUDGET_SLIDER_MAX) Int.MAX_VALUE else budgetMax) && hi >= budgetMin
                }
            }
            val byQuery = query.isBlank() ||
                place.name.contains(query, true) ||
                place.address.contains(query, true) ||
                place.cardTags.any { it.contains(query, true) }
            byFilter && byQuery
        }.sortedWith(compareByDescending<Place> { it.id in favorites }
            .thenBy { it.distanceKm.takeIf { km -> km >= 0 } ?: Double.MAX_VALUE })

    fun onQueryChange(value: String) {
        query = value
    }

    fun selectFilter(selectedFilter: ExploreFilter) {
        filter = selectedFilter
    }

    /* ---------- Range budget per orang (Rupiah) ---------- */
    var budgetMin by mutableStateOf(0); private set
    var budgetMax by mutableStateOf(50_000); private set

    fun applyBudget(min: Int, max: Int) {
        budgetMin = min; budgetMax = max
        filter = ExploreFilter.BUDGET
    }

    /** Jumlah tempat yang cocok dengan range tertentu (untuk pratinjau di bottom sheet). */
    fun countInBudget(min: Int, max: Int): Int = places.count { p ->
        val (lo, hi) = p.budgetRange()
        lo <= (if (max >= BUDGET_SLIDER_MAX) Int.MAX_VALUE else max) && hi >= min
    }

    val budgetLabel: String
        get() {
            fun k(v: Int) = "${v / 1000}rb"
            return when {
                budgetMax >= BUDGET_SLIDER_MAX && budgetMin == 0 -> "Semua harga"
                budgetMax >= BUDGET_SLIDER_MAX -> "> Rp${k(budgetMin)}"
                budgetMin == 0 -> "≤ Rp${k(budgetMax)}"
                else -> "Rp${k(budgetMin)}–${k(budgetMax)}"
            }
        }

    private fun withDistances(
        places: List<Place>,
        userLatitude: Double,
        userLongitude: Double
    ): List<Place> = places.map { place ->
        val placeLatitude = place.latitude
        val placeLongitude = place.longitude
        val distance = if (placeLatitude != null && placeLongitude != null) {
            calculateDistanceKm(
                userLatitude,
                userLongitude,
                placeLatitude,
                placeLongitude
            )
        } else {
            -1.0
        }
        place.copy(distanceKm = distance)
    }

    private fun calculateDistanceKm(
        firstLatitude: Double,
        firstLongitude: Double,
        secondLatitude: Double,
        secondLongitude: Double
    ): Double {
        val earthRadiusKm = 6371.0
        val latitudeDelta = Math.toRadians(secondLatitude - firstLatitude)
        val longitudeDelta = Math.toRadians(secondLongitude - firstLongitude)
        val haversine = sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
            cos(Math.toRadians(firstLatitude)) *
            cos(Math.toRadians(secondLatitude)) *
            sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
        return 2 * earthRadiusKm * asin(sqrt(haversine.coerceIn(0.0, 1.0)))
    }
}
