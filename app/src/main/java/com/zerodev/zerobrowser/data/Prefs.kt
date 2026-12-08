package com.zerodev.zerobrowser.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore by preferencesDataStore("zero_settings")

data class Prefs(
    val engine: String = "google", val customName: String = "", val customUrl: String = "",
    val suggestions: Boolean = true,
    val adLevel: Int = 2, val blockPopups: Boolean = true, val blockTrackers: Boolean = true, val cosmetic: Boolean = true,
    val securityScan: Boolean = true, val safeBrowsing: Boolean = true,
    val theme: Int = 0, val saveHistory: Boolean = true, val gpc: Boolean = true, val blockTpCookies: Boolean = true,
    val clearOnExit: Boolean = false, val autoDeleteDays: Int = 0, val desktopDefault: Boolean = false, val js: Boolean = true,
    val textZoom: Int = 100,
    val newsEnabled: Boolean = false, val newsUrl: String = "https://feeds.bbci.co.uk/arabic/rss.xml",
    val aiEnabled: Boolean = false, val aiConsent: Boolean = false, val aiBase: String = "https://api.openai.com/v1",
    val aiModel: String = "gpt-4o-mini", val aiKeyEnc: String = "",
    val stats: Boolean = true, val lockPasswords: Boolean = true, val reduceEffects: Boolean = false,
    val customRules: String = "",
    val adOff: Set<String> = emptySet(), val trusted: Set<String> = emptySet(), val blocked: Set<String> = emptySet(),
    val dlTree: String = "", val dlOrganize: Boolean = true, val offlineLimitMb: Int = 500,
)

object K {
    val engine = stringPreferencesKey("engine"); val customName = stringPreferencesKey("customName")
    val customUrl = stringPreferencesKey("customUrl"); val suggestions = booleanPreferencesKey("suggestions")
    val adLevel = intPreferencesKey("adLevel"); val blockPopups = booleanPreferencesKey("blockPopups")
    val blockTrackers = booleanPreferencesKey("blockTrackers"); val cosmetic = booleanPreferencesKey("cosmetic")
    val securityScan = booleanPreferencesKey("securityScan"); val safeBrowsing = booleanPreferencesKey("safeBrowsing")
    val theme = intPreferencesKey("theme"); val saveHistory = booleanPreferencesKey("saveHistory")
    val gpc = booleanPreferencesKey("gpc"); val blockTpCookies = booleanPreferencesKey("blockTpCookies")
    val clearOnExit = booleanPreferencesKey("clearOnExit"); val autoDeleteDays = intPreferencesKey("autoDeleteDays")
    val desktopDefault = booleanPreferencesKey("desktopDefault"); val js = booleanPreferencesKey("js")
    val textZoom = intPreferencesKey("textZoom"); val newsEnabled = booleanPreferencesKey("newsEnabled")
    val newsUrl = stringPreferencesKey("newsUrl"); val aiEnabled = booleanPreferencesKey("aiEnabled")
    val aiConsent = booleanPreferencesKey("aiConsent"); val aiBase = stringPreferencesKey("aiBase")
    val aiModel = stringPreferencesKey("aiModel"); val aiKeyEnc = stringPreferencesKey("aiKeyEnc")
    val stats = booleanPreferencesKey("stats"); val lockPasswords = booleanPreferencesKey("lockPasswords")
    val reduceEffects = booleanPreferencesKey("reduceEffects"); val customRules = stringPreferencesKey("customRules")
    val adOff = stringSetPreferencesKey("adOff"); val trusted = stringSetPreferencesKey("trusted")
    val blocked = stringSetPreferencesKey("blocked"); val dlTree = stringPreferencesKey("dlTree")
    val dlOrganize = booleanPreferencesKey("dlOrganize"); val offlineLimitMb = intPreferencesKey("offlineLimitMb")
}

class PrefsRepo(private val ctx: Context) {
    val flow: Flow<Prefs> = ctx.dataStore.data.map { p ->
        val d = Prefs()
        Prefs(
            engine = p[K.engine] ?: d.engine, customName = p[K.customName] ?: d.customName, customUrl = p[K.customUrl] ?: d.customUrl,
            suggestions = p[K.suggestions] ?: d.suggestions, adLevel = p[K.adLevel] ?: d.adLevel,
            blockPopups = p[K.blockPopups] ?: d.blockPopups, blockTrackers = p[K.blockTrackers] ?: d.blockTrackers,
            cosmetic = p[K.cosmetic] ?: d.cosmetic, securityScan = p[K.securityScan] ?: d.securityScan,
            safeBrowsing = p[K.safeBrowsing] ?: d.safeBrowsing, theme = p[K.theme] ?: d.theme,
            saveHistory = p[K.saveHistory] ?: d.saveHistory, gpc = p[K.gpc] ?: d.gpc,
            blockTpCookies = p[K.blockTpCookies] ?: d.blockTpCookies, clearOnExit = p[K.clearOnExit] ?: d.clearOnExit,
            autoDeleteDays = p[K.autoDeleteDays] ?: d.autoDeleteDays, desktopDefault = p[K.desktopDefault] ?: d.desktopDefault,
            js = p[K.js] ?: d.js, textZoom = p[K.textZoom] ?: d.textZoom, newsEnabled = p[K.newsEnabled] ?: d.newsEnabled,
            newsUrl = p[K.newsUrl] ?: d.newsUrl, aiEnabled = p[K.aiEnabled] ?: d.aiEnabled, aiConsent = p[K.aiConsent] ?: d.aiConsent,
            aiBase = p[K.aiBase] ?: d.aiBase, aiModel = p[K.aiModel] ?: d.aiModel, aiKeyEnc = p[K.aiKeyEnc] ?: d.aiKeyEnc,
            stats = p[K.stats] ?: d.stats, lockPasswords = p[K.lockPasswords] ?: d.lockPasswords,
            reduceEffects = p[K.reduceEffects] ?: d.reduceEffects, customRules = p[K.customRules] ?: d.customRules,
            adOff = p[K.adOff] ?: d.adOff, trusted = p[K.trusted] ?: d.trusted, blocked = p[K.blocked] ?: d.blocked,
            dlTree = p[K.dlTree] ?: d.dlTree, dlOrganize = p[K.dlOrganize] ?: d.dlOrganize,
            offlineLimitMb = p[K.offlineLimitMb] ?: d.offlineLimitMb,
        )
    }

    suspend fun <T> set(k: Preferences.Key<T>, v: T) { ctx.dataStore.edit { it[k] = v } }
}
