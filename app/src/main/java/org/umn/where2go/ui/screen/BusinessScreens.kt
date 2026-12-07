package org.umn.where2go.ui.screen

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.where2go.R
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.Where2GoBackend.OwnerCheckIn
import org.umn.where2go.ui.theme.Vermilion
import org.umn.where2go.ui.theme.themed
import org.umn.where2go.ui.theme.LocalDarkTheme
import org.umn.where2go.ui.theme.Violet
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val LavenderLine @Composable get() = themed(Color(0xFFC9C3F7), Color(0xFF4A4290))
private val BarSoft = Color(0xFFF4977C)
private val BarStrong = Color(0xFFFF6A3D)

/* ============================== DASHBOARD ============================== */

@Composable
internal fun BusinessDashboardPage(
    profile: Where2GoBackend.Profile?,
    onBack: () -> Unit,
    onAddShop: () -> Unit,
    onStats: () -> Unit,
    onTags: () -> Unit,
    onPaywall: (afterPage: String) -> Unit
) {
    val context = LocalContext.current
    val bizVm: org.umn.where2go.viewmodel.BusinessViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Where2GoBackend.OwnedPlace>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var proUntil by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<Pair<Where2GoBackend.OwnedPlace, String>?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        runCatching { withContext(Dispatchers.IO) { bizVm.myOwnedPlaces() } }
            .onSuccess { items = it; error = null }.onFailure { error = it.message; items = items ?: emptyList() }
        proUntil = withContext(Dispatchers.IO) { runCatching { bizVm.partnerSubscriptionExpiry() }.getOrNull() }
    }
    val isAdmin = profile?.role == "admin"
    val hasPro = proUntil != null || isAdmin
    val name = profile?.name?.ifBlank { null } ?: "Partner"
    val level = levelOf(profile?.points ?: 0)

    fun run(action: suspend () -> Unit, done: String) {
        scope.launch {
            busy = true
            try { withContext(Dispatchers.IO) { action() }; Toast.makeText(context, done, Toast.LENGTH_SHORT).show(); reload++ }
            catch (e: Exception) { error = e.message }
            busy = false
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Dashboard", onBack) { InitialBadge(name) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PartnerGradient).padding(16.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Hello, ${name.substringBefore(' ')}!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                Text("Where2Go Partner", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                            }
                            Icon(Icons.Filled.Storefront, null, tint = Color.White)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Selamat datang di Dashboard Pemilik Tempat. Kelola & pantau tempat Anda di sini.",
                            color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.3f)) {
                                Text("Lv.$level Shop Owner", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                            }
                            if (hasPro) Surface(shape = RoundedCornerShape(50), color = Color(0xFFFFD27A)) {
                                Text(if (isAdmin && proUntil == null) "PRO · Admin" else "PRO s.d. ${proUntil?.let { dateLabel(it) }}",
                                    color = Color(0xFF3D2A00), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                            }
                        }
                    }
                }

                WhiteCard {
                    Text("TEMPAT ANDA", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Vermilion)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    when {
                        items == null -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = Vermilion)
                        items!!.isEmpty() -> MascotMessage(R.drawable.maskot_menunjuk, "Belum ada tempat terdaftar",
                            "Tekan \"Tambahkan Toko Baru\" untuk mendaftarkan tempat usahamu.", size = 120)
                        else -> items!!.forEachIndexed { index, place ->
                            if (index > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = CardStroke)
                            OwnedPlaceRow(place, index,
                                onToggle = { confirm = place to (if (place.status == "ACTIVE") "deactivate" else "activate") },
                                onDelete = { confirm = place to "delete" },
                                onCancel = { confirm = place to "cancel" })
                        }
                    }
                }

                WhiteCard {
                    Text("MENU", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    MenuButton(Icons.Filled.AddBusiness, "Tambahkan Toko Baru", onAddShop)
                    Spacer(Modifier.height(8.dp))
                    MenuButton(Icons.Filled.BarChart, "Lihat statistik kunjungan", locked = !hasPro,
                        onClick = { if (hasPro) onStats() else onPaywall("STATS") })
                    Spacer(Modifier.height(8.dp))
                    MenuButton(Icons.Filled.LocalOffer, "Kelola tag komunitas", locked = !hasPro,
                        onClick = { if (hasPro) onTags() else onPaywall("TAGS") })
                    if (!hasPro) {
                        Spacer(Modifier.height(6.dp))
                        Text("Statistik & tag komunitas termasuk paket Partner Pro.", fontSize = 11.sp, color = InkSoft)
                    }
                }
            }
        }
    }

    confirm?.let { (place, action) ->
        val (title, body, button) = when (action) {
            "deactivate" -> Triple("Nonaktifkan ${place.name}?",
                "Tempat disembunyikan dari Explore & Map, cocok untuk tutup sementara atau renovasi. Data, check-in, dan ulasan tetap tersimpan dan bisa diaktifkan lagi kapan saja.",
                "Nonaktifkan")
            "activate" -> Triple("Aktifkan ${place.name}?", "Tempat akan tampil lagi di Explore & Map.", "Aktifkan")
            "cancel" -> Triple("Batalkan pendaftaran?", "Pendaftaran ${place.name} akan dihapus dan tidak ditinjau admin.", "Batalkan pendaftaran")
            else -> Triple("Hapus ${place.name} permanen?",
                "Pilih ini kalau tempat sudah tutup selamanya. Tempat, semua check-in, ulasan, dan favoritnya akan dihapus dan tidak bisa dikembalikan.",
                "Hapus permanen")
        }
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(title) }, text = { Text(body) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    when (action) {
                        "deactivate" -> run({ bizVm.setPlaceActive(place.placeId!!, false) }, "${place.name} dinonaktifkan.")
                        "activate" -> run({ bizVm.setPlaceActive(place.placeId!!, true) }, "${place.name} aktif lagi.")
                        "cancel" -> run({ bizVm.cancelSubmission(place.submissionId!!) }, "Pendaftaran dibatalkan.")
                        else -> run({ bizVm.deletePlace(place.placeId!!) }, "${place.name} dihapus.")
                    }
                }) { Text(button, color = if (action == "delete" || action == "cancel") MaterialTheme.colorScheme.error else Vermilion) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Batal") } })
    }
}

