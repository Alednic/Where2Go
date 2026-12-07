package org.umn.where2go.ui.screen

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.where2go.R
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.Where2GoBackend.EditablePlace
import org.umn.where2go.ui.components.PhotoBox
import org.umn.where2go.ui.theme.Vermilion

private val PRICE_LEVELS = listOf("LOW" to "Murah", "MEDIUM" to "Sedang", "HIGH" to "Premium")
private val BASE_FACILITIES = listOf("Wi-Fi", "Colokan", "AC", "Parkir", "No Rokok", "Pet Friendly")
private val HOURS_REGEX = Regex("""(\d{1,2})[:.](\d{2})\s*[-–]\s*(\d{1,2})[:.](\d{2})""")

/** Admin: daftar semua tempat → ketuk untuk mengedit. */
@Composable
internal fun AdminPlacesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val adminVm: org.umn.where2go.viewmodel.AdminViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    var places by remember { mutableStateOf<List<EditablePlace>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<EditablePlace?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        runCatching { withContext(Dispatchers.IO) { adminVm.adminPlaces() } }
            .onSuccess { places = it; error = null }.onFailure { error = it.message; places = places ?: emptyList() }
    }

    editing?.let { place ->
        AdminEditPlacePage(place, onBack = { editing = null }, onSaved = { editing = null; reload++ })
        return
    }

    val q = query.trim().lowercase()
    val shown = places.orEmpty().filter { q.isBlank() || it.name.lowercase().contains(q) || it.address.lowercase().contains(q) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Kelola Tempat", onBack, subtitle = "Khusus admin · ubah jam, harga, foto, dll")
            SoftField("", query, { query = it }, placeholder = "Cari nama tempat atau alamat",
                leading = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(8.dp))
            when {
                places == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp), color = Vermilion)
                shown.isEmpty() -> MascotMessage(R.drawable.maskot_bingung, error ?: "Tempat tidak ditemukan",
                    if (error != null) "" else "Coba kata kunci lain.", Modifier.padding(24.dp))
                else -> LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown, key = { it.id }) { p ->
                        Surface(onClick = { editing = p }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 2.dp, border = androidx.compose.foundation.BorderStroke(1.dp, CardStroke)) {
                            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                PhotoBox(null, Modifier.size(56.dp), fallback = Vermilion, shape = RoundedCornerShape(12.dp), imageUrl = p.imageUrl)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(p.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                        if (!p.isActive) { Spacer(Modifier.width(6.dp)); SmallChip("Nonaktif", CardStroke, InkSoft) }
                                    }
                                    Text(p.address, fontSize = 11.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOf(p.openingHours.ifBlank { "Jam belum diisi" },
                                        if (p.minOrder > 0) "Min. Rp${"%,d".format(p.minOrder).replace(',', '.')}" else null)
                                        .filterNotNull().joinToString(" · "), fontSize = 11.sp, color = Vermilion)
                                }
                                Icon(Icons.Filled.Edit, "Edit", tint = InkSoft)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminEditPlacePage(place: EditablePlace, onBack: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val adminVm: org.umn.where2go.viewmodel.AdminViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    val hours = HOURS_REGEX.find(place.openingHours)?.groupValues

    var name by remember { mutableStateOf(place.name) }
    var category by remember { mutableStateOf(place.category) }
    var categoryOpen by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf(place.address) }
    var phone by remember { mutableStateOf(place.phone) }
    var opening by remember { mutableStateOf(hours?.let { "%02d:%s".format(it[1].toInt(), it[2]) } ?: "") }
    var closing by remember { mutableStateOf(hours?.let { "%02d:%s".format(it[3].toInt(), it[4]) } ?: "") }
    var minOrder by remember { mutableStateOf(if (place.minOrder > 0) place.minOrder.toString() else "") }
    var priceLevel by remember { mutableStateOf(place.priceLevel) }
    var priceMin by remember { mutableStateOf(place.priceMin?.toString().orEmpty()) }
    var priceMax by remember { mutableStateOf(place.priceMax?.toString().orEmpty()) }
    var facilityOptions by remember { mutableStateOf((BASE_FACILITIES + place.facilities).distinct()) }
    var facilities by remember { mutableStateOf(place.facilities.toSet()) }
    var tags by remember { mutableStateOf(place.cardTags.toSet()) }
    var description by remember { mutableStateOf(place.description) }
    var latitude by remember { mutableStateOf(place.latitude) }
    var longitude by remember { mutableStateOf(place.longitude) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var addFacility by remember { mutableStateOf(false) }
    var newFacility by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) { photoUri = it; removePhoto = false }
    }

    BackHandler { onBack() }
    if (showPicker) {
        OpenStreetMapLocationPicker(latitude, longitude, onBack = { showPicker = false }) { lat, lon, found ->
            latitude = lat; longitude = lon
            if (found.isNotBlank()) address = found
            showPicker = false
        }
        return
    }

    // Tag kartu dari tempat lama boleh di luar daftar standar; tetap ditampilkan supaya tidak hilang.
    val tagOptions = (MAP_TAGS + place.cardTags).distinct()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Edit Tempat", onBack, subtitle = place.name)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {

                // Foto
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Foto tempat", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp))
                        .border(1.dp, CardStroke, RoundedCornerShape(14.dp)).clickable { photoPicker.launch("image/*") },
                        contentAlignment = Alignment.Center) {
                        val shownImage: Any? = photoUri ?: place.imageUrl.takeUnless { removePhoto }
                        if (shownImage != null) {
                            AsyncImage(shownImage, "Foto tempat", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.PhotoCamera, null, tint = InkSoft)
                                Text("Pilih foto (JPG/PNG, maks. 5 MB)", fontSize = 12.sp, color = InkSoft)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { photoPicker.launch("image/*") }) { Text("Ganti Foto") }
                        if (photoUri != null || (place.imageUrl != null && !removePhoto)) {
                            TextButton(onClick = { photoUri = null; removePhoto = true }) { Text("Hapus Foto", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }

                SoftField("Nama Tempat", name, { name = it })
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Kategori", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Box {
                        Surface(onClick = { categoryOpen = true }, shape = RoundedCornerShape(12.dp), color = FieldBg, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(category, modifier = Modifier.weight(1f)); Icon(Icons.Filled.KeyboardArrowDown, null)
                            }
                        }
                        DropdownMenu(categoryOpen, { categoryOpen = false }) {
                            (CATEGORIES + category).distinct().forEach { c ->
                                DropdownMenuItem(text = { Text(c) }, onClick = { category = c; categoryOpen = false })
                            }
                        }
                    }
                }
                SoftField("Alamat", address, { address = it }, singleLine = false, minLines = 2)
                OutlinedButton(onClick = { showPicker = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.LocationOn, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (latitude != null && longitude != null) "Titik peta: %.5f, %.5f".format(latitude, longitude) else "Pilih titik di peta")
                }
                SoftField("Nomor Telepon", phone, { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Jam Operasional", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (hours == null && place.openingHours.isNotBlank()) {
                        Text("Sekarang: ${place.openingHours}", fontSize = 11.sp, color = InkSoft)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) { Text("Buka", fontSize = 11.sp, color = InkSoft); SoftField("", opening, { opening = it.take(5) }, placeholder = "07:00") }
                        Column(Modifier.weight(1f)) { Text("Tutup", fontSize = 11.sp, color = InkSoft); SoftField("", closing, { closing = it.take(5) }, placeholder = "22:00") }
                    }
                }

                BudgetFields(priceMin, { priceMin = it }, priceMax, { priceMax = it })
                SoftField("Minimum Order", minOrder, { minOrder = it.filter(Char::isDigit).take(9) }, placeholder = "0",
                    leading = { Text("Rp", color = InkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tingkat Harga", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PRICE_LEVELS.forEach { (code, label) -> SelectPill(label, priceLevel == code) { priceLevel = code } }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Fasilitas", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        facilityOptions.forEach { f -> SelectPill(f, f in facilities) { facilities = if (f in facilities) facilities - f else facilities + f } }
                        Box(Modifier.size(32.dp).clip(CircleShape).border(1.dp, CardStroke, CircleShape).clickable { addFacility = true },
                            contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, "Tambah fasilitas", Modifier.size(16.dp)) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tag di Map & Explore", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tagOptions.forEach { t -> SelectPill(t, t in tags) { tags = if (t in tags) tags - t else tags + t } }
                    }
                }
                SoftField("Deskripsi", description, { description = it }, singleLine = false, minLines = 4)

                PlaceStatusSection(place, busy, onBusy = { busy = it }, onError = { error = it }, onDone = onSaved)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                PrimaryPill(if (busy) "Menyimpan…" else "Simpan Perubahan", enabled = !busy, onClick = {
                    val timeRegex = Regex("\\d{2}:\\d{2}")
                    val bothTimes = opening.matches(timeRegex) && closing.matches(timeRegex)
                    error = when {
                        name.isBlank() -> "Nama tempat wajib diisi."
                        (opening.isNotBlank() || closing.isNotBlank()) && !bothTimes -> "Jam buka & tutup pakai format HH:mm, misalnya 07:00."
                        else -> null
                    }
                    if (error != null) return@PrimaryPill
                    scope.launch {
                        busy = true
                        try {
                            withContext(Dispatchers.IO) {
                                val image = when {
                                    photoUri != null -> adminVm.uploadBusinessPhoto(photoUri!!)
                                    removePhoto -> null
                                    else -> place.imageUrl
                                }
                                adminVm.adminUpdatePlace(place.copy(
                                    name = name, category = category, address = address, phone = phone,
                                    description = description,
                                    openingHours = if (bothTimes) "$opening-$closing" else place.openingHours,
                                    imageUrl = image, facilities = facilities.toList(), cardTags = tags.toList(),
                                    minOrder = minOrder.toIntOrNull() ?: 0, priceLevel = priceLevel,
                                    priceMin = priceMin.toIntOrNull(), priceMax = priceMax.toIntOrNull(),
                                    latitude = latitude, longitude = longitude
                                ))
                            }
                            Toast.makeText(context, "Perubahan ${name.trim()} tersimpan.", Toast.LENGTH_SHORT).show()
                            onSaved()
                        } catch (e: Exception) {
                            error = e.message ?: "Perubahan gagal disimpan."
                        }
                        busy = false
                    }
                })
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (addFacility) {
        AlertDialog(onDismissRequest = { addFacility = false },
            title = { Text("Tambah fasilitas") },
            text = { OutlinedTextField(newFacility, { newFacility = it.take(24) }, singleLine = true, placeholder = { Text("cth. Mushola") }) },
            confirmButton = {
                TextButton(onClick = {
                    val f = newFacility.trim()
                    if (f.isNotBlank()) { facilityOptions = (facilityOptions + f).distinct(); facilities = facilities + f }
                    newFacility = ""; addFacility = false
                }) { Text("Tambah") }
            },
            dismissButton = { TextButton(onClick = { addFacility = false }) { Text("Batal") } })
    }
}

