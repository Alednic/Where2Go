package org.umn.where2go

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.umn.where2go.data.sync.SyncNotifier
import org.umn.where2go.data.sync.SyncScheduler
import org.umn.where2go.navigation.AppNav
import org.umn.where2go.navigation.PasswordRecovery
import org.umn.where2go.ui.theme.Where2GoTheme

class MainActivity : ComponentActivity() {
    /** Diisi saat aplikasi dibuka dari link reset password di email. */
    private var recovery by mutableStateOf<PasswordRecovery?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        recovery = parseRecovery(intent?.data)

        // Offline-first: kirim antrean & ambil data terbaru saat app dibuka, plus sinkron berkala.
        SyncNotifier.ensureChannel(this)
        SyncScheduler.requestSync(this)
        SyncScheduler.schedulePeriodic(this)
        askNotificationPermissionOnce()

        val preferences = getSharedPreferences(
            "where2go_settings",
            MODE_PRIVATE
        )

        var darkTheme by mutableStateOf(
            preferences.getBoolean("dark_theme", false)
        )

        setContent {
            Where2GoTheme(darkTheme = darkTheme) {
                AppNav(
                    darkTheme = darkTheme,
                    onThemeChange = { isDark ->
                        darkTheme = isDark
                        preferences.edit()
                            .putBoolean("dark_theme", isDark)
                            .apply()
                    },
                    recovery = recovery,
                    onRecoveryHandled = { recovery = null }
                )
            }
        }
    }

    private val notificationPermission =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    /** Android 13+: minta izin notifikasi sekali (untuk kabar "check-in offline sudah terkirim"). */
    private fun askNotificationPermissionOnce() {
        if (android.os.Build.VERSION.SDK_INT < 33 || SyncNotifier.canNotify(this)) return
        val prefs = getSharedPreferences("where2go_settings", MODE_PRIVATE)
        if (prefs.getBoolean("notif_asked", false)) return
        prefs.edit().putBoolean("notif_asked", true).apply()
        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parseRecovery(intent.data)?.let { recovery = it }
    }

    /** Supabase mengirim token di bagian setelah "#": access_token=...&type=recovery, atau error_description=... */
    private fun parseRecovery(uri: Uri?): PasswordRecovery? {
        if (uri == null || uri.scheme != "where2go" || uri.host != "reset-password") return null
        val params = (uri.fragment ?: uri.query).orEmpty().split("&").mapNotNull { part ->
            val pieces = part.split("=", limit = 2)
            if (pieces.size == 2) pieces[0] to Uri.decode(pieces[1]) else null
        }.toMap()
        val token = params["access_token"]
        return if (!token.isNullOrBlank()) PasswordRecovery(token, null)
        else PasswordRecovery(null, params["error_description"]?.replace('+', ' ')
            ?: "Link reset password tidak valid atau sudah kedaluwarsa.")
    }
}
