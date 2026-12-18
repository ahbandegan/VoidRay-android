package ir.amirhesambandegan.voidray.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.voidRayFavoritesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voidray_ui_preferences",
)

/**
 * Lightweight persisted store for UI-level server favorites (pinned servers)
 * so pinning survives app restarts without altering the Room database schema.
 */
class FavoriteProfilesStore(
    private val context: Context,
) {
    private object Keys {
        val FAVORITE_IDS = stringSetPreferencesKey("favorite_profile_ids")
    }

    val favoriteIds: Flow<Set<String>> = context.voidRayFavoritesDataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[Keys.FAVORITE_IDS] ?: emptySet() }

    suspend fun toggleFavorite(profileId: String) {
        context.voidRayFavoritesDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_IDS] ?: emptySet()
            prefs[Keys.FAVORITE_IDS] = if (profileId in current) {
                current - profileId
            } else {
                current + profileId
            }
        }
    }

    suspend fun removeFavorite(profileId: String) {
        context.voidRayFavoritesDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_IDS] ?: emptySet()
            if (profileId in current) {
                prefs[Keys.FAVORITE_IDS] = current - profileId
            }
        }
    }
}
