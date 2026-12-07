package org.umn.where2go.ui.screen

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.where2go.data.Where2GoBackend
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenStreetMapLocationPicker(
    initialLatitude: Double?,
    initialLongitude: Double?,
    onBack: () -> Unit,
    onLocationSelected: (Double, Double, String) -> Unit
) {
    val context = LocalContext.current
    val adminVm: org.umn.where2go.viewmodel.AdminViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    val mapView = remember(context) { createBusinessLocationMap(context) }
    var selectedPoint by remember {
        mutableStateOf(
            if (initialLatitude != null && initialLongitude != null) {
                GeoPoint(initialLatitude, initialLongitude)
            } else null
        )
    }
    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<BusinessMapResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var selectedAddress by remember { mutableStateOf("") }
    val currentOnLocationSelected by rememberUpdatedState(onLocationSelected)

    DisposableEffect(mapView) {
        val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint?): Boolean {
                point ?: return false
                selectedPoint = GeoPoint(point.latitude, point.longitude)
                selectedAddress = ""
                return true
            }

            override fun longPressHelper(point: GeoPoint?): Boolean {
                point ?: return false
                selectedPoint = GeoPoint(point.latitude, point.longitude)
                selectedAddress = ""
                return true
            }
        })
        mapView.overlays.add(tapOverlay)
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    LaunchedEffect(mapView, selectedPoint) {
        mapView.overlays.removeAll(
            mapView.overlays.filterIsInstance<Marker>().filter { it.title == "Lokasi terpilih" }
        )
        selectedPoint?.let { point ->
            mapView.overlays.add(Marker(mapView).apply {
                position = point
                title = "Lokasi terpilih"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            })
            mapView.controller.animateTo(point)
        }
        mapView.invalidate()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pilih Lokasi") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
            val darkMap = org.umn.where2go.ui.theme.LocalDarkTheme.current
            LaunchedEffect(mapView, darkMap) { mapView.applyMapTheme(darkMap) }
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp),
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Cari nama tempat atau alamat") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (query.isNotBlank() && !searching) {
                                    searching = true
                                    scope.launch {
                                        searchResults = runCatching {
                                            withContext(Dispatchers.IO) { searchBusinessMap(query) }
                                        }.getOrDefault(emptyList())
                                        searching = false
                                    }
                                }
                            }),
                            trailingIcon = {
                                IconButton(onClick = {
                                    if (query.isNotBlank() && !searching) {
                                        searching = true
                                        scope.launch {
                                            searchResults = runCatching {
                                                withContext(Dispatchers.IO) { searchBusinessMap(query) }
                                            }.getOrDefault(emptyList())
                                            searching = false
                                        }
                                    }
                                }) {
                                    if (searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Filled.Search, contentDescription = "Cari lokasi")
                                }
                            }
                        )
                    }
                    searchResults.take(5).forEach { result ->
                        TextButton(onClick = {
                            selectedPoint = GeoPoint(result.latitude, result.longitude)
                            selectedAddress = result.address
                            query = result.name
                            searchResults = emptyList()
                            mapView.controller.animateTo(GeoPoint(result.latitude, result.longitude))
                            mapView.controller.setZoom(17.0)
                        }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(result.name, fontWeight = FontWeight.SemiBold)
                                Text(result.address, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        selectedPoint?.let {
                            if (selectedAddress.isNotBlank()) selectedAddress
                            else "Lokasi: %.6f, %.6f".format(it.latitude, it.longitude)
                        } ?: "Ketuk peta untuk memilih titik tempat",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("Peta © OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        enabled = selectedPoint != null,
                        onClick = {
                            selectedPoint?.let { currentOnLocationSelected(it.latitude, it.longitude, selectedAddress) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Gunakan Lokasi Ini") }
                }
            }
        }
    }
}

private data class BusinessMapResult(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double
)

private fun searchBusinessMap(query: String): List<BusinessMapResult> {
    val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
    val connection = (URL("https://photon.komoot.io/api/?q=$encoded&limit=6").openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "Where2Go/1.0 (Android app)")
        setRequestProperty("Accept", "application/geo+json, application/json")
    }
    return try {
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
        buildList {
            for (index in 0 until features.length()) {
                val feature = features.optJSONObject(index) ?: continue
                val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (coordinates.length() < 2) continue
                val properties = feature.optJSONObject("properties") ?: JSONObject()
                val name = properties.optString("name").ifBlank {
                    properties.optString("street").ifBlank { properties.optString("city", "Lokasi") }
                }
                val address = listOf("street", "housenumber", "district", "city", "state")
                    .map { properties.optString(it) }
                    .filter { it.isNotBlank() && it != "null" }
                    .distinct().joinToString(", ").ifBlank { name }
                add(BusinessMapResult(name, address, coordinates.optDouble(1), coordinates.optDouble(0)))
            }
        }
    } finally {
        connection.disconnect()
    }
}

private fun createBusinessLocationMap(context: android.content.Context): MapView {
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
        setBuiltInZoomControls(true)
        controller.setZoom(15.0)
        controller.setCenter(GeoPoint(-6.256, 106.618))
    }
}

@Composable
internal fun AdminReviewPanel(context: android.content.Context) {
    val adminVm: org.umn.where2go.viewmodel.AdminViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<Where2GoBackend.PlaceSubmission>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var busyId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(refresh) {
        try { entries = withContext(Dispatchers.IO) { adminVm.pendingBusinesses() }; status = null }
        catch (e: Exception) { status = e.message ?: "Daftar admin gagal dimuat." }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Peninjauan Admin", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        status?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (entries.isEmpty() && status == null) Text("Tidak ada pendaftaran yang menunggu.")
        entries.forEach { entry ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(entry.name, fontWeight = FontWeight.Bold)
                    Text("${entry.category} · ${entry.address}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = busyId == null, onClick = {
                            scope.launch { busyId = entry.id
                                try { withContext(Dispatchers.IO) { adminVm.reviewBusiness(entry.id, true) }; refresh++ }
                                catch (e: Exception) { status = e.message ?: "Gagal menyetujui." }
                                busyId = null
                            }
                        }) { Text("Setujui") }
                        OutlinedButton(enabled = busyId == null, onClick = {
                            scope.launch { busyId = entry.id
                                try { withContext(Dispatchers.IO) { adminVm.reviewBusiness(entry.id, false) }; refresh++ }
                                catch (e: Exception) { status = e.message ?: "Gagal menolak." }
                                busyId = null
                            }
                        }) { Text("Tolak") }
                    }
                }
            }
        }
    }
}
