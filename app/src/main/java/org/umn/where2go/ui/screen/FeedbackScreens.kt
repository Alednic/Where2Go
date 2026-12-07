package org.umn.where2go.ui.screen

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.umn.where2go.R
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.Where2GoBackend.Feedback
import org.umn.where2go.ui.theme.Vermilion
import org.umn.where2go.ui.theme.Violet
import org.umn.where2go.ui.theme.themed

private data class FeedbackType(val code: String, val label: String, val icon: ImageVector, val hint: String)

private val FEEDBACK_TYPES = listOf(
    FeedbackType("BUG", "Ada error", Icons.Filled.BugReport, "Ceritakan apa yang terjadi dan di halaman mana."),
    FeedbackType("IDEA", "Ide fitur", Icons.Filled.Lightbulb, "Fitur apa yang kamu ingin ada di Where2Go?"),
    FeedbackType("PLACE_DATA", "Info tempat salah", Icons.Filled.WrongLocation, "Tempat mana dan info apa yang salah?"),
    FeedbackType("OTHER", "Lainnya", Icons.Filled.ChatBubble, "Tulis masukanmu.")
)

internal fun feedbackStatusLabel(status: String) = when (status) {
    "IN_PROGRESS" -> "Diproses"; "DONE" -> "Selesai"; else -> "Baru"
}

@Composable
private fun StatusPill(status: String) = when (status) {
    "DONE" -> SmallChip("Selesai", themed(Color(0xFFDCFCE7), Color(0xFF173A2A)), Color(0xFF16A34A))
    "IN_PROGRESS" -> SmallChip("Diproses", themed(Color(0xFFEFEDFF), Color(0xFF2A2645)), Violet)
    else -> SmallChip("Baru", themed(Color(0xFFFEF3C7), Color(0xFF3D3512)), Color(0xFFD97706))
}

@Composable
private fun StarRow(value: Int?, onChange: (Int) -> Unit, size: Int = 36) {
    Row(horizontalArrangement = Arrangement.Center) {
        (1..5).forEach { i ->
            IconButton(onClick = { onChange(i) }, modifier = Modifier.size((size + 8).dp)) {
                Icon(if ((value ?: 0) >= i) Icons.Filled.Star else Icons.Filled.StarBorder, "Nilai $i dari 5",
                    tint = Color(0xFFE5B112), modifier = Modifier.size(size.dp))
            }
        }
    }
}

/* ============================== AJAKAN MENILAI APLIKASI ============================== */

/** Muncul sekali setelah check-in ke-3. Rating 1–3 langsung mengajak menulis alasan. */
@Composable
internal fun AppRatingDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val feedbackVm: org.umn.where2go.viewmodel.FeedbackViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var rating by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Image(painterResource(R.drawable.maskot_bingung), null, Modifier.size(90.dp)) },
        title = { Text("Gimana Where2Go sejauh ini?", textAlign = TextAlign.Center) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Penilaianmu langsung dibaca tim developer.", fontSize = 13.sp, textAlign = TextAlign.Center)
                StarRow(rating, { rating = it })
                if (rating != null) {
                    OutlinedTextField(note, { note = it.take(300) }, modifier = Modifier.fillMaxWidth(), minLines = 2,
                        placeholder = { Text(if ((rating ?: 0) <= 3) "Apa yang perlu kami perbaiki?" else "Apa yang paling kamu suka? (opsional)") })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = rating != null && !busy, onClick = {
                scope.launch {
                    busy = true
                    try {
                        withContext(Dispatchers.IO) { feedbackVm.submitFeedback("RATING", rating, note, null) }
                        Toast.makeText(context, "Terima kasih atas penilaianmu!", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message ?: "Penilaian gagal dikirim.", Toast.LENGTH_LONG).show()
                    }
                    busy = false
                    onClose()
                }
            }) { Text(if (busy) "Mengirim…" else "Kirim") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Nanti saja") } }
    )
}

/* ============================== LAPOR INFO TEMPAT ============================== */

