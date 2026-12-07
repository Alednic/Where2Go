package org.umn.where2go.ui.screen

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.umn.where2go.ui.theme.Vermilion
import org.umn.where2go.ui.theme.themed
import org.umn.where2go.ui.theme.LocalDarkTheme
import org.umn.where2go.ui.theme.Violet
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/* ---------- Warna khusus halaman profil (mengikuti Figma) ---------- */
internal val FieldBg @Composable get() = themed(Color(0xFFEFEFFD), Color(0xFF2F2620))
internal val CardStroke @Composable get() = themed(Color(0xFFEDE7E4), Color(0xFF3A2E29))
internal val PartnerGradient = Brush.linearGradient(listOf(Color(0xFFF0603A), Color(0xFFB66BC9), Color(0xFF8B7CF6)))
internal val InkSoft @Composable get() = themed(Color(0xFF6B6B6B), Color(0xFFBDB0AA))

/* ---------- Level & XP: 10 poin per check-in, 100 poin per level ---------- */
internal const val POINTS_PER_LEVEL = 100

internal fun levelOf(points: Int) = points / POINTS_PER_LEVEL + 1
internal fun levelTitle(level: Int) = when {
    level <= 2 -> "Explorer"
    level <= 5 -> "Tracker"
    else -> "Local Guide"
}

/* ---------- Tanggal dari Supabase (ISO, UTC) ---------- */
private val isoParser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
private val indo = Locale("id", "ID")

internal fun parseIso(value: String): Date? = runCatching { isoParser.parse(value.take(19)) }.getOrNull()

internal fun joinedLabel(createdAt: String): String =
    parseIso(createdAt)?.let { "bergabung " + SimpleDateFormat("MMM yyyy", indo).format(it) }.orEmpty()

/** "Hari ini · 09.12", "Kemarin · 18.30", "Senin · 07.45", atau "12 Nov · 10.00". */
internal fun friendlyTime(createdAt: String): String {
    val date = parseIso(createdAt) ?: return ""
    val time = SimpleDateFormat("HH.mm", indo).format(date)
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { this.time = date }
    val days = ((startOfDay(now) - startOfDay(then)) / 86_400_000L).toInt()
    val day = when {
        days == 0 -> "Hari ini"
        days == 1 -> "Kemarin"
        days in 2..6 -> SimpleDateFormat("EEEE", indo).format(date)
        else -> SimpleDateFormat("d MMM", indo).format(date)
    }
    return "$day · $time"
}

internal fun startOfDay(c: Calendar): Long = (c.clone() as Calendar).apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

internal fun vibeLabel(vibe: String) = when (vibe.uppercase()) {
    "QUIET" -> "Tenang"; "LIVELY" -> "Ramai"; "STUDY" -> "Fokus"; else -> vibe
}

@Composable
internal fun vibeColors(vibe: String): Pair<Color, Color> = when (vibe.uppercase()) {
    "QUIET" -> themed(Color(0xFFE3F6F1), Color(0xFF173430)) to Color(0xFF0F9D8A)
    "LIVELY" -> themed(Color(0xFFFFF1D6), Color(0xFF3A2F17)) to Color(0xFFD08700)
    "STUDY" -> themed(Color(0xFFEDEBFF), Color(0xFF2B2D55)) to themed(Violet, Color(0xFFB9B2FF))
    else -> themed(Color(0xFFF1F1F1), Color(0xFF2C231F)) to InkSoft
}

/* ---------- Komponen bersama ---------- */

@Composable
internal fun BackHeader(title: String, onBack: () -> Unit, subtitle: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Kembali") }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            subtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = InkSoft) }
        }
        trailing()
    }
}

@Composable
internal fun Avatar(model: Any?, size: Int, modifier: Modifier = Modifier, ring: Color? = null) {
    val base = modifier.size(size.dp).clip(CircleShape)
        .let { if (ring != null) it.border(3.dp, ring, CircleShape) else it }
    if (model != null && model.toString().isNotBlank()) {
        AsyncImage(model = model, contentDescription = "Foto profil", modifier = base, contentScale = ContentScale.Crop)
    } else {
        Box(base.background(themed(Color(0xFFFFD9CC), Color(0xFF3D241A))), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Person, null, Modifier.size((size * 0.6f).dp), tint = Vermilion)
        }
    }
}

/** Kolom isian gaya Figma: label tebal di atas, kotak lavender tanpa garis. */
@Composable
internal fun SoftField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        TextField(
            value = value, onValueChange = onValueChange, enabled = enabled,
            placeholder = { Text(placeholder, color = themed(Color(0xFFA9A6B8), Color(0xFF8E8A9E))) },
            singleLine = singleLine, minLines = minLines,
            leadingIcon = leading, trailingIcon = trailing,
            visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
            shape = RoundedCornerShape(12.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = FieldBg, unfocusedContainerColor = FieldBg, disabledContainerColor = FieldBg,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent, disabledTextColor = InkSoft
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun PrimaryPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Vermilion),
        modifier = modifier.fillMaxWidth().height(50.dp)) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun WhiteCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp, border = androidx.compose.foundation.BorderStroke(1.dp, CardStroke)) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
internal fun SmallChip(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** Maskot + judul + teks, dipakai untuk kondisi kosong/sukses. */
@Composable
internal fun MascotMessage(@DrawableRes mascot: Int, title: String, body: String, modifier: Modifier = Modifier, size: Int = 150) {
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(mascot), null, Modifier.size(size.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodySmall, color = InkSoft, textAlign = TextAlign.Center)
    }
}

/**
 * Indikator status sinkron (syarat offline-first): Tersinkron / Menyinkronkan / Menunggu / Offline / Gagal.
 * Data lokal selalu bisa dipakai; indikator ini memberi tahu apakah perubahan sudah sampai ke server.
 */
@Composable
internal fun SyncStatusChip(status: org.umn.where2go.data.sync.SyncStatus, modifier: Modifier = Modifier) {
    val (icon, text, color) = when (status) {
        is org.umn.where2go.data.sync.SyncStatus.Offline -> Triple(androidx.compose.material.icons.Icons.Filled.CloudOff,
            if (status.pending > 0) "Offline · ${status.pending} menunggu" else "Offline", Color(0xFF6B6B6B))
        org.umn.where2go.data.sync.SyncStatus.Syncing -> Triple(androidx.compose.material.icons.Icons.Filled.Sync,
            "Menyinkronkan…", Violet)
        is org.umn.where2go.data.sync.SyncStatus.Pending -> Triple(androidx.compose.material.icons.Icons.Filled.CloudUpload,
            "${status.count} menunggu sinkron", Color(0xFFD97706))
        is org.umn.where2go.data.sync.SyncStatus.Failed -> Triple(androidx.compose.material.icons.Icons.Filled.ErrorOutline,
            "${status.count} gagal sinkron", Color(0xFFD92D20))
        org.umn.where2go.data.sync.SyncStatus.Synced -> Triple(androidx.compose.material.icons.Icons.Filled.CloudDone,
            "Tersinkron", Color(0xFF16A34A))
    }
    Surface(modifier, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.12f)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}