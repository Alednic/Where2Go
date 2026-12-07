package org.umn.where2go.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/** Nama SharedPreferences lama; isinya dipindah otomatis ke DataStore sekali saat pertama dibuka. */
private const val LEGACY_PREFS = "where2go_supabase_session"

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "where2go_session",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, LEGACY_PREFS)) }
)

/** Sesi login Supabase yang tersimpan di perangkat. */
data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val expiresAtMillis: Long,
    val isAnonymous: Boolean
)

/**
 * Penyimpanan sesi login dengan Jetpack DataStore (pengganti SharedPreferences).
 * Versi blocking disediakan untuk kode jaringan yang sudah berjalan di Dispatchers.IO.
 */
object SessionStore {
    private val ACCESS = stringPreferencesKey("access_token")
    private val REFRESH = stringPreferencesKey("refresh_token")
    private val USER = stringPreferencesKey("user_id")
    private val EXPIRES = longPreferencesKey("expires_at")
    private val ANON = booleanPreferencesKey("is_anonymous")

    fun sessionFlow(context: Context): Flow<StoredSession?> =
        context.applicationContext.sessionDataStore.data.map { it.toSession() }

    suspend fun get(context: Context): StoredSession? = sessionFlow(context).first()

    fun getBlocking(context: Context): StoredSession? = runBlocking { get(context) }

    suspend fun save(context: Context, session: StoredSession) {
        context.applicationContext.sessionDataStore.edit {
            it[ACCESS] = session.accessToken
            it[REFRESH] = session.refreshToken
            it[USER] = session.userId
            it[EXPIRES] = session.expiresAtMillis
            it[ANON] = session.isAnonymous
        }
    }

    fun saveBlocking(context: Context, session: StoredSession) = runBlocking { save(context, session) }

    suspend fun clear(context: Context) {
        context.applicationContext.sessionDataStore.edit { it.clear() }
    }

    fun clearBlocking(context: Context) = runBlocking { clear(context) }

    private fun Preferences.toSession(): StoredSession? {
        val access = this[ACCESS] ?: return null
        val refresh = this[REFRESH] ?: return null
        val user = this[USER] ?: return null
        return StoredSession(access, refresh, user, this[EXPIRES] ?: 0L, this[ANON] ?: false)
    }
}
