package com.metawiz.securedot.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.preferences by preferencesDataStore("securedot")

/** Anonymized alert summary stored locally. Contains zero raw message text, URLs, phones, VPAs, or OTPs. */
data class AlertSummary(
    val scamType: String,
    val riskScore: Int,
    val source: String,
    val timestampMs: Long,
    val uncertain: Boolean = false,
)

enum class Protection { OFF, SCREEN, NOTIFICATIONS }

data class Options(
    val disclosed: Boolean = false,
    val mode: Protection = Protection.OFF,
    val liveServer: Boolean = false,
    val base: String = "",
    val config: String = "",
    val lang: String = "en",
    val dark: Boolean = false,
    val largeText: Boolean = false,
    val live: Boolean = true,
    val pinMascot: Boolean = true,
    val count: Int = 0,
    val totalScans: Int = 0,
    val categoryCounts: Map<String, Int> = emptyMap(),
    val recentAlerts: List<AlertSummary> = emptyList(),
)

fun validEndpoint(value: String): Boolean {
    val url = value.toHttpUrlOrNull() ?: return false
    return (url.isHttps || url.host in setOf("localhost", "127.0.0.1", "10.0.2.2")) &&
        url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null
}

class PreferencesStore(context: Context) {
    private val store = context.preferences
    private val gson = Gson()
    private val mapType = object : TypeToken<Map<String, Int>>() {}.type
    private val listType = object : TypeToken<List<AlertSummary>>() {}.type

    private val base = stringPreferencesKey("base")
    private val config = stringPreferencesKey("config")
    private val lang = stringPreferencesKey("language")
    private val largeText = booleanPreferencesKey("large_text")
    private val dark = booleanPreferencesKey("dark")
    private val mode = stringPreferencesKey("consented_protection_v1")
    private val liveServer = booleanPreferencesKey("live_signals_v1")
    private val live = booleanPreferencesKey("live")
    private val pinMascot = booleanPreferencesKey("pin_mascot")
    private val count = intPreferencesKey("alerts")
    private val totalScans = intPreferencesKey("total_scans")
    private val categoryCounts = stringPreferencesKey("category_counts")
    private val recentAlerts = stringPreferencesKey("recent_alerts")

    private val allowedTypes = setOf(
        "fake_kyc",
        "digital_arrest",
        "qr_pay_trap",
        "phishing_url",
        "investment_task",
        "fake_customer_care",
        "legitimate",
    )

    val options = store.data.map { p ->
        val cats: Map<String, Int> = runCatching {
            gson.fromJson<Map<String, Int>>(p[categoryCounts], mapType)
        }.getOrNull().orEmpty()
        val history: List<AlertSummary> = runCatching {
            gson.fromJson<List<AlertSummary>>(p[recentAlerts], listType)
        }.getOrNull().orEmpty()
        Options(
            disclosed = p[mode] != null,
            mode = Protection.entries.firstOrNull { it.name == p[mode] } ?: Protection.OFF,
            liveServer = p[liveServer] ?: false,
            base = p[base].orEmpty(),
            config = p[config].orEmpty(),
            lang = p[lang] ?: "mr",
            largeText = p[largeText] ?: false,
            dark = p[dark] ?: false,
            live = p[live] ?: true,
            pinMascot = p[pinMascot] ?: true,
            count = p[count] ?: 0,
            totalScans = p[totalScans] ?: 0,
            categoryCounts = cats,
            recentAlerts = history,
        )
    }

    suspend fun endpoints(server: String, remote: String) {
        require(listOf(server, remote).all { it.isEmpty() || validEndpoint(it) })
        store.edit {
            if (server.trim() != it[base].orEmpty() || remote.trim() != it[config].orEmpty()) {
                it[liveServer] = false
            }
            it[base] = server.trim()
            it[config] = remote.trim()
        }
    }

    suspend fun language(value: String) {
        val safe = if (value in setOf("mr", "hi", "en")) value else "en"
        store.edit { it[lang] = safe }
    }

    suspend fun largeText(enabled: Boolean) {
        store.edit { it[largeText] = enabled }
    }

    suspend fun appearance(value: Boolean) {
        store.edit { it[dark] = value }
    }

    suspend fun consent(choice: Protection, sendSignals: Boolean) {
        store.edit {
            it[mode] = choice.name
            it[liveServer] = choice != Protection.OFF && sendSignals
            it[live] = choice != Protection.OFF
        }
    }

    suspend fun protection(value: Boolean) {
        store.edit { it[live] = value }
    }

    suspend fun pinMascot(value: Boolean) {
        store.edit { it[pinMascot] = value }
    }

    /** Records ONLY anonymized scan metrics — never raw messages, screenshots, URLs, phones, or OTPs. */
    suspend fun recordScan(scamType: String, riskScore: Int, source: String, uncertain: Boolean = false) {
        val safeType = if (scamType in allowedTypes) scamType else "phishing_url"
        val safeScore = riskScore.coerceIn(0, 100)
        val safeSource = source.takeIf { it in setOf("rules_only_offline", "llm+rules", "local", "server", "hybrid") } ?: "unknown"
        store.edit { prefs ->
            prefs[totalScans] = (prefs[totalScans] ?: 0) + 1
            if (safeType != "legitimate") {
                prefs[count] = (prefs[count] ?: 0) + 1
                val existing: MutableMap<String, Int> = runCatching {
                    gson.fromJson<Map<String, Int>>(prefs[categoryCounts], mapType)?.toMutableMap()
                }.getOrNull() ?: mutableMapOf()
                existing[safeType] = (existing[safeType] ?: 0) + 1
                prefs[categoryCounts] = gson.toJson(existing)
            }
            val history = runCatching {
                gson.fromJson<List<AlertSummary>>(prefs[recentAlerts], listType)
            }.getOrNull().orEmpty()
            val entry = AlertSummary(safeType, safeScore, safeSource, System.currentTimeMillis(), uncertain)
            prefs[recentAlerts] = gson.toJson((listOf(entry) + history).take(20))
        }
    }

    suspend fun alert() {
        store.edit { it[count] = (it[count] ?: 0) + 1 }
    }

    suspend fun clear() {
        store.edit {
            it.remove(count)
            it.remove(totalScans)
            it.remove(categoryCounts)
            it.remove(recentAlerts)
        }
    }
}
