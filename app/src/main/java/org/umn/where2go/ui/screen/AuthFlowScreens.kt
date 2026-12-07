package org.umn.where2go.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.umn.where2go.R
import org.umn.where2go.data.DeviceLocationProvider
import org.umn.where2go.data.Validators
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.ui.theme.Vermilion
import org.umn.where2go.ui.theme.Violet
import org.umn.where2go.viewmodel.AuthViewModel
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/* =============================== Komponen kecil =============================== */

@Composable
private fun BigTitle(title: String, subtitle: String, center: Boolean = false) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, textAlign = if (center) TextAlign.Center else TextAlign.Start)
        Text(subtitle, fontSize = 12.sp, color = InkSoft, textAlign = if (center) TextAlign.Center else TextAlign.Start)
    }
}

@Composable
private fun BackArrow(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) { Icon(Icons.Filled.ArrowBack, "Kembali") }
}

@Composable
private fun FieldError(text: String?) {
    if (text != null) Text(text, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit, imeAction: ImeAction = ImeAction.Done,
                          onDone: () -> Unit = {}) {
    var show by remember { mutableStateOf(false) }
    SoftField(label, value, onChange,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        trailing = {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, "Tampilkan password", tint = Violet.copy(alpha = 0.6f))
            }
        })
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit, color: Color = Vermilion) {
    Text(text, color = color, fontSize = 12.sp, textDecoration = TextDecoration.Underline,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp))
}

/** Ikon ungu besar ala Figma untuk onboarding & izin lokasi. */
@Composable
private fun HeroIcon(icon: ImageVector, size: Int = 110) {
    Icon(icon, null, tint = Violet, modifier = Modifier.size(size.dp))
}

/* =============================== ONBOARDING =============================== */

private data class Slide(val icon: ImageVector, val title: String, val body: String)

private val SLIDES = listOf(
    Slide(Icons.Filled.TravelExplore, "Discover by Vibe",
        "Temukan tempat nongkrong, nugas, atau makan berdasarkan suasana yang kamu mau"),
    Slide(Icons.Filled.ShareLocation, "Tag & Share",
        "Bantu komunitas dengan menilai vibe, keramaian, dan aktivitas yang cocok di setiap tempat"),
    Slide(Icons.Filled.WorkspacePremium, "Level Up Together!",
        "Kumpulkan XP, unlock badge, dan masuk papan leaderboard komunitas Where2Go!")
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page > 0) { page-- }
    val slide = SLIDES[page]
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            HeroIcon(slide.icon)
            Spacer(Modifier.height(16.dp))
            Text(slide.title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(slide.body, fontSize = 13.sp, color = InkSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SLIDES.indices.forEach { i ->
                    Box(Modifier.height(6.dp).width(if (i == page) 28.dp else 6.dp).clip(CircleShape)
                        .background(if (i == page) MaterialTheme.colorScheme.onBackground else Color.Gray))
                }
            }
            Spacer(Modifier.height(20.dp))
            PrimaryPill(if (page == SLIDES.lastIndex) "Mulai Sekarang" else "Lanjut",
                onClick = { if (page < SLIDES.lastIndex) page++ else onDone() })
            Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
                if (page < SLIDES.lastIndex) TextButton(onClick = onDone) { Text("Lewati", color = MaterialTheme.colorScheme.onBackground) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/* =============================== SIGN IN / SIGN UP =============================== */

@Composable
fun SignInScreen(vm: AuthViewModel, onAuthenticated: () -> Unit, onSignUp: () -> Unit, onForgot: () -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    LaunchedEffect(Unit) { vm.setMode(register = false) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(90.dp))
            BigTitle("Sign In", "Masuk untuk mulai eksplorasi")
            Spacer(Modifier.height(6.dp))
            SoftField("Email", vm.email, vm::onEmail, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
            FieldError(vm.emailError)
            Column {
                PasswordField("Password", vm.password, vm::onPassword, onDone = { vm.submit(context, onAuthenticated) })
                FieldError(vm.passwordError)
                LinkText("Lupa Password?", onForgot, color = InkSoft)
            }
            vm.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            PrimaryPill(if (vm.isLoading) "Memproses…" else "Masuk", enabled = !vm.isLoading,
                onClick = { vm.submit(context, onAuthenticated) })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("Belum punya akun?  ", fontSize = 12.sp)
                LinkText("Daftar Sekarang", onSignUp)
            }
        }
    }
}

