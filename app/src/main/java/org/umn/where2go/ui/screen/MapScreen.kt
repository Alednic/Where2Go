package org.umn.where2go.ui.screen

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.util.BoundingBox
import org.umn.where2go.data.RoutingRepository
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.toArgb
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import org.umn.where2go.data.DeviceLocationProvider
import org.umn.where2go.R
import org.umn.where2go.data.Place
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private data class OSMPlace(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double
)

@Composable
fun MapScreen(
    bottomBar: @Composable () -> Unit,
    places: List<Place>,
    onPlaceClick: (Int) -> Unit,
    onLocationFound: (Double, Double) -> Unit,
    directionsPlaceId: Int? = null,
    onDirectionsHandled: () -> Unit = {},
    onCheckIn: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val mapView = remember { createOpenStreetMapView(context) }
    val locationOverlay = remember(mapView) {
        MyLocationNewOverlay(GpsMyLocationProvider(context), mapView).apply {
            setDrawAccuracyEnabled(true)
            // Penanda lokasi pakai lencana maskot Where2Go.
            val badge = mascotLocationBitmap(context)
            setPersonIcon(badge)
            setDirectionArrow(badge, badge)
            setPersonAnchor(0.5f, 0.45f)
            setDirectionAnchor(0.5f, 0.45f)
        }
    }
    /** Posisi pengguna terakhir yang diketahui; dipakai untuk memusatkan peta & mengurutkan hasil cari. */
    var myPos by remember { mutableStateOf<GeoPoint?>(null) }
    val centered = remember { booleanArrayOf(false) }
    /** Hasil pencarian dari tempat Where2Go sendiri (nama, alamat, atau tag). */
    var localResults by remember { mutableStateOf<List<Place>>(emptyList()) }

    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<OSMPlace>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchMessage by remember { mutableStateOf<String?>(null) }

    // ---------- Petunjuk arah ----------
    var selected by remember { mutableStateOf<Destination?>(null) }
    var showRoute by remember { mutableStateOf(false) }
    var travelMode by remember { mutableStateOf(RoutingRepository.TravelMode.DRIVE) }
    var route by remember { mutableStateOf<RoutingRepository.Route?>(null) }
    var routeLoading by remember { mutableStateOf(false) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var navigating by remember { mutableStateOf(false) }
    var arrived by remember { mutableStateOf(false) }
    var progressIndex by remember { mutableIntStateOf(0) }
    var offRoute by remember { mutableStateOf(false) }
    var pendingRoute by remember { mutableStateOf(false) }

    fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Ambil posisi sekarang lalu minta rute ke [selected]. */
    fun computeRoute(from: GeoPoint? = null, keepNavigating: Boolean = false) {
        val dest = selected ?: return
        routeLoading = true; routeError = null
        if (!keepNavigating) { route = null; progressIndex = 0 }
        val request: (Double, Double) -> Unit = { lat, lon ->
            scope.launch {
                try {
                    route = withContext(Dispatchers.IO) {
                        RoutingRepository.route(RoutingRepository.LatLon(lat, lon),
                            RoutingRepository.LatLon(dest.lat, dest.lon), travelMode)
                    }
                    progressIndex = 0; offRoute = false
                } catch (e: Exception) {
                    routeError = e.message ?: "Rute gagal dimuat. Periksa koneksi internet."
                }
                routeLoading = false
            }
        }
        val known = from ?: locationOverlay.myLocation
        if (known != null) {
            request(known.latitude, known.longitude)
        } else {
            DeviceLocationProvider.requestCurrentLocation(context) { location ->
                if (location != null) request(location.latitude, location.longitude)
                else { routeLoading = false; routeError = "Lokasi kamu belum ditemukan. Pastikan GPS aktif." }
            }
        }
    }

    fun clearRoute() {
        navigating = false; arrived = false; showRoute = false
        route = null; routeError = null; routeLoading = false; offRoute = false
        locationOverlay.disableFollowLocation()
    }

    fun focusUserLocation() {
        DeviceLocationProvider.requestCurrentLocation(context) { location ->
            if (location != null) {
                onLocationFound(location.latitude, location.longitude)
                mapView.controller.animateTo(GeoPoint(location.latitude, location.longitude))
                mapView.controller.setZoom(16.0)
            } else {
                searchMessage = "Lokasi belum tersedia. Pastikan GPS perangkat aktif."
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted && pendingRoute) {
            pendingRoute = false
            locationOverlay.enableMyLocation()
            computeRoute()
        } else if (granted) {
            locationOverlay.enableMyLocation()
            locationOverlay.enableFollowLocation()
            focusUserLocation()
        } else {
            pendingRoute = false
            routeLoading = false
            routeError = "Izin lokasi dibutuhkan untuk petunjuk arah."
            searchMessage = "Izin lokasi tidak diberikan."
        }
    }

    DisposableEffect(mapView, locationOverlay) {
        mapView.overlays.add(locationOverlay)
        mapView.onResume()
        onDispose {
            locationOverlay.disableFollowLocation()
            locationOverlay.disableMyLocation()
            mapView.onPause()
            mapView.onDetach()
        }
    }

    LaunchedEffect(results, places) {
        val oldMarkers = mapView.overlays.filterIsInstance<Marker>()
        mapView.overlays.removeAll(oldMarkers)
        places.forEach { place ->
            val latitude = place.latitude ?: return@forEach
            val longitude = place.longitude ?: return@forEach
            mapView.overlays.add(
                Marker(mapView).apply {
                    position = GeoPoint(latitude, longitude)
                    title = place.name
                    icon = ContextCompat.getDrawable(context, R.drawable.ic_map_cafe_pin)
                    snippet = listOf(place.cardTags.joinToString(" • "), place.address).filter { it.isNotBlank() }.joinToString("\n")
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    setOnMarkerClickListener { _, _ ->
                        if (!navigating) {
                            clearRoute()
                            selected = Destination(place.name, place.address, latitude, longitude, place.id)
                        }
                        true
                    }
                }
            )
        }
        results.forEach { result ->
            mapView.overlays.add(
                Marker(mapView).apply {
                    position = GeoPoint(result.latitude, result.longitude)
                    title = result.name
                    icon = ContextCompat.getDrawable(context, R.drawable.ic_map_cafe_pin)
                    snippet = result.address
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    setOnMarkerClickListener { _, _ ->
                        if (!navigating) {
                            clearRoute()
                            selected = Destination(result.name, result.address, result.latitude, result.longitude, null)
                        }
                        true
                    }
                }
            )
        }
        if (results.isNotEmpty()) {
            val first = results.first()
            mapView.controller.animateTo(GeoPoint(first.latitude, first.longitude))
            mapView.controller.setZoom(16.0)
        }
        // Pertama kali dibuka: pusatkan di lokasi pengguna (kalau ada), bukan di tempat pertama database.
        if (!centered[0] && results.isEmpty() && selected == null && !showRoute) {
            val me = myPos
            if (me != null) {
                mapView.controller.setCenter(me); mapView.controller.setZoom(15.0); centered[0] = true
            } else places.firstOrNull { it.latitude != null && it.longitude != null }?.let { firstPlace ->
                mapView.controller.setCenter(GeoPoint(firstPlace.latitude!!, firstPlace.longitude!!))
                mapView.controller.setZoom(14.0)
            }
        }
        mapView.invalidate()
    }

    // Ambil lokasi saat Map dibuka supaya peta langsung menampilkan sekitar pengguna.
    LaunchedEffect(Unit) {
        if (hasLocationPermission()) {
            locationOverlay.enableMyLocation()
            DeviceLocationProvider.requestCurrentLocation(context) { loc ->
                if (loc != null) {
                    val point = GeoPoint(loc.latitude, loc.longitude)
                    myPos = point
                    onLocationFound(loc.latitude, loc.longitude)
                    if (!centered[0] && selected == null && !showRoute && results.isEmpty()) {
                        mapView.controller.animateTo(point); mapView.controller.setZoom(15.0); centered[0] = true
                    }
                }
            }
        }
    }

    fun submitSearch() {
        val searchText = query.trim()
        if (searchText.isBlank() || isSearching) return

        keyboardController?.hide()
        isSearching = true
        searchMessage = null
        // 1) Cari dulu di tempat Where2Go: nama, alamat, tag, fasilitas, atau vibe. Urutkan dari yang terdekat.
        val q = searchText.lowercase()
        val here = myPos ?: locationOverlay.myLocation
        localResults = places.filter { p ->
            p.latitude != null && p.longitude != null && (
                p.name.lowercase().contains(q) || p.address.lowercase().contains(q) ||
                    (p.cardTags + p.facilities + p.tags + p.vibe.label).any { it.lowercase().contains(q) })
        }.sortedBy { p ->
            here?.let { RoutingRepository.distance(RoutingRepository.LatLon(it.latitude, it.longitude),
                RoutingRepository.LatLon(p.latitude!!, p.longitude!!)) } ?: 0.0
        }
        localResults.firstOrNull()?.let { mapView.controller.animateTo(GeoPoint(it.latitude!!, it.longitude!!)); mapView.controller.setZoom(15.0) }
        // Kalau kata kuncinya persis sebuah tag (mis. "Tenang"), tidak perlu cari ke OpenStreetMap.
        val isTag = places.any { p -> (p.cardTags + p.facilities + p.vibe.label).any { it.equals(searchText, true) } }
        if (isTag && localResults.isNotEmpty()) {
            results = emptyList(); searchMessage = null; isSearching = false
            return
        }
        // 2) Lalu cari alamat umum di OpenStreetMap, diprioritaskan yang dekat posisi pengguna.
        scope.launch {
            try {
                results = withContext(Dispatchers.IO) {
                    searchOpenStreetMap(searchText, here?.latitude, here?.longitude)
                }
                searchMessage = if (results.isEmpty() && localResults.isEmpty()) "Tempat tidak ditemukan." else null
            } catch (_: Exception) {
                searchMessage = if (localResults.isEmpty()) "Pencarian gagal. Periksa koneksi internet lalu coba lagi." else null
                results = emptyList()
            } finally {
                isSearching = false
            }
        }
    }

    fun showUserLocation() {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            locationOverlay.enableMyLocation()
            locationOverlay.enableFollowLocation()
            focusUserLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    fun startDirections() {
        showRoute = true
        if (hasLocationPermission()) {
            locationOverlay.enableMyLocation()
            computeRoute()
        } else {
            pendingRoute = true
            routeLoading = true
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            )
        }
    }

    // Dibuka dari tombol "Arah" di halaman detail tempat.
    LaunchedEffect(directionsPlaceId, places) {
        val id = directionsPlaceId ?: return@LaunchedEffect
        val place = places.firstOrNull { it.id == id } ?: return@LaunchedEffect
        val lat = place.latitude; val lon = place.longitude
        onDirectionsHandled()
        if (lat == null || lon == null) return@LaunchedEffect
        clearRoute()
        selected = Destination(place.name, place.address, lat, lon, place.id)
        mapView.controller.animateTo(GeoPoint(lat, lon))
        startDirections()
    }

    // Gambar garis rute + bendera tujuan.
    LaunchedEffect(route, showRoute, places, results) {
        mapView.overlays.removeAll { it is Polyline || (it is Marker && it.id == "route-destination") }
        val current = route
        if (showRoute && current != null) {
            val points = current.points.map { GeoPoint(it.lat, it.lon) }
            // Taruh di bawah penanda tempat supaya penanda tetap bisa diketuk.
            mapView.overlays.add(1.coerceAtMost(mapView.overlays.size),
                Polyline(mapView).apply {
                    setPoints(points)
                    outlinePaint.color = RouteColor.toArgb()
                    outlinePaint.strokeWidth = 14f
                    outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                    outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                    setOnClickListener { _, _, _ -> true }
                })
            selected?.let { dest ->
                mapView.overlays.add(Marker(mapView).apply {
                    id = "route-destination"
                    position = GeoPoint(dest.lat, dest.lon)
                    title = dest.name
                    icon = ContextCompat.getDrawable(context, R.drawable.ic_map_cafe_pin)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
            }
            if (!navigating) {
                runCatching {
                    mapView.zoomToBoundingBox(BoundingBox.fromGeoPoints(points).increaseByScale(1.4f), true, 80)
                }
            }
        }
        mapView.invalidate()
    }

    // Navigasi langsung: ikuti posisi, hitung belokan berikutnya, cari rute baru kalau melenceng.
    LaunchedEffect(navigating) {
        if (!navigating) return@LaunchedEffect
        locationOverlay.enableMyLocation()
        locationOverlay.enableFollowLocation()
        mapView.controller.setZoom(18.0)
        var offTicks = 0
        var lastReroute = 0L
        while (navigating) {
            delay(1000)
            val current = route ?: continue
            val here = locationOverlay.myLocation ?: continue
            val (index, distToRoute) = RoutingRepository.nearestPoint(current,
                RoutingRepository.LatLon(here.latitude, here.longitude), progressIndex)
            if (distToRoute > 50) {
                offTicks++
                if (offTicks >= 3 && System.currentTimeMillis() - lastReroute > 20_000 && !routeLoading) {
                    offRoute = true
                    lastReroute = System.currentTimeMillis()
                    computeRoute(from = GeoPoint(here.latitude, here.longitude), keepNavigating = true)
                }
                continue
            }
            offTicks = 0; offRoute = false
            progressIndex = maxOf(progressIndex, index)
            val remaining = current.cumulative.last() - current.cumulative[progressIndex]
            if (remaining < 25) { navigating = false; arrived = true }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize()
            )
            val darkMap = org.umn.where2go.ui.theme.LocalDarkTheme.current
            LaunchedEffect(mapView, darkMap) { mapView.applyMapTheme(darkMap) }

            // Saat navigasi: kartu belokan di atas.
            val activeRoute = route
            if (navigating && activeRoute != null) {
                val stepIdx = activeRoute.steps.indexOfFirst { it.startIndex > progressIndex }
                    .let { if (it == -1) activeRoute.steps.lastIndex else it }
                val currentStep = activeRoute.steps.getOrNull(stepIdx)
                val nextStep = activeRoute.steps.getOrNull(stepIdx + 1)
                val toTurn = currentStep?.let {
                    activeRoute.cumulative[it.startIndex.coerceAtMost(activeRoute.cumulative.lastIndex)] -
                        activeRoute.cumulative[progressIndex]
                }?.coerceAtLeast(0.0) ?: 0.0
                val remaining = activeRoute.cumulative.last() - activeRoute.cumulative[progressIndex]
                val remainingSec = activeRoute.durationSeconds * (remaining / activeRoute.distanceMeters.coerceAtLeast(1.0))
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    NavigationTopCards(currentStep, toTurn, nextStep, remaining, remainingSec)
                }
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 36.dp)) {
                    NavigationBottomCard(selected ?: Destination("Tujuan", "", 0.0, 0.0, null), remaining, remainingSec, offRoute) {
                        clearRoute()
                    }
                }
            }

            // Kartu tujuan / pratinjau rute / sudah sampai.
            if (!navigating) selected?.let { dest ->
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 36.dp)) {
                    when {
                        arrived -> ArrivedCard(dest,
                            onCheckIn = dest.placeId?.let { id -> { clearRoute(); selected = null; onCheckIn(id) } },
                            onDone = { clearRoute(); selected = null })
                        showRoute -> RoutePreviewCard(dest, route, routeLoading, routeError, travelMode,
                            onMode = { if (it != travelMode) { travelMode = it; computeRoute() } },
                            onStart = { navigating = true },
                            onRetry = { startDirections() },
                            onClose = { clearRoute() })
                        else -> DestinationCard(dest,
                            onDetail = dest.placeId?.let { id -> { onPlaceClick(id) } },
                            onDirections = { startDirections() },
                            onClose = { clearRoute(); selected = null })
                    }
                }
            }

            if (!navigating) Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Cari tempat",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (query.isBlank()) {
                                        Text(
                                            text = "Cari tempat atau alamat",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(12.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(onClick = { submitSearch() }) {
                                Icon(Icons.Filled.Search, contentDescription = "Mulai pencarian")
                            }
                        }
                        IconButton(onClick = { showUserLocation() }) {
                            Icon(
                                Icons.Filled.MyLocation,
                                contentDescription = "Tampilkan lokasi saya",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (places.isNotEmpty() && places.none { it.latitude != null && it.longitude != null }) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = "Tempat Explore belum memiliki koordinat di database.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (searchMessage != null || results.isNotEmpty() || localResults.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (localResults.isNotEmpty()) "Di Where2Go (${localResults.size})" else "Hasil pencarian",
                                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { results = emptyList(); localResults = emptyList(); searchMessage = null }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Tutup hasil")
                                }
                            }
                            localResults.take(8).forEach { p ->
                                val here = myPos ?: locationOverlay.myLocation
                                val km = here?.let {
                                    RoutingRepository.distance(RoutingRepository.LatLon(it.latitude, it.longitude),
                                        RoutingRepository.LatLon(p.latitude!!, p.longitude!!))
                                }
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        mapView.controller.animateTo(GeoPoint(p.latitude!!, p.longitude!!))
                                        mapView.controller.setZoom(17.0)
                                        clearRoute()
                                        selected = Destination(p.name, p.address, p.latitude!!, p.longitude!!, p.id)
                                        localResults = emptyList(); results = emptyList()
                                    }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Storefront, null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text((p.cardTags.take(3) + p.vibe.label.takeIf { p.vibe != org.umn.where2go.data.Vibe.UNKNOWN })
                                            .filterNotNull().joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                    km?.let { Text(RoutingRepository.formatDistance(it), style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary) }
                                }
                            }
                            if (localResults.isNotEmpty() && results.isNotEmpty()) {
                                Text("Alamat lain di sekitar", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp))
                            }
                            searchMessage?.let { message ->
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            results.take(5).forEach { place ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            mapView.controller.animateTo(
                                                GeoPoint(place.latitude, place.longitude)
                                            )
                                            mapView.controller.setZoom(17.0)
                                            clearRoute()
                                            selected = Destination(place.name, place.address, place.latitude, place.longitude, null)
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Place,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 10.dp)
                                    ) {
                                        Text(
                                            text = place.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = place.address,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            ) {
                Text(
                    text = "© OpenStreetMap contributors",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun createOpenStreetMapView(context: Context): MapView {
    val cacheDirectory = File(context.cacheDir, "osmdroid")
    val tileDirectory = File(cacheDirectory, "tiles")
    cacheDirectory.mkdirs()
    tileDirectory.mkdirs()

    Configuration.getInstance().apply {
        userAgentValue = "${context.packageName}/1.0 (Where2Go Android app)"
        osmdroidBasePath = cacheDirectory
        osmdroidTileCache = tileDirectory
    }

    return MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        setBuiltInZoomControls(false)
        controller.setZoom(14.0)
        controller.setCenter(GeoPoint(-6.256, 106.618))
    }
}

private var lastPhotonRequestAt = 0L

private suspend fun searchOpenStreetMap(query: String, nearLat: Double? = null, nearLon: Double? = null): List<OSMPlace> {
    val waitMs = 1000L - (System.currentTimeMillis() - lastPhotonRequestAt)
    if (waitMs > 0) delay(waitMs)
    lastPhotonRequestAt = System.currentTimeMillis()

    val encodedQuery = URLEncoder.encode(query, Charsets.UTF_8.name())
    // Bias lokasi: hasil yang dekat pengguna (atau Jabodetabek kalau lokasi belum ada) diprioritaskan.
    val lat = nearLat ?: -6.2
    val lon = nearLon ?: 106.8
    val url = URL("https://photon.komoot.io/api/?q=$encodedQuery&limit=8&lat=$lat&lon=$lon&location_bias_scale=0.5")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "Where2Go/1.0 (org.umn.where2go)")
        setRequestProperty("Accept", "application/geo+json, application/json")
    }

    return try {
        val response = connection.inputStream.bufferedReader().use { it.readText() }
        val features = JSONObject(response).optJSONArray("features") ?: return emptyList()
        buildList {
            for (index in 0 until features.length()) {
                val feature = features.optJSONObject(index) ?: continue
                val geometry = feature.optJSONObject("geometry") ?: continue
                val coordinates = geometry.optJSONArray("coordinates") ?: continue
                if (coordinates.length() < 2) continue

                val properties = feature.optJSONObject("properties") ?: JSONObject()
                val name = properties.optString("name").ifBlank {
                    properties.optString("street").ifBlank {
                        properties.optString("city").ifBlank { "Tempat tanpa nama" }
                    }
                }
                val address = listOf(
                    properties.optString("street"),
                    properties.optString("city"),
                    properties.optString("state"),
                    properties.optString("country")
                ).filter { it.isNotBlank() && it != "null" }
                    .distinct()
                    .joinToString(", ")

                add(
                    OSMPlace(
                        name = name,
                        address = address,
                        longitude = coordinates.optDouble(0),
                        latitude = coordinates.optDouble(1)
                    )
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}