/** Admin: nonaktifkan sementara (tutup/renovasi) atau hapus permanen (tutup selamanya). */
@Composable
private fun PlaceStatusSection(place: EditablePlace, busy: Boolean, onBusy: (Boolean) -> Unit, onError: (String?) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val adminVm: org.umn.where2go.viewmodel.AdminViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<String?>(null) }
    fun run(action: suspend () -> Unit, msg: String) {
        scope.launch {
            onBusy(true); onError(null)
            try { withContext(Dispatchers.IO) { action() }; Toast.makeText(context, msg, Toast.LENGTH_SHORT).show(); onDone() }
            catch (e: Exception) { onError(e.message ?: "Gagal mengubah status.") }
            onBusy(false)
        }
    }
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, CardStroke)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Status tempat", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (place.isActive) SmallChip("Aktif", androidx.compose.ui.graphics.Color(0xFFDCFCE7), androidx.compose.ui.graphics.Color(0xFF16A34A))
                else SmallChip("Nonaktif", CardStroke, InkSoft)
            }
            Text(if (place.isActive) "Tampil di Explore & Map." else "Sedang disembunyikan dari Explore & Map.", fontSize = 12.sp, color = InkSoft)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = { confirm = if (place.isActive) "off" else "on" }) {
                    Icon(if (place.isActive) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (place.isActive) "Nonaktifkan" else "Aktifkan lagi")
                }
                TextButton(enabled = !busy, onClick = { confirm = "delete" }) {
                    Icon(Icons.Filled.DeleteForever, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text("Hapus permanen", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(when (action) { "off" -> "Nonaktifkan ${place.name}?"; "on" -> "Aktifkan ${place.name}?"; else -> "Hapus ${place.name} permanen?" }) },
            text = { Text(when (action) {
                "off" -> "Untuk tutup sementara atau renovasi. Tempat disembunyikan dari Explore & Map, datanya tetap ada dan bisa diaktifkan lagi."
                "on" -> "Tempat akan tampil lagi di Explore & Map."
                else -> "Untuk tempat yang sudah tutup selamanya. Tempat beserta semua check-in, ulasan, dan favoritnya dihapus dan tidak bisa dikembalikan."
            }) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    when (action) {
                        "off" -> run({ adminVm.setPlaceActive(place.id, false) }, "${place.name} dinonaktifkan.")
                        "on" -> run({ adminVm.setPlaceActive(place.id, true) }, "${place.name} aktif lagi.")
                        else -> run({ adminVm.deletePlace(place.id) }, "${place.name} dihapus.")
                    }
                }) { Text(when (action) { "off" -> "Nonaktifkan"; "on" -> "Aktifkan"; else -> "Hapus permanen" },
                    color = if (action == "delete") MaterialTheme.colorScheme.error else Vermilion) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Batal") } })
    }
}
/** Range budget per orang (Rupiah), dipakai di Edit Tempat admin dan Daftarkan Tempat. */
@Composable
internal fun BudgetFields(min: String, onMin: (String) -> Unit, max: String, onMax: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Budget per orang", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text("Kisaran harga makan/minum satu orang, dipakai untuk filter budget di Explore.", fontSize = 11.sp, color = InkSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftField("", min, { onMin(it.filter(Char::isDigit).take(7)) }, placeholder = "25000", modifier = Modifier.weight(1f),
                leading = { Text("Rp", color = InkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Text("–")
            SoftField("", max, { onMax(it.filter(Char::isDigit).take(7)) }, placeholder = "50000", modifier = Modifier.weight(1f),
                leading = { Text("Rp", color = InkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
    }
}