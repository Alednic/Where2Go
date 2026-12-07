package org.umn.where2go.ui.screen

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.where2go.R
import org.umn.where2go.viewmodel.ProfileViewModel
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.Where2GoBackend.CheckInHistory
import org.umn.where2go.ui.components.PhotoBox
import org.umn.where2go.ui.theme.Vermilion
import org.umn.where2go.ui.theme.themed
import org.umn.where2go.ui.theme.LocalDarkTheme
import org.umn.where2go.ui.theme.Violet
import java.util.Calendar

internal enum class ProfilePage { HOME, SETTINGS, EDIT, FAVORITES, HELP, ADMIN, ADMIN_PLACES, DASHBOARD, REGISTER, STATS, TAGS, PAYWALL, FEEDBACK, ADMIN_FEEDBACK }

private const val LOCAL_PREFS = "where2go_profile_prefs"
private const val KEY_HISTORY_CLEARED = "history_cleared_at"

internal val PREFERENCE_TAGS = listOf("Date", "Ngopi", "Ramai", "Kreatif", "Tenang", "Nyaman", "Outdoor", "Nightlife",
    "Hangout", "Premium", "Affordable", "Cocok Nugas", "Colokan", "Wi-Fi", "Nongkrong")

/** Halaman Profil beserta sub-halamannya (Setting, Edit, Help, Dashboard usaha, dst). */
@Composable
fun ProfileScreen(bottomBar: @Composable () -> Unit, onSignedOut: () -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    val stack = remember { mutableStateListOf(ProfilePage.HOME) }
    val page = stack.last()
    fun open(p: ProfilePage) { stack.add(p) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1) { back() }
    var paywallTarget by remember { mutableStateOf(ProfilePage.STATS) }

    // MVVM: semua data & aksi Profil lewat ProfileViewModel (data dari Room, tetap jalan offline).
    val vm: ProfileViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val profile by vm.profile.collectAsState()
    val history by vm.history.collectAsState()
    val syncStatus by vm.syncStatus.collectAsState()
    val preferences = vm.preferences
    val loading = vm.loading && profile == null
    val error = vm.error
    var historyClearedAt by remember {
        mutableLongStateOf(context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE).getLong(KEY_HISTORY_CLEARED, 0L))
    }

    val signOut: () -> Unit = { vm.signOut(onSignedOut) }

    when (page) {
        ProfilePage.HOME -> ProfileHome(
            bottomBar = bottomBar, profile = profile, history = history,
            visibleHistory = history.filter { (parseIso(it.createdAt)?.time ?: Long.MAX_VALUE) > historyClearedAt },
            loading = loading, error = error, syncStatus = syncStatus,
            onSettings = { open(ProfilePage.SETTINGS) }, onMyShop = { open(ProfilePage.DASHBOARD) },
            onEditCheckIn = vm::updateCheckIn, onDeleteCheckIn = vm::deleteCheckIn, onRetryCheckIn = vm::retryCheckIn
        )
        ProfilePage.SETTINGS -> SettingsPage(
            profile = profile, onBack = ::back, onEdit = { open(ProfilePage.EDIT) },
            onFavorites = { open(ProfilePage.FAVORITES) }, onHelp = { open(ProfilePage.HELP) },
            onAdmin = { open(ProfilePage.ADMIN) },
            onAdminPlaces = { open(ProfilePage.ADMIN_PLACES) },
            onFeedback = { open(ProfilePage.FEEDBACK) },
            onAdminFeedback = { open(ProfilePage.ADMIN_FEEDBACK) },
            onClearHistory = {
                val now = System.currentTimeMillis()
                context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_HISTORY_CLEARED, now).apply()
                historyClearedAt = now
                Toast.makeText(context, "Riwayat check-in dibersihkan dari perangkat ini.", Toast.LENGTH_SHORT).show()
            },
            onSignOut = signOut
        )
        ProfilePage.EDIT -> EditProfilePage(
            profile = profile, preferences = preferences, onBack = ::back,
            onSaved = { updated, prefs -> vm.onProfileSaved(updated, prefs); back() }
        )
        ProfilePage.FAVORITES -> FavoritesPage(onBack = ::back)
        ProfilePage.ADMIN_PLACES -> AdminPlacesPage(onBack = ::back)
        ProfilePage.FEEDBACK -> FeedbackPage(onBack = ::back)
        ProfilePage.ADMIN_FEEDBACK -> AdminFeedbackPage(onBack = ::back)
        ProfilePage.HELP -> HelpPage(onBack = ::back, onFeedback = { open(ProfilePage.FEEDBACK) })
        ProfilePage.ADMIN -> Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                BackHeader("Peninjauan Admin", ::back)
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) { AdminReviewPanel(context) }
            }
        }
        ProfilePage.DASHBOARD -> BusinessDashboardPage(
            profile = profile, onBack = ::back,
            onAddShop = { open(ProfilePage.REGISTER) },
            onStats = { open(ProfilePage.STATS) }, onTags = { open(ProfilePage.TAGS) },
            onPaywall = { target -> paywallTarget = ProfilePage.valueOf(target); open(ProfilePage.PAYWALL) }
        )
        ProfilePage.PAYWALL -> PartnerProPage(onBack = ::back, onSubscribed = {
            // Ganti halaman langganan dengan fitur yang tadi dipilih.
            back(); open(paywallTarget)
        })
        ProfilePage.REGISTER -> RegisterPlacePage(
            avatarUrl = profile?.avatarUrl.orEmpty(), onBack = ::back,
            onBackToDashboard = { back() }
        )
        ProfilePage.STATS -> VisitStatsPage(profile = profile, onBack = ::back)
        ProfilePage.TAGS -> CommunityTagsPage(onBack = ::back)
    }
}

