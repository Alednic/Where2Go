package org.umn.where2go.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Rute & petunjuk arah dari OSRM (data OpenStreetMap) yang dijalankan FOSSGIS di routing.openstreetmap.de.
 * Gratis tanpa API key, cukup untuk aplikasi tugas/prototipe (fair use, satu permintaan per rute).
 */
object RoutingRepository {

    enum class TravelMode(val label: String, val profile: String) {
        DRIVE("Kendaraan", "routed-car"),
        WALK("Jalan kaki", "routed-foot")
    }

    data class LatLon(val lat: Double, val lon: Double)

    /** Satu langkah petunjuk: dimulai di [startIndex] pada daftar titik rute. */
    data class Step(
        val instruction: String,
        val type: String,
        val modifier: String,
        val distanceMeters: Double,
        val startIndex: Int
    )

    data class Route(
        val points: List<LatLon>,
        val steps: List<Step>,
        val distanceMeters: Double,
        val durationSeconds: Double,
        /** Jarak kumulatif dari awal rute ke tiap titik, untuk menghitung sisa jarak. */
        val cumulative: List<Double>
    )

    fun route(from: LatLon, to: LatLon, mode: TravelMode): Route {
        val url = URL("https://routing.openstreetmap.de/${mode.profile}/route/v1/driving/" +
            "${from.lon},${from.lat};${to.lon},${to.lat}?overview=false&steps=true&geometries=geojson")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 15_000; requestMethod = "GET"
            setRequestProperty("User-Agent", "Where2Go/1.0 (Android app)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Layanan rute sedang sibuk (HTTP $code). Coba lagi sebentar.")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (json.optString("code") != "Ok") throw IOException("Rute ke tempat ini tidak ditemukan.")
            val route = json.optJSONArray("routes")?.optJSONObject(0) ?: throw IOException("Rute tidak ditemukan.")
            val legSteps = route.optJSONArray("legs")?.optJSONObject(0)?.optJSONArray("steps")
                ?: throw IOException("Rute tidak berisi petunjuk arah.")

            val points = mutableListOf<LatLon>()
            val steps = mutableListOf<Step>()
            for (i in 0 until legSteps.length()) {
                val s = legSteps.optJSONObject(i) ?: continue
                val maneuver = s.optJSONObject("maneuver") ?: JSONObject()
                val type = maneuver.optString("type")
                val modifier = maneuver.optString("modifier")
                val start = (points.size - 1).coerceAtLeast(0)
                val coords = s.optJSONObject("geometry")?.optJSONArray("coordinates")
                if (coords != null) for (c in 0 until coords.length()) {
                    val pair = coords.optJSONArray(c) ?: continue
                    val p = LatLon(pair.optDouble(1), pair.optDouble(0))
                    if (points.isEmpty() || points.last() != p) points.add(p)
                }
                steps.add(Step(instructionText(type, modifier, s.optString("name"), maneuver.optInt("exit", 0)),
                    type, modifier, s.optDouble("distance"), start))
            }
            if (points.size < 2) throw IOException("Rute terlalu pendek untuk ditampilkan.")
            val cumulative = ArrayList<Double>(points.size).apply {
                add(0.0)
                for (i in 1 until points.size) add(last() + distance(points[i - 1], points[i]))
            }
            return Route(points, steps, route.optDouble("distance"), route.optDouble("duration"), cumulative)
        } finally {
            connection.disconnect()
        }
    }

    /** Petunjuk dalam Bahasa Indonesia dari jenis manuver OSRM. */
    private fun instructionText(type: String, modifier: String, name: String, exit: Int): String {
        val street = name.takeIf { it.isNotBlank() }
        val dir = when (modifier) {
            "left" -> "Belok kiri"; "right" -> "Belok kanan"
            "slight left" -> "Agak ke kiri"; "slight right" -> "Agak ke kanan"
            "sharp left" -> "Belok tajam ke kiri"; "sharp right" -> "Belok tajam ke kanan"
            "uturn" -> "Putar balik"; else -> "Lurus terus"
        }
        val side = if (modifier.contains("left")) "kiri" else "kanan"
        val base = when (type) {
            "depart" -> if (street != null) return "Mulai jalan di $street" else return "Mulai perjalanan"
            "arrive" -> return "Sampai di tujuan"
            "roundabout", "rotary" -> if (exit > 0) "Masuk bundaran, ambil keluar ke-$exit" else "Masuk bundaran"
            "end of road" -> "Di ujung jalan, belok $side"
            "fork" -> "Di percabangan, ambil jalur $side"
            "merge" -> "Bergabung ke jalur $side"
            "on ramp" -> "Masuk jalur $side"
            "off ramp" -> "Keluar ke jalur $side"
            else -> dir
        }
        return if (street != null) "$base ke $street" else base
    }

    fun distance(a: LatLon, b: LatLon): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Titik rute terdekat dengan posisi sekarang: (index, jarak dalam meter). */
    fun nearestPoint(route: Route, here: LatLon, fromIndex: Int = 0): Pair<Int, Double> {
        var best = fromIndex.coerceIn(0, route.points.lastIndex)
        var bestDist = Double.MAX_VALUE
        // Cari sedikit ke belakang & ke depan dari posisi terakhir supaya cepat dan tidak loncat ke rute balik.
        val start = (fromIndex - 5).coerceAtLeast(0)
        for (i in start until route.points.size) {
            val d = distance(route.points[i], here)
            if (d < bestDist) { bestDist = d; best = i }
        }
        return best to bestDist
    }

    fun formatDistance(meters: Double): String = when {
        meters < 1000 -> "${(meters / 10).toInt() * 10} m"
        else -> "%.1f km".format(java.util.Locale("id", "ID"), meters / 1000)
    }

    fun formatDuration(seconds: Double): String {
        val minutes = (seconds / 60).toInt().coerceAtLeast(1)
        return if (minutes < 60) "$minutes menit" else "${minutes / 60} jam ${minutes % 60} menit"
    }
}
