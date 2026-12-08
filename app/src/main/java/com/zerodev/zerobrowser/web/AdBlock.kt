package com.zerodev.zerobrowser.web

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.work.*
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.hostMatches
import com.zerodev.zerobrowser.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** قواعد المستخدم: ‎||domain^ ، نص داخل الرابط ، ‎@@ استثناء ، ‎##selector إخفاء عناصر ، ‎site.com##selector */
class Rules(text: String) {
    val domains = HashSet<String>(); val contains = ArrayList<String>()
    val allow = HashSet<String>(); val allowContains = ArrayList<String>()
    val cssGlobal = ArrayList<String>(); val cssSite = HashMap<String, ArrayList<String>>()

    init {
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            if (l.isEmpty() || l.startsWith("!")) continue
            val idx = l.indexOf("##")
            if (idx >= 0) {
                val sel = l.substring(idx + 2).trim(); if (sel.isEmpty()) continue
                val sites = l.substring(0, idx).trim()
                if (sites.isEmpty()) cssGlobal.add(sel)
                else sites.split(',').forEach { cssSite.getOrPut(it.trim().lowercase()) { ArrayList() }.add(sel) }
                continue
            }
            val exc = l.startsWith("@@"); val body = if (exc) l.substring(2) else l
            if (body.startsWith("||")) {
                val d = body.removePrefix("||").substringBefore('^').substringBefore('/').trim().lowercase()
                if (d.contains('.')) { if (exc) allow.add(d) else domains.add(d) }
            } else if (body.trim().length >= 3) { if (exc) allowContains.add(body.trim()) else contains.add(body.trim()) }
        }
    }
}

object AdBlock {
    enum class Kind { AD, TRACKER }

    private fun set(s: String) = s.trim().split(Regex("\\s+")).filter { it.contains('.') }.toHashSet()

    private val ads = set("""
        doubleclick.net googlesyndication.com googleadservices.com adservice.google.com 2mdn.net adnxs.com adsrvr.org advertising.com
        adform.net amazon-adsystem.com criteo.com criteo.net taboola.com outbrain.com revcontent.com mgid.com pubmatic.com
        rubiconproject.com openx.net casalemedia.com smartadserver.com adcolony.com applovin.com mopub.com moatads.com
        adsafeprotected.com serving-sys.com yieldmo.com teads.tv media.net bidswitch.net 33across.com sharethrough.com
        triplelift.com indexww.com contextweb.com lijit.com sovrn.com zedo.com adtech.de adition.com popads.net popcash.net
        propellerads.com exoclick.com juicyads.com trafficjunky.net adsterra.com hilltopads.net clickadu.com onclickads.net
        adcash.com bidvertiser.com infolinks.com adroll.com yandexadexchange.net adskeeper.com richaudience.com
        smaato.net inmobi.com vungle.com chartboost.com startapp.com ironsrc.com supersonicads.com tapjoy.com fyber.com
        pagead2.googlesyndication.com tpc.googlesyndication.com securepubads.g.doubleclick.net adsymptotic.com
        ad.doubleclick.net track.adform.net rtbhouse.com bidr.io ads.pubmatic.com adservice.google.com.eg
    """)
    private val trk = set("""
        google-analytics.com analytics.google.com stats.g.doubleclick.net scorecardresearch.com quantserve.com quantcount.com
        hotjar.com mixpanel.com segment.io segment.com amplitude.com fullstory.com mouseflow.com crazyegg.com clarity.ms
        bat.bing.com krxd.net bluekai.com demdex.net everesttech.net omtrdc.net 2o7.net chartbeat.com chartbeat.net parsely.com
        ads-twitter.com analytics.twitter.com static.ads-twitter.com px.ads.linkedin.com analytics.tiktok.com
        tr.snapchat.com sc-static.net ct.pinterest.com log.pinterest.com mc.yandex.ru counter.yadro.ru top-fwz1.mail.ru
        stats.wp.com pixel.quantserve.com b.scorecardresearch.com sb.scorecardresearch.com hm.baidu.com
        branch.io app-measurement.com firebase-settings.crashlytics.com adjust.com appsflyer.com kochava.com singular.net
    """)
    private val genericSelectors = listOf(
        "ins.adsbygoogle", ".adsbygoogle", "[id^='google_ads_']", "[id^='div-gpt-ad']", "iframe[src*='doubleclick.net']",
        "iframe[src*='googlesyndication']", "[class*='ad-banner']", "[class*='advert-']", "[id*='ad-container']",
        ".sponsored-ad", "[aria-label='Advertisement']", "[data-ad-slot]", "[data-ad-client]", ".taboola", "#taboola-below-article",
        ".OUTBRAIN", "[id^='outbrain']", "[class*='popup-ad']", "a[href*='doubleclick.net']"
    )