/* ============================== PROFIL ============================== */

private data class BadgeDef(
    val name: String, val rule: String, val icon: ImageVector, val color: Color,
    val earned: (List<CheckInHistory>) -> Boolean
)

private val BADGES = listOf(
    BadgeDef("Explorer", "Lakukan check-in pertamamu.", Icons.Filled.Explore, Color(0xFFF5A524)) { it.isNotEmpty() },
    BadgeDef("Zen Finder", "Check-in 3 kali di tempat ber-vibe Tenang.", Icons.Filled.SelfImprovement, Color(0xFF14A38B)) { list ->
        list.count { it.vibe.equals("QUIET", true) } >= 3
    },
    BadgeDef("Curator", "Berikan total 20 tag di check-in kamu.", Icons.Filled.Star, Violet) { list ->
        list.sumOf { it.tags.size } >= 20
    },
    BadgeDef("Foodie", "Check-in di 5 tempat yang berbeda.", Icons.Filled.Restaurant, Color(0xFF6FA8DC)) { list ->
        list.map { it.placeId }.distinct().size >= 5
    },
    BadgeDef("Night Owl", "Check-in di atas jam 8 malam.", Icons.Filled.NightsStay, Color(0xFF3B3B58)) { list ->
        list.any { item ->
            parseIso(item.createdAt)?.let { d ->
                val h = Calendar.getInstance().apply { time = d }.get(Calendar.HOUR_OF_DAY); h >= 20 || h < 4
            } ?: false
        }
    }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileHome(
    bottomBar: @Composable () -> Unit,
    profile: Where2GoBackend.Profile?,
    history: List<CheckInHistory>,
    visibleHistory: List<CheckInHistory>,
    loading: Boolean,
    error: String?,
    syncStatus: org.umn.where2go.data.sync.SyncStatus,
    onSettings: () -> Unit,
    onMyShop: () -> Unit,
    onEditCheckIn: (requestId: String, vibe: String, comment: String, rating: Int?) -> Unit,
    onDeleteCheckIn: (requestId: String) -> Unit,
    onRetryCheckIn: (requestId: String) -> Unit
) {
    var badgeDialog by remember { mutableStateOf<BadgeDef?>(null) }
    var editing by remember { mutableStateOf<CheckInHistory?>(null) }
    var deleting by remember { mutableStateOf<CheckInHistory?>(null) }
    var showAllBadges by remember { mutableStateOf(false) }
    val points = profile?.points ?: 0
    val level = levelOf(points)

    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = bottomBar) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Profil", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    SyncStatusChip(syncStatus)
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp) {
                        IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Setting") }
                    }
                }
            }
            if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Vermilion) }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } }

            // Kartu oranye: foto, nama, username, level, XP
            item {
                Surface(shape = RoundedCornerShape(22.dp), color = Vermilion, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(profile?.avatarUrl, 70, ring = Color.White)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(profile?.name?.ifBlank { null } ?: "Pengguna Where2Go", color = Color.White,
                                    fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                profile?.username?.takeIf { it.isNotBlank() }?.let {
                                    Text("@$it", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                                }
                                val sub = listOf(profile?.bio.orEmpty().take(40), joinedLabel(profile?.createdAt.orEmpty()))
                                    .filter { it.isNotBlank() }.joinToString(" · ")
                                if (sub.isNotBlank()) Text(sub, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 2)
                                Spacer(Modifier.height(6.dp))
                                Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.25f)) {
                                    Text("Lv.$level ${levelTitle(level)}", color = Color.White, fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Text("XP menuju level ${level + 1}", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Text("${points % POINTS_PER_LEVEL} / $POINTS_PER_LEVEL", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (points % POINTS_PER_LEVEL) / POINTS_PER_LEVEL.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                            color = Color.White, trackColor = Color.White.copy(alpha = 0.3f),
                            drawStopIndicator = {}
                        )
                    }
                }
            }

            // Statistik
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox("${history.size}", "Check-ins", Modifier.weight(1f))
                    StatBox("${history.map { it.placeId }.distinct().size}", "Tempat", Modifier.weight(1f))
                    StatBox("${history.sumOf { it.tags.size }}", "Tags", Modifier.weight(1f))
                }
            }

            item {
                Surface(onClick = onMyShop, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, CardStroke), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Storefront, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("My Shop", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Badge
            item { Text("Badge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BADGES.forEach { badge ->
                        BadgeCircle(badge.name, badge.icon, badge.color, badge.earned(history)) { badgeDialog = badge }
                    }
                    BadgeCircle("More", Icons.Filled.Add, Color(0xFF9E9E9E), earned = true, outlined = true) { showAllBadges = true }
                }
            }

            // Riwayat check-in
            item { Text("Riwayat Check-in", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (!loading && visibleHistory.isEmpty()) {
                item {
                    MascotMessage(R.drawable.maskot_kamera, "Belum ada riwayat check-in",
                        "Check-in di tempat favoritmu untuk mengumpulkan XP dan membuka badge.", size = 140)
                }
            } else if (visibleHistory.isNotEmpty()) {
                item {
                    WhiteCard {
                        visibleHistory.take(20).forEachIndexed { index, item ->
                            if (index > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = CardStroke)
                            HistoryRow(item, onEdit = { editing = item }, onDelete = { deleting = item },
                                onRetry = { onRetryCheckIn(item.requestId) })
                        }
                    }
                }
            }
        }
    }

    editing?.let { item ->
        EditCheckInDialog(item, onDismiss = { editing = null }, onSave = { vibe, comment, rating ->
            onEditCheckIn(item.requestId, vibe, comment, rating); editing = null
        })
    }
    deleting?.let { item ->
        AlertDialog(onDismissRequest = { deleting = null },
            title = { Text("Hapus check-in di ${item.placeName}?") },
            text = { Text("Check-in dan poinnya ikut dihapus. Kalau sedang offline, penghapusan dikirim otomatis saat online.") },
            confirmButton = { TextButton(onClick = { onDeleteCheckIn(item.requestId); deleting = null }) {
                Text("Hapus", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Batal") } })
    }

    badgeDialog?.let { badge ->
        val earned = badge.earned(history)
        AlertDialog(onDismissRequest = { badgeDialog = null },
            icon = { Icon(badge.icon, null, tint = if (earned) badge.color else Color.Gray) },
            title = { Text(badge.name) },
            text = { Text(badge.rule + "\n\n" + if (earned) "Badge sudah kamu dapatkan!" else "Belum didapat.") },
            confirmButton = { TextButton(onClick = { badgeDialog = null }) { Text("Oke") } })
    }
    if (showAllBadges) {
        AlertDialog(onDismissRequest = { showAllBadges = false },
            title = { Text("Semua Badge") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BADGES.forEach { b ->
                        val earned = b.earned(history)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(b.icon, null, tint = if (earned) b.color else Color.LightGray)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(b.name + if (earned) " ✓" else "", fontWeight = FontWeight.Bold)
                                Text(b.rule, style = MaterialTheme.typography.bodySmall, color = InkSoft)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAllBadges = false }) { Text("Tutup") } })
    }
}

@Composable
private fun StatBox(value: String, label: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, CardStroke)) {
        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(label, fontSize = 11.sp, color = InkSoft)
        }
    }
}