private val PLACE_ISSUES = listOf("Jam buka salah", "Lokasi di peta salah", "Tempat sudah tutup", "Harga berubah", "Foto tidak sesuai", "Lainnya")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportPlaceDialog(placeId: Int, placeName: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val feedbackVm: org.umn.where2go.viewmodel.FeedbackViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var issue by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Laporkan info $placeName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Apa yang tidak sesuai?", fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PLACE_ISSUES.forEach { SelectPill(it, issue == it) { issue = it } }
                }
                OutlinedTextField(detail, { detail = it.take(300) }, modifier = Modifier.fillMaxWidth(), minLines = 2,
                    placeholder = { Text("Info yang benar (opsional), misal: buka 08.00–22.00") })
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = issue != null && !busy, onClick = {
                scope.launch {
                    busy = true; error = null
                    try {
                        withContext(Dispatchers.IO) {
                            feedbackVm.submitFeedback("PLACE_DATA", null,
                                listOf(issue.orEmpty(), detail.trim()).filter { it.isNotBlank() }.joinToString(": "), null, placeId)
                        }
                        Toast.makeText(context, "Laporan terkirim. Admin akan mengecek datanya.", Toast.LENGTH_SHORT).show()
                        onClose()
                    } catch (e: Exception) { error = e.message }
                    busy = false
                }
            }) { Text(if (busy) "Mengirim…" else "Kirim Laporan") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Batal") } }
    )
}

