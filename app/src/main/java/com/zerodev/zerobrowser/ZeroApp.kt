package com.zerodev.zerobrowser

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.zerodev.zerobrowser.core.Stats
import com.zerodev.zerobrowser.data.AppDb
import com.zerodev.zerobrowser.data.Prefs
import com.zerodev.zerobrowser.data.PrefsRepo
import com.zerodev.zerobrowser.web.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ZeroApp : Application() {
    lateinit var db: AppDb
    lateinit var prefsRepo: PrefsRepo
    lateinit var tabs: TabManager
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile var prefs: Prefs = Prefs()

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).followRedirects(true).build()
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = Room.databaseBuilder(this, AppDb::class.java, "zero.db").build()
        prefsRepo = PrefsRepo(this)
        tabs = TabManager(this)
        createChannels()
        Stats.init(this)
        FilterLists.init(this)
        scope.launch {
            val first = prefsRepo.flow.first(); prefs = first
            if (first.clearOnExit) clearAll()
            AdBlock.configure(first)
            prefsRepo.flow.collect { prefs = it; AdBlock.configure(it); tabs.applyPrefs() }
        }
        scope.launch { db.scripts().all().collect { l -> Extensions.enabled = l.filter { it.enabled } } }
        scope.launch(Dispatchers.IO) { db.downloads().pauseStale() }
        Updates.schedule(this)
    }

    fun <T> setPref(k: Preferences.Key<T>, v: T) { scope.launch { prefsRepo.set(k, v) } }

    fun clearAll() {
        scope.launch(Dispatchers.IO) { db.history().clear() }
        CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("downloads", "Downloads", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("downloads_done", "Downloads completed", NotificationManager.IMPORTANCE_DEFAULT))
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) tabs.trim()
    }

    companion object { lateinit var instance: ZeroApp }
}