@Composable
private fun OwnedPlaceRow(place: Where2GoBackend.OwnedPlace, index: Int, onToggle: () -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (place.imageUrl != null) {
            org.umn.where2go.ui.components.PhotoBox(null, Modifier.size(40.dp), fallback = Vermilion,
                shape = RoundedCornerShape(10.dp), imageUrl = place.imageUrl)
        } else StoreIcon(if (index % 2 == 0) Vermilion else Color(0xFF6E9BF5))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(place.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(place.address, fontSize = 11.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        StatusChip(place.status)
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Pilihan untuk ${place.name}") }
            DropdownMenu(menu, { menu = false }) {
                if (place.placeId != null) {
                    DropdownMenuItem(
                        text = { Text(if (place.status == "ACTIVE") "Nonaktifkan (tutup sementara)" else "Aktifkan lagi") },
                        leadingIcon = { Icon(if (place.status == "ACTIVE") Icons.Filled.PauseCircle else Icons.Filled.PlayCircle, null) },
                        onClick = { menu = false; onToggle() })
                    DropdownMenuItem(text = { Text("Hapus permanen (tutup)", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() })
                } else {
                    DropdownMenuItem(text = { Text("Batalkan pendaftaran", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onCancel() })
                }
            }
        }
    }
}

private fun dateLabel(iso: String): String =
    parseIso(iso)?.let { SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(it) } ?: iso.take(10)

@Composable
private fun InitialBadge(name: String) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(Vermilion), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StoreIcon(color: Color) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(color), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Storefront, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun StatusChip(status: String) = when (status) {
    "APPROVED", "ACTIVE" -> SmallChip("Aktif", themed(Color(0xFFDCFCE7), Color(0xFF173A2A)), Color(0xFF16A34A))
    "INACTIVE" -> SmallChip("Nonaktif", themed(Color(0xFFEDEDED), Color(0xFF33302E)), themed(Color(0xFF6B6B6B), Color(0xFFBDB0AA)))
    "REJECTED" -> SmallChip("Perlu perbaikan", themed(Color(0xFFFFE4E0), Color(0xFF3F1E1A)), Color(0xFFD92D20))
    else -> SmallChip("Pending", themed(Color(0xFFFEF3C7), Color(0xFF3D3512)), Color(0xFFD97706))
}

@Composable
private fun MenuButton(icon: ImageVector, label: String, onClick: () -> Unit, locked: Boolean = false) {
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = themed(Color(0xFFF6F5FF), Color(0xFF2A2740)),
        border = BorderStroke(1.dp, LavenderLine), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(vertical = 10.dp, horizontal = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            if (locked) {
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(50), color = Color(0xFFFFD27A)) {
                    Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, Modifier.size(11.dp), tint = Color(0xFF3D2A00))
                        Text(" PRO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3D2A00))
                    }
                }
            }
        }
    }
}