@Composable
fun SignUpScreen(vm: AuthViewModel, onAuthenticated: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    LaunchedEffect(Unit) { vm.setMode(register = true) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(8.dp))
            BackArrow(onBack)
            Spacer(Modifier.height(40.dp))
            BigTitle("Sign Up", "Buat akun barumu")
            Spacer(Modifier.height(6.dp))
            SoftField("Email", vm.email, vm::onEmail, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
            FieldError(vm.emailError)
            PasswordField("Password", vm.password, vm::onPassword, onDone = { vm.submit(context, onAuthenticated) })
            FieldError(vm.passwordError)
            vm.errorMessage?.let {
                Text(it, color = if (it.startsWith("Akun dibuat")) Vermilion else MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            PrimaryPill(if (vm.isLoading) "Memproses…" else "Daftar", enabled = !vm.isLoading,
                onClick = { vm.submit(context, onAuthenticated) })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("Sudah punya akun?  ", fontSize = 12.sp)
                LinkText("Masuk Disini", onBack)
            }
        }
    }
}

/* =============================== LUPA & ATUR PASSWORD =============================== */

@Composable
fun ForgotPasswordScreen(initialEmail: String, onBack: () -> Unit) {
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(initialEmail) }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(8.dp))
            BackArrow(onBack)
            Spacer(Modifier.height(60.dp))
            if (!sent) {
                BigTitle("Lupa Password?", "Masukkan email untuk menerima link reset", center = true)
                Spacer(Modifier.height(20.dp))
                SoftField("Email", email, { email = it; error = null },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done))
                FieldError(error)
                PrimaryPill(if (busy) "Mengirim…" else "Kirim", enabled = !busy, onClick = {
                    error = Validators.email(email)
                    if (error == null) scope.launch {
                        busy = true
                        try {
                            withContext(Dispatchers.IO) { accountVm.sendPasswordReset(email) }
                            sent = true
                        } catch (e: Exception) { error = e.message ?: "Email gagal dikirim." }
                        busy = false
                    }
                })
            } else {
                BigTitle("Cek Email Kamu", "Link reset password sudah dikirim ke ${email.trim()}", center = true)
                Text("Buka email itu di HP ini, lalu ketuk linknya. Where2Go akan terbuka di halaman Atur Password.",
                    fontSize = 13.sp, color = InkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                PrimaryPill("Kembali ke Sign In", onClick = onBack)
                TextButton(onClick = { sent = false }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Tidak menerima email? Kirim ulang", color = InkSoft, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Image(painterResource(R.drawable.maskot_bingung), null,
                Modifier.size(180.dp).align(Alignment.End), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
fun ResetPasswordScreen(recoveryToken: String?, linkError: String?, onDone: () -> Unit) {
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(linkError) }
    BackHandler { onDone() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(8.dp))
            BackArrow(onDone)
            Spacer(Modifier.height(30.dp))
            if (done) {
                BigTitle("Password Diperbarui!", "Silakan masuk memakai password barumu", center = true)
                PrimaryPill("Masuk Sekarang", onClick = onDone)
            } else {
                BigTitle("Atur Password", "Satu langkah lagi untuk kembali eksplorasi", center = true)
                PasswordField("Password Baru", password, { password = it; error = null }, imeAction = ImeAction.Next)
                PasswordField("Konfirmasi Password Baru", confirm, { confirm = it; error = null })
                FieldError(error)
                PrimaryPill(if (busy) "Menyimpan…" else "Simpan Password", enabled = !busy && recoveryToken != null, onClick = {
                    error = Validators.password(password) ?: if (password != confirm) "Konfirmasi password tidak sama." else null
                    if (error == null && recoveryToken != null) scope.launch {
                        busy = true
                        try {
                            withContext(Dispatchers.IO) { accountVm.setNewPassword(recoveryToken, password) }
                            done = true
                        } catch (e: Exception) { error = e.message }
                        busy = false
                    }
                })
                if (recoveryToken == null) TextButton(onClick = onDone, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Minta link baru dari halaman Sign In", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Image(painterResource(if (done) R.drawable.maskot_senang else R.drawable.maskot_bingung), null,
                Modifier.size(180.dp).align(Alignment.End), contentScale = ContentScale.Fit)
        }
    }
}

/* =============================== SETUP PROFIL =============================== */

@Composable
fun SetupProfileScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) photo = it }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(80.dp))
            BigTitle("Setup Profil", "Kenalan dulu yuk! Komunitas pengen tahu siapa yang lagi nyari tempat asyik")
            Spacer(Modifier.height(8.dp))
            Box(Modifier.clickable { picker.launch("image/*") }) {
                if (photo != null) Avatar(photo, 110)
                else Box(Modifier.size(110.dp).clip(CircleShape).background(themedSoft()))
                Box(Modifier.align(Alignment.BottomEnd).size(26.dp).clip(CircleShape).background(Violet), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PhotoCamera, "Pilih foto", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            Text("Username", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            SoftField("", username, { username = it.replace(" ", "").take(24); error = null }, placeholder = "username",
                modifier = Modifier.fillMaxWidth(0.7f), trailing = { Icon(Icons.Filled.Edit, null, tint = Violet, modifier = Modifier.size(16.dp)) })
            FieldError(error)
            PrimaryPill(if (busy) "Menyimpan…" else "Lanjut", enabled = !busy, onClick = {
                if (username.length < 3) { error = "Username minimal 3 karakter."; return@PrimaryPill }
                scope.launch {
                    busy = true
                    try {
                        withContext(Dispatchers.IO) {
                            val avatar = photo?.let { accountVm.uploadProfilePhoto(it) }
                            accountVm.saveProfile(username, username, "", avatar)
                        }
                        onDone()
                    } catch (e: Exception) {
                        error = if (e.message.orEmpty().contains("duplicate", true)) "Username sudah dipakai, coba yang lain."
                        else e.message ?: "Profil gagal disimpan."
                    }
                    busy = false
                }
            })
        }
    }
}