/* ============================== KIRIM MASUKAN ============================== */

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedbackPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val feedbackVm: org.umn.where2go.viewmodel.FeedbackViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(FEEDBACK_TYPES[1]) }
    var rating by remember { mutableStateOf<Int?>(null) }
    var message by remember { mutableStateOf("") }
    var shot by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    var mine by remember { mutableStateOf<List<Feedback>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) shot = it }
    LaunchedEffect(reload) {
        mine = withContext(Dispatchers.IO) { runCatching { feedbackVm.feedbackList() }.getOrDefault(emptyList()) }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Kirim Masukan", onBack, subtitle = "Langsung dibaca tim developer Where2Go")
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (sent) {
                    MascotMessage(R.drawable.maskot_sukses, "Masukan terkirim!",
                        "Terima kasih. Kamu bisa melihat status dan balasan developer di bawah.", size = 150)
                    PrimaryPill("Kirim masukan lain", onClick = { sent = false; message = ""; shot = null; rating = null })
                } else {
                    Text("Jenis masukan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FEEDBACK_TYPES.forEach { t ->
                            Surface(onClick = { type = t }, shape = RoundedCornerShape(14.dp),
                                color = if (t == type) Vermilion.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(if (t == type) 2.dp else 1.dp, if (t == type) Vermilion else CardStroke)) {
                                Column(Modifier.width(92.dp).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(t.icon, null, tint = if (t == type) Vermilion else InkSoft)
                                    Text(t.label, fontSize = 12.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Text("Nilai aplikasi (opsional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    StarRow(rating, { rating = it }, size = 30)
                    SoftField("Pesan", message, { message = it.take(1000) }, placeholder = type.hint, singleLine = false, minLines = 4)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Screenshot (opsional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (shot != null) {
                            Box {
                                AsyncImage(shot, "Screenshot", Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop)
                                TextButton(onClick = { shot = null }, modifier = Modifier.align(Alignment.TopEnd)) { Text("Hapus") }
                            }
                        } else OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.AddPhotoAlternate, null); Spacer(Modifier.width(6.dp)); Text("Lampirkan screenshot")
                        }
                    }
                    Text("Info perangkat (tipe HP, versi Android, versi aplikasi) ikut terkirim untuk membantu developer.",
                        fontSize = 11.sp, color = InkSoft)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    PrimaryPill(if (busy) "Mengirim…" else "Kirim Masukan", enabled = !busy, onClick = {
                        if (message.trim().length < 5 && rating == null) { error = "Tulis pesan minimal 5 huruf atau beri nilai."; return@PrimaryPill }
                        scope.launch {
                            busy = true; error = null
                            try {
                                withContext(Dispatchers.IO) { feedbackVm.submitFeedback(type.code, rating, message, shot) }
                                sent = true; reload++
                            } catch (e: Exception) { error = e.message ?: "Masukan gagal dikirim." }
                            busy = false
                        }
                    })
                }

                if (mine.isNotEmpty()) {
                    HorizontalDivider(color = CardStroke)
                    Text("Masukan saya", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    mine.forEach { f -> FeedbackCard(f, showDevice = false) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FeedbackCard(f: Feedback, showDevice: Boolean, onRespond: (() -> Unit)? = null) {
    val type = FEEDBACK_TYPES.firstOrNull { it.code == f.category }
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(type?.icon ?: Icons.Filled.Star, null, tint = Violet, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(type?.label ?: "Penilaian aplikasi", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            StatusPill(f.status)
        }
        Text(friendlyTime(f.createdAt), fontSize = 11.sp, color = InkSoft)
        f.rating?.let { Text("★".repeat(it) + "☆".repeat(5 - it), color = Color(0xFFE5B112)) }
        f.placeName?.let { Text("Tempat: $it", fontSize = 12.sp, color = Vermilion, fontWeight = FontWeight.SemiBold) }
        if (f.message.isNotBlank()) Text(f.message, fontSize = 13.sp)
        f.screenshotUrl?.let {
            Spacer(Modifier.height(6.dp))
            AsyncImage(it, "Screenshot", Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
        }
        if (showDevice) Text("${f.deviceInfo} · v${f.appVersion}", fontSize = 10.sp, color = InkSoft)
        f.reply?.let {
            Spacer(Modifier.height(6.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = themed(Color(0xFFF0EFFD), Color(0xFF2A2740))) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    Text("Balasan developer", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Violet)
                    Text(it, fontSize = 13.sp)
                }
            }
        }
        if (onRespond != null) {
            TextButton(onClick = onRespond) { Icon(Icons.Filled.Reply, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Balas / ubah status") }
        }
    }
}

/* ============================== KOTAK MASUKAN ADMIN ============================== */

@Composable
internal fun AdminFeedbackPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val feedbackVm: org.umn.where2go.viewmodel.FeedbackViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Feedback>?>(null) }
    var summary by remember { mutableStateOf<Where2GoBackend.FeedbackSummary?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("ALL") }
    var reload by remember { mutableIntStateOf(0) }
    var responding by remember { mutableStateOf<Feedback?>(null) }

    LaunchedEffect(reload) {
        withContext(Dispatchers.IO) {
            runCatching { feedbackVm.feedbackList() }.onSuccess { items = it; error = null }
                .onFailure { error = it.message; items = items ?: emptyList() }
            summary = runCatching { feedbackVm.feedbackSummary() }.getOrNull()
        }
    }
    val shown = items.orEmpty().filter { filter == "ALL" || (filter == "NEW" && it.status == "NEW") || it.category == filter }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BackHeader("Kotak Masukan", onBack, subtitle = "Feedback pengguna untuk developer")
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                summary?.let { s ->
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SummaryTile(s.avgRating?.let { "%.1f★".format(it) } ?: "–", "Rating app (${s.ratingCount})", Modifier.weight(1f))
                            SummaryTile("${s.newCount}", "Belum dibaca", Modifier.weight(1f))
                            SummaryTile("${s.total}", "Total masukan", Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SummaryTile("${s.bugs}", "Laporan error", Modifier.weight(1f))
                            SummaryTile("${s.ideas}", "Ide fitur", Modifier.weight(1f))
                            SummaryTile("${s.placeReports}", "Info tempat", Modifier.weight(1f))
                        }
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ALL" to "Semua", "NEW" to "Baru", "BUG" to "Error", "IDEA" to "Ide", "PLACE_DATA" to "Info tempat", "RATING" to "Rating")
                            .forEach { (code, label) -> SelectPill(label, filter == code) { filter = code } }
                    }
                }
                error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) } }
                when {
                    items == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Vermilion) }
                    shown.isEmpty() -> item { MascotMessage(R.drawable.maskot_senang, "Belum ada masukan", "Masukan pengguna akan muncul di sini.", size = 130) }
                    else -> items(shown, key = { it.id }) { f -> FeedbackCard(f, showDevice = true, onRespond = { responding = f }) }
                }
            }
        }
    }

    responding?.let { f ->
        var status by remember(f.id) { mutableStateOf(if (f.status == "NEW") "IN_PROGRESS" else f.status) }
        var reply by remember(f.id) { mutableStateOf(f.reply.orEmpty()) }
        var busy by remember(f.id) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { responding = null },
            title = { Text("Tanggapi masukan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("NEW", "IN_PROGRESS", "DONE").forEach { s -> SelectPill(feedbackStatusLabel(s), status == s) { status = s } }
                    }
                    OutlinedTextField(reply, { reply = it.take(500) }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                        placeholder = { Text("Balasan untuk pengguna (opsional)") })
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        try {
                            withContext(Dispatchers.IO) { feedbackVm.respondFeedback(f.id, status, reply) }
                            responding = null; reload++
                        } catch (e: Exception) { Toast.makeText(context, e.message, Toast.LENGTH_LONG).show() }
                        busy = false
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { responding = null }) { Text("Batal") } })
    }
}

@Composable
private fun SummaryTile(value: String, label: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp,
        border = BorderStroke(1.dp, CardStroke)) {
        Column(Modifier.padding(12.dp)) {
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1)
            Text(label, fontSize = 11.sp, color = InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