/* ============================== LANGGANAN PARTNER PRO ============================== */

@Composable
internal fun PartnerProPage(onBack: () -> Unit, onSubscribed: () -> Unit) {
    val context = LocalContext.current
    val bizVm: org.umn.where2go.viewmodel.BusinessViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf("YEARLY") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Partner Pro", onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().padding(top = 60.dp).clip(RoundedCornerShape(20.dp)).background(PartnerGradient)) {
                        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 70.dp, bottom = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Kenali pengunjungmu lebih dalam", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp,
                                textAlign = TextAlign.Center)
                            Text("Data check-in komunitas untuk mengembangkan tempat usahamu.", color = Color.White, fontSize = 12.sp,
                                textAlign = TextAlign.Center)
                        }
                    }
                    Image(painterResource(R.drawable.maskot_bintang), null, Modifier.size(130.dp).align(Alignment.TopCenter),
                        contentScale = ContentScale.Fit)
                }
                WhiteCard {
                    listOf(
                        Icons.Filled.BarChart to "Statistik kunjungan 7 hari & 4 minggu terakhir",
                        Icons.Filled.StarRate to "Vibe score, repeat visitor, dan peringkat tempat",
                        Icons.Filled.LocalOffer to "Tag komunitas terpopuler & yang perlu ditingkatkan",
                        Icons.Filled.ChatBubble to "Semua komentar pengunjung terbaru",
                    ).forEach { (icon, text) ->
                        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, tint = Violet, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                            Text(text, fontSize = 13.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlanCard("Bulanan", "Rp29.000", "/ bulan", null, plan == "MONTHLY", Modifier.weight(1f)) { plan = "MONTHLY" }
                    PlanCard("Tahunan", "Rp290.000", "/ tahun", "Hemat 2 bulan", plan == "YEARLY", Modifier.weight(1f)) { plan = "YEARLY" }
                }
                Text("Harga di atas contoh untuk demo, bisa diganti sesuai rencana bisnis.", fontSize = 11.sp, color = InkSoft)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                PrimaryPill(if (busy) "Memproses…" else "Langganan Sekarang", enabled = !busy, onClick = {
                    scope.launch {
                        busy = true; error = null
                        try {
                            val until = withContext(Dispatchers.IO) { bizVm.startPartnerSubscription(plan) }
                            Toast.makeText(context, "Partner Pro aktif sampai ${dateLabel(until)}.", Toast.LENGTH_LONG).show()
                            onSubscribed()
                        } catch (e: Exception) { error = e.message ?: "Langganan gagal diaktifkan." }
                        busy = false
                    }
                })
                Surface(shape = RoundedCornerShape(12.dp), color = themed(Color(0xFFFFF4E5), Color(0xFF3A2F17))) {
                    Text("Mode demo: pembayaran belum terhubung ke Google Play atau payment gateway, jadi langganan langsung aktif tanpa biaya.",
                        fontSize = 11.sp, modifier = Modifier.padding(12.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun PlanCard(title: String, price: String, per: String, badge: String?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp),
        color = if (selected) Vermilion.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Vermilion else CardStroke)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                RadioButton(selected = selected, onClick = onClick, modifier = Modifier.size(20.dp))
            }
            Text(price, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Text(per, fontSize = 11.sp, color = InkSoft)
            if (badge != null) {
                Spacer(Modifier.height(6.dp))
                SmallChip(badge, Color(0xFFFFD27A), Color(0xFF3D2A00))
            }
        }
    }
}
/* ============================== DAFTARKAN TEMPAT ============================== */

// Where2Go fokus tempat makan & minum.
internal val CATEGORIES = listOf("Kafe", "Restoran", "Warung Makan", "Street Food", "Bakery & Dessert", "Lainnya")
internal val MAP_TAGS = listOf(
    // Suasana
    "Tenang", "Ramai", "Nugas", "Nongkrong", "Date", "Ramah Anak", "Instagramable", "Live Music", "Outdoor",
    // Harga & waktu
    "Budget", "Porsi Besar", "Sarapan", "Brunch", "Makan Siang", "Makan Malam", "Buka Malam",
    // Jenis makanan & minuman
    "Ngopi", "Kopi Enak", "Masakan Nusantara", "Mie & Bakso", "Sate", "Martabak", "Pedas", "Jepang", "Western",
    "Roti & Kue", "Dessert", "Vegetarian", "Halal", "Non-Halal",
    // Fasilitas kerja
    "Wi-Fi Kencang", "Colokan Banyak")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RegisterPlacePage(avatarUrl: String, onBack: () -> Unit, onBackToDashboard: () -> Unit) {
    val context = LocalContext.current
    val bizVm: org.umn.where2go.viewmodel.BusinessViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(1) }
    var done by remember { mutableStateOf(false) }

    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var categoryOpen by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var latitude by remember { mutableStateOf<Double?>(null) }
    var longitude by remember { mutableStateOf<Double?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    var opening by remember { mutableStateOf("07:00") }
    var closing by remember { mutableStateOf("22:00") }
    var facilityOptions by remember { mutableStateOf(listOf("Wi-Fi", "Colokan", "AC", "Parkir", "No Rokok", "Pet Friendly")) }
    var facilities by remember { mutableStateOf(setOf<String>()) }
    var mapTags by remember { mutableStateOf(setOf<String>()) }
    var addFacility by remember { mutableStateOf(false) }
    var newFacility by remember { mutableStateOf("") }
    var minOrder by remember { mutableStateOf("") }
    var priceMin by remember { mutableStateOf("") }
    var priceMax by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) photoUri = it }

    BackHandler(enabled = step == 2 && !done) { step = 1; message = null }

    if (showPicker) {
        OpenStreetMapLocationPicker(
            initialLatitude = latitude, initialLongitude = longitude,
            onBack = { showPicker = false },
            onLocationSelected = { lat, lon, found ->
                latitude = lat; longitude = lon
                if (found.isNotBlank()) address = found
                showPicker = false
            }
        )
        return
    }

    if (done) {
        RegisterSuccess(name, address, buildList { add(category); addAll(facilities) }, onBackToDashboard)
        return
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader(if (step == 1) "Daftarkan Tempat" else "Detail Tempat",
                onBack = { if (step == 2) { step = 1; message = null } else onBack() },
                subtitle = "Langkah $step dari 2") { Avatar(avatarUrl.ifBlank { null }, 34) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f).height(3.dp).background(Vermilion))
                Box(Modifier.weight(1f).height(3.dp).background(if (step == 2) Vermilion else themed(Color(0xFFD9D9D9), Color(0xFF4A3E39))))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (step == 1) {
                    SoftField("Nama Tempat", name, { name = it }, placeholder = "cth. Kafe 123 BSD")
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Kategori", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Box {
                            Surface(onClick = { categoryOpen = true }, shape = RoundedCornerShape(12.dp), color = FieldBg,
                                modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(category.ifBlank { "Pilih kategori…" }, modifier = Modifier.weight(1f),
                                        color = if (category.isBlank()) themed(Color(0xFFA9A6B8), Color(0xFF8E8A9E)) else Color.Unspecified)
                                    Icon(Icons.Filled.KeyboardArrowDown, null)
                                }
                            }
                            DropdownMenu(categoryOpen, { categoryOpen = false }) {
                                CATEGORIES.forEach { option ->
                                    DropdownMenuItem(text = { Text(option) }, onClick = { category = option; categoryOpen = false },
                                        leadingIcon = if (option == category) ({ Icon(Icons.Filled.Check, null) }) else null)
                                }
                            }
                        }
                    }
                    SoftField("Alamat Lengkap", address, { address = it }, placeholder = "Nama jalan, nomor, kelurahan…",
                        singleLine = false, minLines = 3)
                    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.LocationOn, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (latitude != null) "Titik dipilih (%.5f, %.5f)".format(latitude, longitude) else "Pilih titik di peta")
                    }
                    SoftField("Nomor Telepon", phone, { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' } },
                        placeholder = "+62 812 0000 0000", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Foto tempat", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Box(Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(14.dp))
                            .border(1.dp, themed(Color(0xFFD9D9D9), Color(0xFF4A3E39)), RoundedCornerShape(14.dp))
                            .clickable { photoPicker.launch("image/*") }, contentAlignment = Alignment.Center) {
                            if (photoUri != null) {
                                AsyncImage(photoUri, "Foto tempat", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.PhotoCamera, null, tint = Color.Gray)
                                    Text("Tambah foto", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = InkSoft)
                                    Text("JPG atau PNG, maks. 5 MB", fontSize = 10.sp, color = Color.Gray)
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Jam Operasional", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("Buka", fontSize = 11.sp, color = InkSoft)
                                SoftField("", opening, { opening = it.take(5) }, placeholder = "07:00")
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Tutup", fontSize = 11.sp, color = InkSoft)
                                SoftField("", closing, { closing = it.take(5) }, placeholder = "22:00")
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Fasilitas yang tersedia", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            facilityOptions.forEach { f ->
                                SelectPill(f, f in facilities) { facilities = if (f in facilities) facilities - f else facilities + f }
                            }
                            Box(Modifier.size(32.dp).clip(CircleShape).border(1.dp, themed(Color(0xFFD9D9D9), Color(0xFF4A3E39)), CircleShape)
                                .clickable { addFacility = true }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, "Tambah fasilitas", Modifier.size(16.dp))
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tag di Map & Explore", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MAP_TAGS.forEach { t -> SelectPill(t, t in mapTags) { mapTags = if (t in mapTags) mapTags - t else mapTags + t } }
                        }
                    }
                    BudgetFields(priceMin, { priceMin = it }, priceMax, { priceMax = it })
                    SoftField("Min. Order", minOrder, { minOrder = it.filter(Char::isDigit) }, placeholder = "0",
                        leading = { Text("Rp", color = InkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    SoftField("Deskripsi Singkat", description, { description = it }, placeholder = "Ceritakan keunikan tempat kamu…",
                        singleLine = false, minLines = 4)
                }

                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                if (step == 1) {
                    PrimaryPill("Next", onClick = {
                        message = when {
                            name.isBlank() -> "Nama tempat wajib diisi."
                            category.isBlank() -> "Pilih kategori tempat."
                            address.isBlank() -> "Alamat wajib diisi."
                            else -> null
                        }
                        if (message == null) step = 2
                    })
                } else {
                    PrimaryPill(if (busy) "Mengirim…" else "Daftarkan Sekarang", enabled = !busy, onClick = {
                        val timeRegex = Regex("\\d{2}:\\d{2}")
                        if (!opening.matches(timeRegex) || !closing.matches(timeRegex)) {
                            message = "Jam operasional harus memakai format HH:mm, misalnya 07:00."; return@PrimaryPill
                        }
                        scope.launch {
                            busy = true; message = null
                            try {
                                withContext(Dispatchers.IO) {
                                    val uploaded = photoUri?.let { bizVm.uploadBusinessPhoto(it) }
                                    bizVm.submitBusiness(name, category, address, phone, description,
                                        "$opening-$closing", facilities, mapTags, minOrder.toIntOrNull() ?: 0, latitude, longitude, uploaded,
                                        priceMin.toIntOrNull(), priceMax.toIntOrNull())
                                }
                                done = true
                            } catch (e: Exception) {
                                message = e.message ?: "Pendaftaran gagal."
                            }
                            busy = false
                        }
                    })
                    Text(buildTermsText(), fontSize = 10.sp, color = Color.Gray, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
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
                    if (f.isNotBlank()) {
                        if (f !in facilityOptions) facilityOptions = facilityOptions + f
                        facilities = facilities + f
                    }
                    newFacility = ""; addFacility = false
                }) { Text("Tambah") }
            },
            dismissButton = { TextButton(onClick = { addFacility = false }) { Text("Batal") } })
    }
}