@Composable
private fun BadgeCircle(name: String, icon: ImageVector, baseColor: Color, earned: Boolean, outlined: Boolean = false, onClick: () -> Unit) {
    // Warna badge yang terlalu gelap (Night Owl) dibuat lebih terang khusus di dark mode.
    val color = if (LocalDarkTheme.current && baseColor.luminance() < 0.2f) Color(0xFFB9B2FF) else baseColor
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(58.dp).clickable(onClick = onClick)) {
        Box(Modifier.size(50.dp).clip(CircleShape)
            .background(if (outlined) themed(Color(0xFFF2F2F2), Color(0xFF2C231F)) else if (earned) color.copy(alpha = 0.18f) else themed(Color(0xFFF0F0F0), Color(0xFF2C231F))),
            contentAlignment = Alignment.Center) {
            Icon(icon, name, tint = if (outlined) themed(Color.DarkGray, Color.LightGray) else if (earned) color else themed(Color(0xFFC4C4C4), Color(0xFF5A4F4A)), modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(name, fontSize = 10.sp, color = if (earned) InkSoft else themed(Color(0xFFBDBDBD), Color(0xFF6A5F5A)), maxLines = 1)
    }
}

@Composable
private fun HistoryRow(item: CheckInHistory, onEdit: () -> Unit, onDelete: () -> Unit, onRetry: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhotoBox(null, Modifier.size(46.dp), fallback = Vermilion, shape = RoundedCornerShape(12.dp),
                imageUrl = item.imageUrl ?: item.localPhotoPath)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.placeName, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(friendlyTime(item.createdAt) + (item.points?.let { " · +$it poin" } ?: ""), fontSize = 11.sp, color = InkSoft)
                // Status sinkron per item
                when (item.syncState) {
                    "PENDING_CREATE", "PENDING_UPDATE" -> Text("⏳ Menunggu sinkron", fontSize = 10.sp, color = Color(0xFFD97706))
                    "FAILED" -> Text("⚠ Gagal sinkron: ${item.error.orEmpty()}", fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.error, maxLines = 2)
                    else -> Unit
                }
            }
            val (bg, fg) = vibeColors(item.vibe)
            SmallChip(vibeLabel(item.vibe), bg, fg)
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, "Pilihan check-in") }
                DropdownMenu(menu, { menu = false }) {
                    if (item.syncState == "FAILED") DropdownMenuItem(text = { Text("Coba kirim lagi") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, null) }, onClick = { menu = false; onRetry() })
                    DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Hapus", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() })
                }
            }
        }
        if (item.comment.isNotBlank()) Text("“${item.comment}”", fontSize = 12.sp, color = InkSoft,
            modifier = Modifier.padding(start = 58.dp, top = 2.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Ubah vibe, nilai, dan komentar check-in; bisa saat offline (dikirim otomatis nanti). */
@Composable
private fun EditCheckInDialog(item: CheckInHistory, onDismiss: () -> Unit, onSave: (String, String, Int?) -> Unit) {
    var vibe by remember { mutableStateOf(item.vibe) }
    var comment by remember { mutableStateOf(item.comment) }
    var rating by remember { mutableStateOf(item.rating) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Edit check-in") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(item.placeName, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("QUIET" to "Tenang", "LIVELY" to "Ramai", "STUDY" to "Fokus").forEach { (code, label) ->
                        FilterChip(selected = vibe == code, onClick = { vibe = code }, label = { Text(label) })
                    }
                }
                Row {
                    (1..5).forEach { i ->
                        IconButton(onClick = { rating = i }, modifier = Modifier.size(36.dp)) {
                            Icon(if ((rating ?: 0) >= i) Icons.Filled.Star else Icons.Filled.StarBorder, "Nilai $i",
                                tint = Color(0xFFE5B112))
                        }
                    }
                }
                OutlinedTextField(comment, { comment = it.take(200) }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Komentar (min. 15 huruf untuk +5 poin)") })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(vibe, comment, rating) }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
}

/* ============================== SETTING ============================== */

@Composable
private fun SettingsPage(
    profile: Where2GoBackend.Profile?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onFavorites: () -> Unit,
    onHelp: () -> Unit,
    onAdmin: () -> Unit,
    onAdminPlaces: () -> Unit,
    onFeedback: () -> Unit,
    onAdminFeedback: () -> Unit,
    onClearHistory: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var confirmHistory by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Setting", onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Surface(shape = RoundedCornerShape(20.dp), color = Vermilion, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(profile?.avatarUrl, 76, ring = Color.White)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(profile?.name?.ifBlank { null } ?: "Pengguna Where2Go", color = Color.White,
                                fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            profile?.username?.takeIf { it.isNotBlank() }?.let {
                                Text("@$it", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(8.dp))
                            Surface(onClick = onEdit, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.25f)) {
                                Text("Edit Profile", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                SettingItem(Icons.Outlined.FavoriteBorder, "Favourites", onFavorites)
                SettingItem(Icons.Filled.Language, "Language") { showLanguage = true }
                SettingItem(Icons.Filled.LocationOn, "Location") {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)))
                    }
                }
                SettingItem(Icons.Filled.Cached, "Clear Cache") {
                    scope.launch {
                        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                        Toast.makeText(context, "Cache berhasil dibersihkan.", Toast.LENGTH_SHORT).show()
                    }
                }
                SettingItem(Icons.Filled.History, "Clear History") { confirmHistory = true }
                if (profile?.role == "admin") {
                    SettingItem(Icons.Filled.AdminPanelSettings, "Peninjauan Admin", onAdmin)
                    SettingItem(Icons.Filled.EditLocationAlt, "Kelola Tempat (Admin)", onAdminPlaces)
                    SettingItem(Icons.Filled.Inbox, "Kotak Masukan (Admin)", onAdminFeedback)
                }
                SettingItem(Icons.Filled.RateReview, "Kirim Masukan ke Developer", onFeedback)
                SettingItem(Icons.Filled.Logout, "Log Out", onSignOut)
            }
            TextButton(onClick = onHelp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp)) {
                Icon(Icons.Outlined.HelpOutline, null, Modifier.size(18.dp), tint = InkSoft)
                Spacer(Modifier.width(6.dp))
                Text("Help Center", color = InkSoft)
            }
        }
    }

    if (confirmHistory) {
        AlertDialog(onDismissRequest = { confirmHistory = false },
            title = { Text("Bersihkan riwayat?") },
            text = { Text("Riwayat check-in akan disembunyikan dari halaman Profil di perangkat ini. Poin, level, dan badge kamu tidak berubah.") },
            confirmButton = { TextButton(onClick = { confirmHistory = false; onClearHistory() }) { Text("Bersihkan") } },
            dismissButton = { TextButton(onClick = { confirmHistory = false }) { Text("Batal") } })
    }
    if (showLanguage) {
        AlertDialog(onDismissRequest = { showLanguage = false },
            title = { Text("Language") },
            text = { Text("Where2Go saat ini tersedia dalam Bahasa Indonesia.") },
            confirmButton = { TextButton(onClick = { showLanguage = false }) { Text("Oke") } })
    }
}