    @Volatile private var lists: Set<String> = emptySet()
    @Volatile private var rules = Rules("")
    @Volatile private var ruleText = ""
    @Volatile private var level = 2
    @Volatile private var trackers = true
    @Volatile private var cosmetic = true
    @Volatile private var off: Set<String> = emptySet()

    val builtinCount get() = ads.size + trk.size
    val listCount get() = lists.size
    fun setLists(s: Set<String>) { lists = s }

    fun configure(p: Prefs) {
        level = p.adLevel; trackers = p.blockTrackers; cosmetic = p.cosmetic; off = p.adOff
        if (p.customRules != ruleText) { ruleText = p.customRules; rules = Rules(ruleText) }
    }

    fun isOff(pageHost: String?): Boolean = pageHost != null && off.any { pageHost == it || pageHost.endsWith(".$it") }

    fun check(uri: Uri, pageHost: String?, main: Boolean): Kind? {
        if (main || level == 0) return null
        val host = uri.host?.lowercase() ?: return null
        if (isOff(pageHost)) return null
        val r = rules
        if (hostMatches(r.allow, host)) return null
        val url = uri.toString()
        if (r.allowContains.any { url.contains(it) }) return null
        if (hostMatches(r.domains, host) || r.contains.any { url.contains(it) }) return Kind.AD
        if (level == 3) return null
        if (hostMatches(ads, host)) return Kind.AD
        if (level >= 2 && hostMatches(lists, host)) return Kind.AD
        if (trackers && hostMatches(trk, host)) return Kind.TRACKER
        return null
    }

    fun cosmeticJs(pageHost: String?): String? {
        if (level == 0 || isOff(pageHost)) return null
        val sels = ArrayList<String>()
        if (level == 2 && cosmetic) sels.addAll(genericSelectors)
        sels.addAll(rules.cssGlobal)
        var h = pageHost
        while (h != null && h.contains('.')) { rules.cssSite[h]?.let { sels.addAll(it) }; h = h.substringAfter('.') }
        if (sels.isEmpty()) return null
        val css = sels.distinct().joinToString("\n") { "$it{display:none!important}" }
        return "(function(){var s=document.getElementById('__zero_css');if(!s){s=document.createElement('style');s.id='__zero_css';" +
            "(document.head||document.documentElement).appendChild(s);}s.textContent=${JSONObject.quote(css)};})();"
    }
}

/** مدير قوائم الفلترة (تحديث تلقائي أسبوعي + يدوي) */
object FilterLists {
    data class Src(val id: String, val name: String, val url: String, val type: String, val enabled: Boolean,
                   val updated: Long, val count: Int)

    val sources = MutableStateFlow<List<Src>>(emptyList())
    private lateinit var sp: SharedPreferences

    private fun defaults() = listOf(
        Src("hosts", "StevenBlack Hosts", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts", "ads", true, 0, 0),
        Src("easylist", "EasyList", "https://easylist.to/easylist/easylist.txt", "ads", true, 0, 0),
        Src("easyprivacy", "EasyPrivacy", "https://easylist.to/easylist/easyprivacy.txt", "ads", true, 0, 0),
        Src("urlhaus", "URLhaus (Malware)", "https://urlhaus.abuse.ch/downloads/hostfile/", "threat", true, 0, 0),
    )

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("filters", 0)
        sources.value = load()
        CoroutineScope(Dispatchers.IO).launch { rebuild(ctx) }
    }