private fun buildTermsText() = "Dengan mendaftar kamu menyetujui Syarat & Ketentuan Where2Go."

@Composable
internal fun SelectPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(50),
        color = if (selected) themed(Color(0xFFFFEEE8), Color(0xFF3D241A)) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) Vermilion else themed(Color(0xFFD9D9D9), Color(0xFF4A3E39)))) {
        Text(label, color = if (selected) Vermilion else Color.Unspecified, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegisterSuccess(name: String, address: String, tags: List<String>, onBackToDashboard: () -> Unit) {
    BackHandler { onBackToDashboard() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(32.dp))
            Image(painterResource(R.drawable.maskot_sukses), null, Modifier.size(180.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.height(12.dp))
            Text("Yeay, berhasil!", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Text("Data $name sudah diterima Where2Go. Tim kami akan memverifikasinya sebelum tampil di aplikasi.",
                textAlign = TextAlign.Center, color = InkSoft, fontSize = 13.sp)
            Spacer(Modifier.height(20.dp))
            Surface(shape = RoundedCornerShape(16.dp), color = themed(Color(0xFFF0EFFD), Color(0xFF2A2740)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("RINGKASAN TEMPAT", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StoreIcon(Vermilion)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, fontWeight = FontWeight.Bold)
                            Text(address, fontSize = 11.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        StatusChip("PENDING")
                    }
                    if (tags.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            tags.take(5).forEach { SmallChip(it, Violet, Color.White) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            PrimaryPill("Kembali ke Dashboard", onClick = onBackToDashboard)
        }
    }
}

/* ============================== DATA PEMILIK ============================== */

private class OwnerData(
    val checkIns: List<OwnerCheckIn>,
    val places: List<Where2GoBackend.BusinessStats>,
    val ranks: Map<Long, Int>
)

@Composable
private fun rememberOwnerData(): Triple<OwnerData?, String?, Boolean> {
    val context = LocalContext.current
    val bizVm: org.umn.where2go.viewmodel.BusinessViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    var data by remember { mutableStateOf<OwnerData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val places = bizVm.businessStats()
                val checkIns = bizVm.ownerCheckIns()
                val ranks = runCatching { bizVm.placeRanks() }.getOrDefault(emptyMap())
                data = OwnerData(checkIns, places, ranks)
            } catch (e: Exception) { error = e.message }
        }
        loading = false
    }
    return Triple(data, error, loading)
}

private fun OwnerCheckIn.millis(): Long = parseIso(createdAt)?.time ?: 0L
private const val DAY = 86_400_000L

/* ============================== STATISTIK KUNJUNGAN ============================== */

@Composable
internal fun VisitStatsPage(profile: Where2GoBackend.Profile?, onBack: () -> Unit) {
    val (data, error, loading) = rememberOwnerData()
    var selected by remember { mutableStateOf<Long?>(null) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Statistik Kunjungan", onBack) { Avatar(profile?.avatarUrl?.ifBlank { null }, 34) }
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp), color = Vermilion)
                data == null -> MascotMessage(R.drawable.maskot_bingung, "Statistik belum bisa dimuat", error.orEmpty(), Modifier.padding(24.dp))
                data.places.isEmpty() -> MascotMessage(R.drawable.maskot_menunjuk, "Belum ada tempat aktif",
                    "Statistik muncul setelah tempatmu disetujui admin dan mulai dikunjungi.", Modifier.padding(24.dp))
                else -> StatsContent(data, selected, { selected = it }, profile?.name.orEmpty())
            }
        }
    }
}

