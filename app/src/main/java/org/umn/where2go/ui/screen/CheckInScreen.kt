@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package org.umn.where2go.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.EmojiObjects
import androidx.compose.material.icons.filled.LocalActivity
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import org.umn.where2go.data.Place
import org.umn.where2go.ui.components.PhotoBox
import org.umn.where2go.ui.components.color
import org.umn.where2go.ui.theme.*
import org.umn.where2go.viewmodel.CheckInOptions
import org.umn.where2go.viewmodel.CheckInViewModel

@Composable
fun CheckInScreen(
    placeId: Int, places: List<Place>, onBack: () -> Unit, onDone: () -> Unit,
    vm: CheckInViewModel = viewModel()
) {
    val context = LocalContext.current
    val place = remember(placeId, places) { places.find { it.id == placeId } }
    LaunchedEffect(place) { place?.let(vm::prefill) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = { CheckInHeader(onBack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = { place?.let { vm.submit(context, it.id.toLong()) } },
                    enabled = place != null && !vm.isSubmitting,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(16.dp).height(56.dp)
                ) {
                    if (vm.isSubmitting) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text("Kirim Check-in", fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (place != null) PlaceSummaryCard(place) else Text("Tempat tidak ditemukan atau data belum selesai dimuat.")

            ChoiceGroup(Icons.Filled.EmojiObjects, "VIBE", CheckInOptions.vibes, setOfNotNull(vm.vibe), vm::selectVibe,
                ChipTeal, ChipTealBg, vm.vibeError)
            ChoiceGroup(Icons.Filled.Weekend, "KENYAMANAN", CheckInOptions.comforts, vm.comforts,
                vm::toggleComfort, ChipTeal, ChipTealBg, vm.comfortError)
            ChoiceGroup(Icons.Filled.LocalActivity, "AKTIVITAS", CheckInOptions.activities, vm.activities,
                vm::toggleActivity, ChipSky, ChipSkyBg, vm.activityError)
            ChoiceGroup(Icons.Filled.Payments, "HARGA", CheckInOptions.prices, setOfNotNull(vm.price),
                vm::selectPrice, ChipAmber, ChipPriceSelBg, vm.priceError)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("NILAI TEMPAT (OPSIONAL)", fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    (1..5).forEach { value ->
                        IconButton(onClick = { vm.selectPlaceRating(value) }) {
                            Icon(
                                if ((vm.placeRating ?: 0) >= value) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = "Nilai $value dari 5",
                                tint = ChipAmber,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(vm.placeRating?.let { "$it/5" } ?: "Pilih nilai", style = MaterialTheme.typography.labelMedium)
                }
            }

            vm.errorMessage?.let { message ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // ---- Komentar (opsional) ----
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.ChatBubbleOutline, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("KOMENTAR", fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleSmall)
                }
                OutlinedTextField(
                    value = vm.comment, onValueChange = vm::onComment,
                    placeholder = { Text("Tuliskan saran atau kesanmu") },
                    supportingText = { Text("${vm.comment.length}/${CheckInOptions.MAX_COMMENT}") },
                    minLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Default),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ChartBar, unfocusedContainerColor = ChartBar,
                        focusedTextColor = TitleInk, unfocusedTextColor = TitleInk,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ---- Foto ulasan (opsional, +10 poin) ----
            ReviewPhotoPicker(vm.photoUri, onPick = vm::setPhoto)

            // ---- Ringkasan poin: makin lengkap ulasannya, makin banyak poinnya ----
            PointsBreakdown(
                hasComment = vm.comment.trim().length >= CheckInOptions.MIN_COMMENT_FOR_BONUS,
                hasPhoto = vm.photoUri != null,
                total = vm.pointsPreview
            )
        }
    }

    var showRating by remember { androidx.compose.runtime.mutableStateOf(false) }
    if (vm.showSuccess) {
        AlertDialog(
            onDismissRequest = {},
            icon = {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(org.umn.where2go.R.drawable.maskot_senang), null,
                    Modifier.size(90.dp)
                )
            },
            title = { Text(if (vm.savedOffline) "Check-in tersimpan di HP" else "Check-in berhasil!") },
            text = {
                Text(
                    (if (vm.savedOffline)
                        "Kamu sedang offline. Check-in akan terkirim otomatis begitu internet tersambung lagi, dan kamu akan dapat notifikasi. Perkiraan poin: ${vm.pointsEarned}."
                    else "Kamu mendapat ${vm.pointsEarned} poin Where2Go.") +
                        if (vm.pointsEarned < 25) "\nTambahkan komentar dan foto di check-in berikutnya untuk poin maksimal 25." else "\nPoin maksimal, terima kasih sudah berbagi lengkap!"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.dismissSuccess()
                    if (vm.askAppRating) showRating = true else onDone()
                }) { Text("OK") }
            }
        )
    }
    if (showRating) {
        AppRatingDialog(onClose = { showRating = false; vm.dismissAppRating(); onDone() })
    }
}

@Composable
private fun ReviewPhotoPicker(uri: android.net.Uri?, onPick: (android.net.Uri?) -> Unit) {
    val context = LocalContext.current
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { if (it != null) onPick(it) }
    // Kamera (fitur native): foto disimpan ke file sementara lewat FileProvider.
    var cameraUri by remember { androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.TakePicture()
    ) { saved -> if (saved) cameraUri?.let(onPick) }
    fun openCamera() {
        val dir = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
        val file = java.io.File(dir, "ulasan_${System.currentTimeMillis()}.jpg")
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraUri = uri
        try { camera.launch(uri) } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, "Aplikasi kamera tidak ditemukan.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.PhotoCamera, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text("FOTO", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
            Text("+10 poin", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium)
        }
        Surface(
            onClick = { picker.launch("image/*") }, shape = RoundedCornerShape(16.dp), color = ChartBar,
            modifier = Modifier.fillMaxWidth().height(if (uri != null) 190.dp else 96.dp)
        ) {
            if (uri != null) {
                Box {
                    coil3.compose.AsyncImage(uri, "Foto ulasan", Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    Surface(onClick = { onPick(null) }, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, "Hapus foto", tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Filled.AddAPhoto, null, tint = SubtleGray)
                    Text("Tambah foto suasana atau makanan", style = MaterialTheme.typography.labelLarge, color = SubtleGray)
                    Text("JPG/PNG, maks. 5 MB", style = MaterialTheme.typography.labelSmall, color = SubtleGray)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { openCamera() }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Kamera")
            }
            OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.AddAPhoto, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Galeri")
            }
        }
    }
}

@Composable
private fun PointsBreakdown(hasComment: Boolean, hasPhoto: Boolean, total: Int) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Poin check-in ini", fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("$total / 25", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium)
            }
            PointRow("Pilih vibe & tag", "+10", true)
            PointRow("Komentar (min. ${CheckInOptions.MIN_COMMENT_FOR_BONUS} huruf)", "+5", hasComment)
            PointRow("Foto", "+10", hasPhoto)
        }
    }
}