    private fun load(): List<Src> {
        val s = sp.getString("sources", null) ?: return defaults()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map { val o = a.getJSONObject(it)
                Src(o.getString("id"), o.getString("name"), o.getString("url"), o.getString("type"), o.getBoolean("enabled"), o.getLong("updated"), o.getInt("count")) }
        } catch (e: Exception) { defaults() }
    }

    fun save(list: List<Src>) {
        sources.value = list
        val a = JSONArray(); list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)
            .put("type", it.type).put("enabled", it.enabled).put("updated", it.updated).put("count", it.count)) }
        sp.edit().putString("sources", a.toString()).apply()
    }

    fun file(ctx: Context, id: String) = File(ctx.filesDir, "filters/$id.txt")
    fun neverUpdated() = sources.value.all { it.updated == 0L }

    fun parse(lines: Sequence<String>): Set<String> {
        val out = HashSet<String>()
        for (raw in lines) {
            val l = raw.trim()
            if (l.isEmpty() || l[0] == '!' || l[0] == '#' || l[0] == '[') continue
            if (l.startsWith("0.0.0.0") || l.startsWith("127.0.0.1")) {
                val parts = l.split(Regex("\\s+"))
                if (parts.size >= 2) { val d = parts[1].lowercase(); if (d.contains('.') && d != "0.0.0.0" && !d.startsWith("localhost")) out.add(d) }
            } else if (l.startsWith("||")) {
                val rest = l.substring(2)
                if (!rest.contains('^')) continue
                val domain = rest.substringBefore('^')
                val tail = rest.substringAfter('^')
                if ((tail.isEmpty() || tail == "\$third-party") && domain.contains('.') && !domain.contains('/') && !domain.contains('*')) out.add(domain.lowercase())
            }
        }
        return out
    }

    fun rebuild(ctx: Context) {
        val ads = HashSet<String>(); val threats = HashSet<String>()
        val list = sources.value.map { s ->
            var n = s.count
            if (s.enabled) {
                val f = file(ctx, s.id)
                if (f.exists()) {
                    val d = f.useLines { parse(it) }
                    n = d.size
                    if (s.type == "threat") threats.addAll(d) else ads.addAll(d)
                }
            }
            s.copy(count = n)
        }
        sources.value = list
        AdBlock.setLists(ads); UrlSecurity.setThreats(threats)
    }

    /** يعيد عدد القوائم التي نجح تحديثها */
    suspend fun update(ctx: Context): Int = withContext(Dispatchers.IO) {
        val http = ZeroApp.instance.http
        var ok = 0
        val result = sources.value.map { s ->
            if (!s.enabled) return@map s
            try {
                http.newCall(Request.Builder().url(s.url).build()).execute().use { r ->
                    if (!r.isSuccessful) return@map s
                    val f = file(ctx, s.id); f.parentFile?.mkdirs()
                    val tmp = File(f.path + ".tmp")
                    r.body!!.byteStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    tmp.renameTo(f); ok++
                    s.copy(updated = System.currentTimeMillis())
                }
            } catch (e: Exception) { s }
        }
        save(result); rebuild(ctx); ok
    }
}

class UpdateWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ok = FilterLists.update(applicationContext)
        return if (ok > 0 || runAttemptCount >= 2) Result.success() else Result.retry()
    }
}

class MaintenanceWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ZeroApp
        val days = app.prefsRepo.flow.first().autoDeleteDays
        if (days > 0) app.db.history().deleteBefore(System.currentTimeMillis() - days * 86_400_000L)
        return Result.success()
    }
}

object Updates {
    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
        wm.enqueueUniquePeriodicWork("filters_weekly", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(7, TimeUnit.DAYS).setConstraints(net).build())
        wm.enqueueUniquePeriodicWork("maintenance_daily", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.DAYS).build())
        if (FilterLists.neverUpdated())
            wm.enqueueUniqueWork("filters_first", ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    fun updateNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("filters_now", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
}