@Composable
private fun themedSoft() = org.umn.where2go.ui.theme.themed(Color(0xFFF2EEEC), Color(0xFF2C231F))

/* =============================== IZIN & CARI LOKASI =============================== */

@Composable
fun AllowLocationScreen(onLocationFound: (Double, Double) -> Unit, onContinue: () -> Unit, onManual: () -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    var detecting by remember { mutableStateOf(false) }
    fun continueWithLocation() {
        detecting = true
        DeviceLocationProvider.requestCurrentLocation(context) { location ->
            location?.let { onLocationFound(it.latitude, it.longitude) }
            detecting = false
            onContinue()
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) continueWithLocation() else onManual()
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            HeroIcon(Icons.Filled.PersonPinCircle, 100)
            Spacer(Modifier.height(10.dp))
            Text("Allow Location", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text("Biar kami bisa kasih rekomendasi spot nugas atau hangout yang paling deket dan sesuai vibe-mu sekarang.",
                fontSize = 12.sp, color = InkSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(28.dp))
            if (detecting) {
                CircularProgressIndicator(color = Vermilion)
                Text("Mendeteksi lokasi…", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            } else {
                PrimaryPill("Aktifkan Lokasi", modifier = Modifier.fillMaxWidth(0.8f), onClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (granted) continueWithLocation()
                    else launcher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                })
                LinkText("Atur Lokasi Manual", onManual, color = InkSoft)
            }
        }
    }
}

private data class LocationResult(val name: String, val address: String, val lat: Double, val lon: Double)

private fun searchLocations(query: String): List<LocationResult> {
    val url = URL("https://photon.komoot.io/api/?q=${URLEncoder.encode(query, "UTF-8")}&limit=8")
    val c = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 10_000
        setRequestProperty("User-Agent", "Where2Go/1.0 (Android app)")
    }
    return try {
        val features = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optJSONArray("features") ?: return emptyList()
        (0 until features.length()).mapNotNull { i ->
            val f = features.optJSONObject(i) ?: return@mapNotNull null
            val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
            val p = f.optJSONObject("properties") ?: JSONObject()
            val name = p.optString("name").ifBlank { p.optString("street").ifBlank { p.optString("city", "Lokasi") } }
            val address = listOf("street", "housenumber", "district", "city", "county", "state", "postcode")
                .map { p.optString(it) }.filter { it.isNotBlank() && it != "null" && it != name }.distinct().joinToString(", ")
            LocationResult(name, address, coords.optDouble(1), coords.optDouble(0))
        }
    } finally { c.disconnect() }
}