@Composable
private fun StatsContent(data: OwnerData, selected: Long?, onSelect: (Long?) -> Unit, ownerName: String) {
    val list = data.checkIns.filter { selected == null || it.placeId == selected }
    val now = System.currentTimeMillis()
    val today = startOfDay(Calendar.getInstance())

    val total = list.size
    val ratings = list.mapNotNull { it.rating }
    val vibeScore = if (ratings.isEmpty()) "–" else "%.1f".format(ratings.average())
    val tagCounts = list.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    val visitors = list.groupingBy { it.visitorKey }.eachCount()
    val repeat = if (visitors.isEmpty()) 0 else visitors.count { it.value >= 2 } * 100 / visitors.size

    // 7 hari terakhir (hari ini paling kanan)
    val dayFormat = SimpleDateFormat("EEE", Locale("id", "ID"))
    val days = (6 downTo 0).map { back -> today - back * DAY }
    val daily = days.map { start -> list.count { it.millis() in start until start + DAY } }
    val dayLabels = days.map { dayFormat.format(java.util.Date(it)).take(3) }

    // 4 minggu terakhir + perbandingan dengan 4 minggu sebelumnya
    val weekly = (3 downTo 0).map { w -> list.count { it.millis() in (now - (w + 1) * 7 * DAY) until (now - w * 7 * DAY) } }
    val prev = list.count { it.millis() in (now - 56 * DAY) until (now - 28 * DAY) }
    val current = weekly.sum()
    val change = when {
        prev > 0 -> (current - prev) * 100 / prev
        current > 0 -> null
        else -> 0
    }
    val thisWeek = list.count { it.millis() >= now - 7 * DAY }

    val placeIds = if (selected != null) listOf(selected) else data.places.map { it.placeId }
    val bestRank = placeIds.mapNotNull { data.ranks[it] }.minOrNull()
    val bestPlace = placeIds.minByOrNull { data.ranks[it] ?: Int.MAX_VALUE }?.let { id -> data.places.firstOrNull { it.placeId == id }?.name }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (data.places.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectPill("Semua", selected == null) { onSelect(null) }
                data.places.forEach { p -> SelectPill(p.name, selected == p.placeId) { onSelect(p.placeId) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("$total", "Check-ins", Modifier.weight(1f), highlight = true)
            MetricCard(vibeScore, "Vibe Score", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("${tagCounts.size}", "Tag Aktif", Modifier.weight(1f))
            MetricCard("$repeat%", "Repeat Visitor", Modifier.weight(1f))
        }

        WhiteCard {
            Text("TAG KOMUNITAS POPULER", fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            if (tagCounts.isEmpty()) Text("Belum ada tag dari pengunjung.", fontSize = 12.sp, color = InkSoft)
            val colors = listOf(Color(0xFF10B981), Violet, Color(0xFFE59A12))
            tagCounts.take(3).forEachIndexed { i, (tag, count) ->
                val pct = if (total == 0) 0 else count * 100 / total
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(tag, fontSize = 11.sp, color = InkSoft, modifier = Modifier.width(92.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.weight(1f).height(8.dp)) {
                        Box(Modifier.fillMaxWidth((pct / 100f).coerceIn(0.03f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(colors[i]))
                    }
                    Text("$pct%", fontSize = 10.sp, color = InkSoft, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
                }
            }
        }

        WhiteCard {
            Row {
                Text("TINGKAT KUNJUNGAN", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text("7 hari terakhir", fontSize = 10.sp, color = Vermilion, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Bars(daily, dayLabels, 160.dp)
        }

        WhiteCard {
            Row {
                Text("KUNJUNGAN MINGGUAN", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text("4 minggu terakhir", fontSize = 10.sp, color = Vermilion, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(when { change == null -> "Baru"; change >= 0 -> "+$change%"; else -> "$change%" },
                    fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(6.dp))
                val up = change == null || change >= 0
                Icon(if (up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, Modifier.size(14.dp),
                    tint = if (up) Color(0xFF16A34A) else Color(0xFFD92D20))
                Text("vs 4 minggu sebelumnya", fontSize = 10.sp, color = if (up) Color(0xFF16A34A) else Color(0xFFD92D20))
            }
            Spacer(Modifier.height(8.dp))
            Bars(weekly, listOf("Mg 1", "Mg 2", "Mg 3", "Mg 4"), 140.dp)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("$thisWeek", "Check-in minggu ini", Modifier.weight(1f), highlight = true)
            MetricCard(bestRank?.let { "#$it" } ?: "–", "Top Tempat", Modifier.weight(1f), lavender = true)
        }

        // Kartu ucapan dengan maskot
        val firstName = ownerName.substringBefore(' ').ifBlank { "Partner" }
        val (mascot, title, body) = when {
            bestRank != null && bestRank <= 5 && total > 0 -> Triple(R.drawable.maskot_bintang, "Selamat, $firstName!",
                "${bestPlace ?: "Tempatmu"} masuk top 5 tempat dengan check-in terbanyak di Where2Go. Pertahankan!")
            total > 0 -> Triple(R.drawable.maskot_senang, "Terus semangat, $firstName!",
                "${bestPlace ?: "Tempatmu"} ada di peringkat #${bestRank ?: "-"}. Ajak pengunjung check-in untuk naik peringkat.")
            else -> Triple(R.drawable.maskot_menunjuk, "Ayo mulai, $firstName!",
                "Belum ada check-in. Tempel info Where2Go di kasir agar pengunjung mau check-in.")
        }
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().padding(top = 70.dp).clip(RoundedCornerShape(18.dp)).background(PartnerGradient)) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 70.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(body, color = Color.White, fontSize = 11.sp, textAlign = TextAlign.Center)
                }
            }
            Image(painterResource(mascot), null, Modifier.size(140.dp).align(Alignment.TopCenter), contentScale = ContentScale.Fit)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun MetricCard(value: String, label: String, modifier: Modifier, highlight: Boolean = false, lavender: Boolean = false) {
    val bg = when { highlight -> Color(0xFFFFE7DD); lavender -> Color(0xFFEFEEFD); else -> Color.White }
    val fg = if (highlight) Vermilion else Color.Unspecified
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = bg, shadowElevation = 3.dp, border = BorderStroke(1.dp, CardStroke)) {
        Column(Modifier.padding(14.dp)) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = fg)
            Text(label, fontSize = 11.sp, color = if (highlight) Vermilion else InkSoft)
        }
    }
}

@Composable
private fun Bars(values: List<Int>, labels: List<String>, height: Dp) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$v", fontSize = 9.sp, color = InkSoft)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight((v / max.toFloat()).coerceAtLeast(0.03f))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (v == max && v > 0) BarStrong else BarSoft))
                }
                Spacer(Modifier.height(4.dp))
                Text(labels.getOrElse(i) { "" }, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Vermilion)
            }
        }
    }
}

/* ============================== TAG KOMUNITAS ============================== */

private val COMFORT_TAGS = listOf("AC Dingin", "Kursi Nyaman", "Meja Luas", "Colokan Ada")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommunityTagsPage(onBack: () -> Unit) {
    val (data, error, loading) = rememberOwnerData()
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Tag Komunitas", onBack)
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp), color = Vermilion)
                data == null -> MascotMessage(R.drawable.maskot_bingung, "Tag komunitas belum bisa dimuat", error.orEmpty(), Modifier.padding(24.dp))
                data.checkIns.isEmpty() -> MascotMessage(R.drawable.maskot_kamera, "Belum ada check-in",
                    "Komentar dan tag dari pengunjung tempatmu akan muncul di sini.", Modifier.padding(24.dp))
                else -> {
                    val now = System.currentTimeMillis()
                    val recent = data.checkIns.filter { it.millis() >= now - 30 * DAY }.ifEmpty { data.checkIns }
                    val rare = COMFORT_TAGS.map { tag -> tag to recent.count { tag in it.tags } * 100 / recent.size }
                        .filter { it.second < 30 }.sortedBy { it.second }
                    val lowRatings = recent.count { (it.rating ?: 5) <= 2 }
                    val comments = data.checkIns.filter { it.comment.isNotBlank() }.take(20)

                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (rare.isNotEmpty() || lowRatings > 0) {
                            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.5.dp, Color(0xFFE5484D)),
                                modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.WarningAmber, null, tint = Color(0xFFE5484D))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Perhatian: Perlu Ditingkatkan", color = Color(0xFFE5484D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    if (lowRatings > 0) WarningRow("Rating 1–2 bintang", "$lowRatings ulasan")
                                    rare.forEach { (tag, pct) -> WarningRow(tag, "hanya $pct% pengunjung") }
                                }
                            }
                        }

                        WhiteCard {
                            Text("KOMENTAR TERBARU", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = InkSoft)
                            Spacer(Modifier.height(10.dp))
                            if (comments.isEmpty()) Text("Pengunjung belum menulis komentar.", fontSize = 12.sp, color = InkSoft)
                            comments.forEachIndexed { i, c ->
                                if (i > 0) Spacer(Modifier.height(10.dp))
                                Row {
                                    InitialBadge(c.author)
                                    Spacer(Modifier.width(10.dp))
                                    Surface(shape = RoundedCornerShape(14.dp), color = themed(Color(0xFFF3F3F3), Color(0xFF2C231F)), modifier = Modifier.weight(1f)) {
                                        Column(Modifier.padding(10.dp)) {
                                            Row {
                                                Text(c.author, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                                Text(friendlyTime(c.createdAt), fontSize = 9.sp, color = Color.Gray)
                                            }
                                            if (data.places.size > 1) Text(c.placeName, fontSize = 10.sp, color = Violet)
                                            Text("“${c.comment}”", fontSize = 11.sp)
                                            c.rating?.let { Text("★".repeat(it) + "☆".repeat(5 - it), fontSize = 11.sp, color = Color(0xFFE5B112)) }
                                            if (c.tags.isNotEmpty()) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(c.tags.joinToString(" ") { "#" + it.replace(" ", "") }, fontSize = 10.sp, color = Vermilion)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val tip = rare.firstOrNull()?.let { (tag, pct) ->
                            "Pertimbangkan meningkatkan \"$tag\" — baru $pct% pengunjung menandainya."
                        } ?: if (lowRatings > 0) "Balas keluhan pengunjung dan perbaiki hal yang sering disebut di komentar."
                        else "Pengunjung puas! Ajak mereka meninggalkan komentar saat check-in."
                        Surface(shape = RoundedCornerShape(14.dp), color = themed(Color(0xFFFFEFE9), Color(0xFF3D241A)), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Image(painterResource(R.drawable.maskot_menunjuk), null, Modifier.size(56.dp), contentScale = ContentScale.Fit)
                                Spacer(Modifier.width(8.dp))
                                Text(tip, color = Vermilion, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WarningRow(label: String, value: String) {
    Surface(shape = RoundedCornerShape(8.dp), color = themed(Color(0xFFFFF1F1), Color(0xFF3A1E1E)), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, color = Color(0xFFE5484D), fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(value, color = Color(0xFFE5484D), fontSize = 11.sp)
        }
    }
}
