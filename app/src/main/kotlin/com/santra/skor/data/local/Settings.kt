package com.santra.skor.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.santra.domain.AlertType
import com.santra.domain.ServerUrl
import com.santra.domain.Sport
import com.santra.skor.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(val title: String) { DARK("Koyu"), LIGHT("Açık"), SYSTEM("Sistem") }

data class Settings(
    val userName: String = "",
    val theme: ThemeMode = ThemeMode.DARK,
    val refreshSeconds: Int = 30,
    val dataSaver: Boolean = false,
    val serverUrl: String? = null,
    val demo: Boolean = false,
    val alertsOn: Boolean = true,
    val alertTypes: Set<AlertType> = AlertType.DEFAULT,
    val sport: Sport = Sport.FOOTBALL,
    val onlyMine: Boolean = false,
) {
    /** Veritabanında gerçek ve demo kayıtlarını ayıran ad. */
    val space: String get() = if (demo) "demo" else "live"
}

@Singleton
class SettingsStore @Inject constructor(private val store: DataStore<Preferences>) {

    val settings: Flow<Settings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            Settings(
                userName = p[NAME].orEmpty(),
                theme = ThemeMode.entries.firstOrNull { it.name == p[THEME] } ?: ThemeMode.DARK,
                refreshSeconds = p[REFRESH] ?: 30,
                dataSaver = p[DATA_SAVER] ?: false,
                serverUrl = ServerUrl.normalize(p[SERVER] ?: BuildConfig.SERVER_URL, BuildConfig.DEBUG),
                demo = p[DEMO] ?: false,
                alertsOn = p[ALERTS_ON] ?: true,
                alertTypes = p[ALERT_TYPES]?.let(AlertType::decode) ?: AlertType.DEFAULT,
                sport = Sport.of(p[SPORT]),
                onlyMine = p[ONLY_MINE] ?: false,
            )
        }
        .distinctUntilChanged()

    suspend fun setUserName(value: String) = put(NAME, value.trim().take(30))
    suspend fun setTheme(value: ThemeMode) = put(THEME, value.name)
    suspend fun setRefreshSeconds(value: Int) = put(REFRESH, value)
    suspend fun setDataSaver(value: Boolean) = put(DATA_SAVER, value)
    suspend fun setDemo(value: Boolean) = put(DEMO, value)
    suspend fun setAlertsOn(value: Boolean) = put(ALERTS_ON, value)
    suspend fun setAlertTypes(value: Set<AlertType>) = put(ALERT_TYPES, AlertType.encode(value))
    suspend fun setSport(value: Sport) = put(SPORT, value.key)
    suspend fun setOnlyMine(value: Boolean) = put(ONLY_MINE, value)

    /** Adres geçerliyse kaydeder ve demo modunu kapatır. */
    suspend fun setServerUrl(raw: String): Boolean {
        val url = ServerUrl.normalize(raw, BuildConfig.DEBUG) ?: return false
        store.edit { it[SERVER] = url; it[DEMO] = false }
        return true
    }

    suspend fun topics(): Set<String> = store.data.first()[TOPICS].orEmpty()
    suspend fun setTopics(value: Set<String>) = put(TOPICS, value)

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }

    private companion object {
        val NAME = stringPreferencesKey("user_name")
        val THEME = stringPreferencesKey("theme")
        val REFRESH = intPreferencesKey("refresh_seconds")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val SERVER = stringPreferencesKey("server_url")
        val DEMO = booleanPreferencesKey("demo")
        val ALERTS_ON = booleanPreferencesKey("alerts_on")
        val ALERT_TYPES = stringPreferencesKey("alert_types")
        val SPORT = stringPreferencesKey("sport")
        val ONLY_MINE = booleanPreferencesKey("only_mine")
        val TOPICS = stringSetPreferencesKey("subscribed_topics")
    }
}