@Composable
fun LocationSearchScreen(onBack: () -> Unit, onLocationChosen: (Double, Double) -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<LocationResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) DeviceLocationProvider.requestCurrentLocation(context) { loc ->
            if (loc != null) onLocationChosen(loc.latitude, loc.longitude) else message = "Lokasi belum ditemukan. Pastikan GPS aktif."
        } else message = "Izin lokasi ditolak. Cari lokasimu secara manual."
    }
    fun search() {
        if (query.isBlank() || searching) return
        keyboard?.hide(); searching = true; message = null
        scope.launch {
            results = runCatching { withContext(Dispatchers.IO) { searchLocations(query.trim()) } }
                .onFailure { message = "Pencarian gagal. Periksa koneksi internet." }.getOrDefault(emptyList())
            if (results.isEmpty() && message == null) message = "Lokasi tidak ditemukan."
            searching = false
        }
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            Image(painterResource(R.drawable.maskot_bingung), null,
                Modifier.align(Alignment.BottomEnd).size(260.dp).alpha(0.12f), contentScale = ContentScale.Fit)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                item { BackHeader("Search Your Location", onBack) }
                item {
                    SoftField("", query, { query = it }, placeholder = "Cari kampus, kafe, atau alamat",
                        leading = { Icon(Icons.Filled.Search, null, tint = Violet) },
                        trailing = {
                            if (searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else if (query.isNotEmpty()) IconButton(onClick = { query = ""; results = emptyList() }) { Icon(Icons.Filled.Close, "Hapus") }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }))
                }
                item {
                    Row(Modifier.fillMaxWidth().clickable {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (granted) DeviceLocationProvider.requestCurrentLocation(context) { loc ->
                            if (loc != null) onLocationChosen(loc.latitude, loc.longitude) else message = "Lokasi belum ditemukan. Pastikan GPS aktif."
                        } else launcher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.NearMe, null, tint = Violet)
                        Spacer(Modifier.width(14.dp))
                        Text("Use My Current Location", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    HorizontalDivider(color = CardStroke)
                }
                message?.let { item { Text(it, fontSize = 12.sp, color = InkSoft, modifier = Modifier.padding(vertical = 12.dp)) } }
                if (results.isNotEmpty()) item {
                    Text("SEARCH RESULT", fontSize = 11.sp, letterSpacing = 1.5.sp, color = InkSoft, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                }
                items(results) { r ->
                    Column(Modifier.fillMaxWidth().clickable { onLocationChosen(r.lat, r.lon) }.padding(vertical = 10.dp)) {
                        Text(r.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        if (r.address.isNotBlank()) Text(r.address, fontSize = 11.sp, color = InkSoft)
                    }
                }
            }
        }
    }
}

/* =============================== PREFERENSI & TUTORIAL =============================== */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreferenceSetupScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val accountVm: org.umn.where2go.viewmodel.AccountViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            Image(painterResource(R.drawable.maskot_menunjuk), null,
                Modifier.align(Alignment.BottomStart).size(220.dp), contentScale = ContentScale.Fit)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Spacer(Modifier.height(8.dp))
                BackArrow(onBack)
                Spacer(Modifier.height(20.dp))
                BigTitle("Your Preference?", "Pilih suasana yang paling sering kamu cari biar rekomendasinya makin pas!")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PREFERENCE_TAGS.forEach { tag ->
                        val on = tag in selected
                        Surface(onClick = { selected = if (on) selected - tag else selected + tag }, shape = RoundedCornerShape(50),
                            color = if (on) Vermilion.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (on) Vermilion else InkSoft)) {
                            Text(tag, fontSize = 12.sp, color = if (on) Vermilion else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
                FieldError(error)
                PrimaryPill(if (busy) "Menyimpan…" else "Simpan Preferensi", enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        try {
                            if (selected.isNotEmpty()) withContext(Dispatchers.IO) { accountVm.savePreferences(selected) }
                            onDone()
                        } catch (e: Exception) { error = e.message ?: "Preferensi gagal disimpan." }
                        busy = false
                    }
                })
                Spacer(Modifier.height(220.dp))
            }
        }
    }
}

@Composable
fun CheckInTutorialScreen(onStart: () -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(100.dp).border(7.dp, Violet, CircleShape), contentAlignment = Alignment.Center) {
                Text("10", color = Violet, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(16.dp))
            Text("Berbagi Vibe cuma 10 Detik", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, textAlign = TextAlign.Center)
            Text("Datang ke tempatnya, tap tombol Check-in, dan pilih tag suasana saat itu. Bantuanmu sangat berarti buat pengguna lain!",
                fontSize = 12.sp, color = InkSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            PrimaryPill("Mulai Eksplorasi!", onClick = onStart, modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(Modifier.weight(0.6f))
            Image(painterResource(R.drawable.maskot_sukses), null, Modifier.size(170.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.height(16.dp))
        }
    }
}