@Composable
private fun PointRow(label: String, value: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
            tint = if (done) MaterialTheme.colorScheme.primary else SubtleGray, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.Bold, color = if (done) MaterialTheme.colorScheme.primary else SubtleGray)
    }
}

@Composable
private fun CheckInHeader(onBack: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary)
            .statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack, "Kembali",
                    tint = Color.White, modifier = Modifier.size(28.dp)
                )
            }
            Text("Check-in", color = Color.White, style = MaterialTheme.typography.displayMedium)
        }
        Spacer(Modifier.height(4.dp))
        Text("Bagikan vibe tempat ke komunitas", color = Color.White,
            style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PlaceSummaryCard(place: Place) {
    Surface(color = ChartBar, shape = RoundedCornerShape(20.dp), shadowElevation = 6.dp) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PhotoBox(
                imageRes = place.imageRes,
                modifier = Modifier.size(60.dp),
                fallback = place.vibe.color(),
                shape = RoundedCornerShape(14.dp),
                imageUrl = place.imageUrl
            )
            Column {
                Text(place.name, color = TitleInk, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
                Text(place.address, color = SubtleGray, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Grup pilihan menggunakan ikon Material, chip responsif, dan pesan validasi. */
@Composable
private fun ChoiceGroup(
    icon: ImageVector, title: String, options: List<String>, selected: Set<String>,
    onToggle: (String) -> Unit, accent: Color, selectedBg: Color, errorText: String?
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
            Text(" *", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                ChoiceChip(option, option in selected, accent, selectedBg) { onToggle(option) }
            }
        }
        if (errorText != null) {
            Text(errorText, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String, selected: Boolean, accent: Color, selectedBg: Color, onClick: () -> Unit
) {
    Surface(
        onClick = onClick, shape = CircleShape,
        color = if (selected) selectedBg else ChipIdleBg,
        border = BorderStroke(1.dp, if (selected) accent else ChipIdleBorder)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else InkDark)
            if (selected) Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = accent)
        }
    }
}

