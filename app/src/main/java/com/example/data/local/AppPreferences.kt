package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RecentPinEntry
import com.example.data.model.ThemeMode
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dropThingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dropthing_preferences"
)

class AppPreferences(
    context: Context,
    moshi: Moshi
) {
    private val dataStore = context.applicationContext.dropThingDataStore

    private val recentListType = Types.newParameterizedType(
        List::class.java,
        RecentPinEntry::class.java
    )
    private val recentAdapter = moshi.adapter<List<RecentPinEntry>>(recentListType)

    @Volatile
    private var cachedToken: String? = null

    fun getCachedToken(): String? = cachedToken

    suspend fun hydrateToken(): String? {
        val token = dataStore.data.first()[KEY_AUTH_TOKEN]
        cachedToken = token
        return token
    }

    val authTokenFlow: Flow<String?> = dataStore.data.map { prefs ->
        val token = prefs[KEY_AUTH_TOKEN]
        cachedToken = token
        token
    }

    val themeModeFlow: Flow<ThemeMode> = dataStore.data.map { prefs ->
        ThemeMode.fromKey(prefs[KEY_THEME_MODE])
    }

    val recentPinsFlow: Flow<List<RecentPinEntry>> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_RECENT_PINS] ?: return@map emptyList()
        try {
            recentAdapter.fromJson(raw).orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveAuthToken(token: String) {
        cachedToken = token
        dataStore.edit { prefs ->
            prefs[KEY_AUTH_TOKEN] = token
        }
    }

    suspend fun clearAuthToken() {
        cachedToken = null
        dataStore.edit { prefs ->
            prefs.remove(KEY_AUTH_TOKEN)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.storageKey
        }
    }

    suspend fun recordRecentPin(code: String, label: String?, isTemporary: Boolean) {
        val normalized = code.trim().uppercase()
        if (normalized.isEmpty()) return
        val displayLabel = label?.takeIf { it.isNotBlank() } ?: if (isTemporary) "Quick Drop" else "Drive Folder"
        val newEntry = RecentPinEntry(
            code = normalized,
            label = displayLabel,
            isTemporary = isTemporary,
            timestampMs = System.currentTimeMillis()
        )
        dataStore.edit { prefs ->
            val existing = try {
                prefs[KEY_RECENT_PINS]?.let { recentAdapter.fromJson(it) }.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            val updated = (listOf(newEntry) + existing.filterNot {
                it.code.equals(normalized, ignoreCase = true)
            }).take(MAX_RECENT_PINS)
            prefs[KEY_RECENT_PINS] = recentAdapter.toJson(updated)
        }
    }

    suspend fun removeRecentPin(code: String) {
        val normalized = code.trim().uppercase()
        dataStore.edit { prefs ->
            val existing = try {
                prefs[KEY_RECENT_PINS]?.let { recentAdapter.fromJson(it) }.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            val updated = existing.filterNot { it.code.equals(normalized, ignoreCase = true) }
            prefs[KEY_RECENT_PINS] = recentAdapter.toJson(updated)
        }
    }

    suspend fun clearRecentPins() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_RECENT_PINS)
        }
    }

    companion object {
        private val KEY_AUTH_TOKEN = stringPreferencesKey("auth_token")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_RECENT_PINS = stringPreferencesKey("recent_pins")
        private const val MAX_RECENT_PINS = 10
    }
}