@Composable
private fun SettingItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Violet, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/* ============================== EDIT PROFIL ============================== */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditProfilePage(
    profile: Where2GoBackend.Profile?,
    preferences: Set<String>,
    onBack: () -> Unit,
    onSaved: (Where2GoBackend.Profile?, Set<String>) -> Unit
) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(profile?.name.orEmpty()) }
    var username by remember { mutableStateOf(profile?.username.orEmpty()) }
    var bio by remember { mutableStateOf(profile?.bio.orEmpty()) }
    var email by remember { mutableStateOf(profile?.email.orEmpty()) }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var prefs by remember { mutableStateOf(preferences) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) photoUri = it }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { accountVm.account() } }.onSuccess { acc ->
            if (acc.email.isNotBlank()) email = acc.email
            phone = acc.phone.removePrefix("+62")
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Edit Profil", onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally)) {
                    Avatar(photoUri ?: profile?.avatarUrl, 110)
                    Surface(onClick = { picker.launch("image/*") }, shape = CircleShape, color = Violet,
                        border = androidx.compose.foundation.BorderStroke(3.dp, Color.White),
                        modifier = Modifier.align(Alignment.BottomEnd).size(36.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PhotoCamera, "Ganti foto", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                SoftField("Nama", name, { name = it }, placeholder = "Nama tampilan")
                SoftField("Email Address", email, {}, enabled = false)
                SoftField("Username", username, { username = it.replace(" ", "") }, placeholder = "username",
                    leading = { Text("@", color = InkSoft) })
                SoftField("Bio", bio, { bio = it }, placeholder = "Ceritakan sedikit tentang kamu", singleLine = false, minLines = 2)
                SoftField("Password", password, { password = it }, placeholder = "Kosongkan jika tidak diubah",
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailing = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Tampilkan password")
                        }
                    })
                SoftField("Nomor Handphone", phone, { phone = it.filter(Char::isDigit).take(13) }, placeholder = "81234567890",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leading = { Text("+62", color = InkSoft, fontWeight = FontWeight.SemiBold) })

                Text("Vibe dan preferensi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PREFERENCE_TAGS.forEach { tag ->
                        FilterChip(selected = tag in prefs, onClick = { prefs = if (tag in prefs) prefs - tag else prefs + tag },
                            label = { Text(tag) })
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                PrimaryPill(if (busy) "Menyimpan…" else "Simpan", enabled = !busy, onClick = {
                    if (password.isNotEmpty() && password.length < 6) { message = "Password minimal 6 karakter."; return@PrimaryPill }
                    scope.launch {
                        busy = true; message = null
                        try {
                            val avatar = withContext(Dispatchers.IO) {
                                val uploaded = photoUri?.let { accountVm.uploadProfilePhoto(it) } ?: profile?.avatarUrl.orEmpty()
                                accountVm.saveProfile(name, username, bio, uploaded)
                                accountVm.savePreferences(prefs)
                                val normalized = phone.trimStart('0').removePrefix("62")
                                accountVm.updateAccount(if (normalized.isBlank()) "" else "+62$normalized",
                                    password.ifBlank { null })
                                uploaded
                            }
                            Toast.makeText(context, "Profil berhasil disimpan.", Toast.LENGTH_SHORT).show()
                            onSaved(profile?.copy(name = name.trim(), username = username.trim(), bio = bio.trim(), avatarUrl = avatar), prefs)
                        } catch (e: Exception) {
                            message = e.message ?: "Profil gagal disimpan."
                        }
                        busy = false
                    }
                })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/* ============================== FAVORIT ============================== */

@Composable
private fun FavoritesPage(onBack: () -> Unit) {
    // Dibaca dari Room lewat ProfileViewModel: tetap tampil saat offline.
    val vm: ProfileViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val items by vm.favoritePlaces.collectAsState(initial = null)
    val error: String? = null
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Favourites", onBack)
            when {
                items == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp), color = Vermilion)
                items!!.isEmpty() -> MascotMessage(R.drawable.maskot_bingung, error ?: "Belum ada tempat favorit",
                    "Tekan ikon hati di halaman detail tempat untuk menyimpannya di sini.", Modifier.padding(24.dp))
                else -> LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(items!!) { place ->
                        WhiteCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PhotoBox(null, Modifier.size(52.dp), fallback = Vermilion, shape = RoundedCornerShape(12.dp), imageUrl = place.imageUrl)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(place.name, fontWeight = FontWeight.Bold)
                                    Text(place.address, fontSize = 12.sp, color = InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(Icons.Filled.Favorite, null, tint = Vermilion)
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ============================== HELP ============================== */

private data class FaqSection(val title: String, val short: String, val icon: ImageVector, val color: Color, val items: List<Pair<String, String>>)

private val FAQ = listOf(
    FaqSection("Pencarian & Rekomendasi Tempat", "Pencarian &\nRekomendasi", Icons.Filled.Search, Violet, listOf(
        "Bagaimana cara mencari tempat nugas yang spesifik (misal: \"Tenang\" dan \"Wi-Fi\")?" to
            "Buka menu Explore atau Map, lalu gunakan filter. Pilih vibe (misalnya Tenang atau Fokus) dan fasilitas seperti Wi-Fi atau Colokan, kemudian terapkan filter.",
        "Apa arti vibe Tenang, Ramai, dan Fokus?" to
            "Vibe diambil dari check-in komunitas. Setiap pengguna yang check-in memilih suasana tempat saat itu, sehingga kamu bisa tahu suasana tempat sebelum berangkat.",
        "Bagaimana cara mengecek keramaian suatu tempat sebelum berangkat?" to
            "Buka halaman detail tempat. Di sana terlihat vibe, jumlah check-in, dan komentar terbaru dari pengunjung lain.",
        "Bagaimana cara menyimpan tempat favorit?" to
            "Tekan ikon hati di halaman detail tempat. Semua tempat favorit bisa dilihat di Profil > Setting > Favourites."
    )),
    FaqSection("Check In & Kontribusi Komunitas", "Check-in &\nCommunity", Icons.Filled.Groups, Vermilion, listOf(
        "Bagaimana cara check-in?" to
            "Tekan tombol Check In di tengah menu bawah, pilih tempatnya, lalu isi vibe, kenyamanan, aktivitas, dan kisaran harga.",
        "Berapa poin yang saya dapat dari check-in?" to
            "Pilih vibe & tag: 10 poin. Tambah komentar (min. 15 huruf): +5. Tambah foto: +10. Jadi satu check-in bisa sampai 25 poin. Setiap 100 poin kamu naik satu level (Explorer → Tracker → Local Guide).",
        "Bagaimana cara mendapatkan badge?" to
            "Badge terbuka otomatis dari aktivitas check-in, misalnya check-in pertama (Explorer) atau check-in di atas jam 8 malam (Night Owl). Ketuk badge di Profil untuk melihat syaratnya.",
        "Apa itu Ranking?" to
            "Ranking menampilkan kontributor dan tempat dengan check-in terbanyak minggu ini."
    )),
    FaqSection("Untuk Pemilik Bisnis (Portal Data)", "Untuk pemilik\nBisnis", Icons.Filled.BarChart, Violet, listOf(
        "Bagaimana cara mendaftarkan tempat usaha?" to
            "Buka Profil > My Shop > Tambahkan Toko Baru. Isi data tempat dalam 2 langkah, lalu tekan Daftarkan Sekarang.",
        "Kapan tempat saya tampil di Where2Go?" to
            "Setelah admin menyetujui pendaftaran. Statusnya bisa dilihat di Dashboard: Pending, Aktif, atau Perlu perbaikan.",
        "Apa saja yang ada di Statistik Kunjungan?" to
            "Jumlah check-in, rata-rata rating, tag yang paling sering diberikan pengunjung, grafik kunjungan 7 hari dan 4 minggu terakhir, serta peringkat tempatmu.",
        "Apa itu Tag Komunitas?" to
            "Halaman yang merangkum komentar terbaru pengunjung dan kenyamanan yang jarang mereka tandai, sebagai bahan perbaikan tempatmu."
    )),
    FaqSection("Akun, Keamanan, & Teknis", "Akun, Keamanan\n& Privasi", Icons.Filled.Shield, Vermilion, listOf(
        "Bagaimana cara mengganti password atau nomor HP?" to
            "Buka Profil > Setting > Edit Profile. Isi password baru (minimal 6 karakter) atau nomor HP, lalu tekan Simpan.",
        "Apa yang terjadi kalau saya menekan Clear History?" to
            "Riwayat check-in disembunyikan dari halaman Profil di perangkat ini. Poin, level, dan badge tetap aman.",
        "Apa fungsi Clear Cache?" to
            "Menghapus file sementara seperti gambar dan peta yang tersimpan, untuk mengosongkan ruang penyimpanan. Data akunmu tidak terhapus.",
        "Siapa yang bisa melihat check-in saya?" to
            "Komentar, foto ulasan, dan nama pengguna pada check-in bisa dilihat pengguna lain dan pemilik tempat tersebut. Email dan nomor HP kamu tidak ditampilkan."
    ))
)

@Composable
private fun HelpPage(onBack: () -> Unit, onFeedback: () -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableIntStateOf(-1) }
    var openSection by remember { mutableIntStateOf(-1) }
    var openQuestion by remember { mutableStateOf<String?>(null) }

    val q = query.trim().lowercase()
    val sections = FAQ.mapIndexedNotNull { index, s ->
        if (category != -1 && category != index) return@mapIndexedNotNull null
        val items = if (q.isBlank()) s.items else s.items.filter { (a, b) -> a.lowercase().contains(q) || b.lowercase().contains(q) }
        if (items.isEmpty()) null else Triple(index, s, items)
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackHeader("Help", onBack) }
            item {
                OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    placeholder = { Text("Cari pertanyaan…") }, singleLine = true, shape = RoundedCornerShape(50),
                    leadingIcon = { Icon(Icons.Filled.Search, null) })
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HelpCategory("Semua", Icons.Filled.Search, Vermilion, category == -1) { category = -1 }
                    FAQ.forEachIndexed { i, s -> HelpCategory(s.short, s.icon, s.color, category == i) { category = i } }
                }
            }
            if (sections.isEmpty()) {
                item {
                    MascotMessage(R.drawable.maskot_bingung, "Pertanyaan tidak ditemukan",
                        "Coba kata kunci lain, atau hubungi kami di bawah.", Modifier.padding(horizontal = 20.dp), size = 130)
                }
            }
            sections.forEach { (index, section, items) ->
                item(key = "section$index") {
                    val expanded = openSection == index || q.isNotBlank()
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, CardStroke),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        Column {
                            Row(Modifier.fillMaxWidth().clickable { openSection = if (openSection == index) -1 else index }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(30.dp).clip(CircleShape).background(section.color), contentAlignment = Alignment.Center) {
                                    Icon(section.icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(section.title, color = section.color, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                            }
                            if (expanded) {
                                items.forEach { (question, answer) ->
                                    HorizontalDivider(color = CardStroke)
                                    val open = openQuestion == question
                                    Column(Modifier.fillMaxWidth().clickable { openQuestion = if (open) null else question }.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(question, fontSize = 12.sp, fontWeight = if (open) FontWeight.Bold else FontWeight.Normal,
                                                color = if (open) Violet else Color.Unspecified, modifier = Modifier.weight(1f))
                                            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, Modifier.size(18.dp))
                                        }
                                        if (open) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(answer, fontSize = 12.sp, color = InkSoft)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp)) {
                    Box(Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(Violet, Color(0xFFC86DD7), Vermilion)))) {
                        Row(Modifier.padding(start = 96.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Masih butuh bantuan?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("Tim support kami siap membantu kamu.", color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
                            }
                            Surface(onClick = onFeedback, shape = RoundedCornerShape(50), color = Color.White) {
                                Text("Hubungi Kami", color = Vermilion, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }
                    Image(painterResource(R.drawable.maskot_menunjuk), null, Modifier.size(width = 90.dp, height = 100.dp).align(Alignment.BottomStart),
                        contentScale = ContentScale.Fit)
                }
            }
        }
    }
}

@Composable
private fun HelpCategory(label: String, icon: ImageVector, color: Color, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp),
        color = if (selected) color.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, color)) {
        Column(Modifier.width(78.dp).padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, color = color, fontSize = 9.sp, lineHeight = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
