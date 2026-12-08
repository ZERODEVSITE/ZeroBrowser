package com.zerodev.zerobrowser.web

import android.annotation.SuppressLint
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import androidx.compose.runtime.*
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.zerodev.zerobrowser.MainActivity
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class Warning(val url: String, val kind: String, val verdict: Verdict, val reasons: List<String>)
class SitePrompt(val host: String, val kinds: List<String>, val onResult: (allow: Boolean, remember: Boolean) -> Unit)
class DlRequest(val url: String, val ua: String, val cd: String?, val mime: String?, val len: Long,
                val referer: String?, val fileName: String, val cookie: String?)
class PwOffer(val host: String, val user: String, val pass: String)
class JsDlg(val kind: String, val msg: String, val default: String?, val result: JsResult?, val prompt: JsPromptResult?)
class LinkMenu(val url: String, val isImage: Boolean, val tabId: Long)

/** وضع الصفحة الداكن: عكس ألوان الصفحة مع إبقاء الصور والفيديو على حالها. */
const val DARK_ON_JS = "(function(){var s=document.getElementById('zero-dark');if(!s){s=document.createElement('style');s.id='zero-dark';" +
    "(document.head||document.documentElement).appendChild(s);}" +
    "s.textContent='html{filter:invert(1) hue-rotate(180deg)!important;background:#fff}" +
    "img,video,picture,canvas,iframe{filter:invert(1) hue-rotate(180deg)!important}';})()"
const val DARK_OFF_JS = "(function(){var s=document.getElementById('zero-dark');if(s)s.remove();})()"

class Tab(val id: Long, val isPrivate: Boolean) {
    var webView: WebView? = null
    var pendingUrl: String? = null
    var wvVersion by mutableIntStateOf(0)
    var title by mutableStateOf("")
    var url by mutableStateOf("")
    var progress by mutableIntStateOf(0)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var favicon by mutableStateOf<Bitmap?>(null)
    var secure by mutableStateOf(true)
    var desktop by mutableStateOf(false)
    var darkWeb by mutableStateOf(false)
    var isHome by mutableStateOf(true)
    var warning by mutableStateOf<Warning?>(null)
    var error by mutableStateOf<String?>(null)
    var crashed by mutableStateOf(false)
    var thumbnail by mutableStateOf<Bitmap?>(null)
    var pageHost: String? = null
    var parentId: Long = -1
    var lastUsed = System.currentTimeMillis()
    val okHosts = HashSet<String>()
    val sslOk = HashSet<String>()
    val navTimes = ArrayDeque<Long>()

    fun capture() {
        val wv = webView ?: return
        if (isHome || isPrivate || wv.width <= 0 || wv.height <= 0) return
        try {
            val bmp = Bitmap.createBitmap(wv.width / 3, wv.height / 3, Bitmap.Config.RGB_565)
            val c = Canvas(bmp); c.scale(1 / 3f, 1 / 3f); wv.draw(c); thumbnail = bmp
        } catch (_: Throwable) {}
    }
}

class PwBridge(private val tm: TabManager, private val tab: Tab) {
    @JavascriptInterface fun save(user: String, pass: String) {
        Handler(Looper.getMainLooper()).post { tm.offerPassword(tab, user.take(200), pass.take(200)) }
    }
}

class SdkBridge {
    private var last = 0L
    @JavascriptInterface fun toast(m: String) {
        val n = System.currentTimeMillis()
        if (n - last > 1000) { last = n; com.zerodev.zerobrowser.core.toast(m.take(120)) }
    }
}

class TabManager(private val app: ZeroApp) {
    val tabs = mutableStateListOf<Tab>()
    var currentId by mutableLongStateOf(-1L)
    val current: Tab? get() = tabs.firstOrNull { it.id == currentId }
    private var nextId = 1L
    private val closed = ArrayDeque<Pair<String, Boolean>>()
    var activity: MainActivity? = null

    var dlRequest by mutableStateOf<DlRequest?>(null)
    var sitePrompt by mutableStateOf<SitePrompt?>(null)
    var pwOffer by mutableStateOf<PwOffer?>(null)
    var jsDialog by mutableStateOf<JsDlg?>(null)
    var linkMenu by mutableStateOf<LinkMenu?>(null)
    var customView by mutableStateOf<View?>(null)
    var article by mutableStateOf<Reader.Article?>(null)
    var fileCallback: ValueCallback<Array<Uri>>? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null
    private val sp = app.getSharedPreferences("session", 0)
    private val PROFILE = "zero_private"

    val privateIsolated: Boolean get() = try { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) } catch (e: Throwable) { false }

    private val baseUa: String by lazy { WebSettings.getDefaultUserAgent(app) }
    private val mobileUa get() = baseUa.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+ "), "")
    private val desktopUa: String get() {
        val v = Regex("Chrome/([\\d.]+)").find(baseUa)?.groupValues?.get(1) ?: "120.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$v Safari/537.36"
    }

    // ---------- إنشاء وإعدادات WebView ----------
    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(wv: WebView, tab: Tab) {
        val p = app.prefs; val s = wv.settings
        s.javaScriptEnabled = p.js
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = true
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = false
        s.allowFileAccess = true; s.allowContentAccess = false
        @Suppress("DEPRECATION") run { s.allowFileAccessFromFileURLs = false; s.allowUniversalAccessFromFileURLs = false }
        s.setGeolocationEnabled(true)
        s.builtInZoomControls = true; s.displayZoomControls = false
        s.useWideViewPort = true; s.loadWithOverviewMode = tab.desktop
        s.textZoom = p.textZoom
        s.userAgentString = if (tab.desktop) desktopUa else mobileUa
        s.cacheMode = if (tab.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        @Suppress("DEPRECATION") run { s.saveFormData = !tab.isPrivate }
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !(p.blockTpCookies || tab.isPrivate))
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) WebSettingsCompat.setSafeBrowsingEnabled(s, p.safeBrowsing) } catch (_: Throwable) {}
    }

    fun applyPrefs() { tabs.forEach { t -> t.webView?.let { applySettings(it, t) } } }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun createWebView(tab: Tab): WebView {
        val wv = WebView(MutableContextWrapper(app))
        if (tab.isPrivate) try { if (privateIsolated) WebViewCompat.setProfile(wv, PROFILE) } catch (_: Throwable) {}
        applySettings(wv, tab)
        wv.setBackgroundColor(android.graphics.Color.WHITE)
        wv.webViewClient = ZeroClient(this, tab)
        wv.webChromeClient = ZeroChrome(this, tab)
        wv.setDownloadListener { url, ua, cd, mime, len -> onDownload(tab, url, ua, cd, mime, len) }
        wv.addJavascriptInterface(PwBridge(this, tab), "ZeroPw")
        wv.addJavascriptInterface(SdkBridge(), "ZeroSdk")
        wv.setOnLongClickListener {
            val h = wv.hitTestResult; val u = h.extra
            if (u != null && (h.type == WebView.HitTestResult.SRC_ANCHOR_TYPE || h.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                    h.type == WebView.HitTestResult.IMAGE_TYPE)) { linkMenu = LinkMenu(u, h.type == WebView.HitTestResult.IMAGE_TYPE, tab.id); true } else false
        }
        return wv
    }

    fun ensureWebView(tab: Tab): WebView {
        tab.webView?.let { return it }
        val wv = createWebView(tab); tab.webView = wv; tab.wvVersion++
        tab.pendingUrl?.let { tab.pendingUrl = null; wv.loadUrl(it) }
        return wv
    }

    private fun destroyWebView(wv: WebView) {
        try { wv.stopLoading(); (wv.parent as? ViewGroup)?.removeView(wv); wv.webChromeClient = null; wv.destroy() } catch (_: Throwable) {}
    }

    fun discard(tab: Tab) {
        val wv = tab.webView ?: return
        if (!tab.isHome) tab.pendingUrl = wv.url ?: tab.url.ifBlank { null }
        destroyWebView(wv); tab.webView = null; tab.wvVersion++
    }

    fun trim() { tabs.filter { it.id != currentId && it.webView != null }.forEach { discard(it) } }

    // ---------- التبويبات ----------
    fun newTab(url: String? = null, private: Boolean = false, activate: Boolean = true, parent: Long = -1): Tab {
        val t = Tab(nextId++, private); t.parentId = parent; t.desktop = app.prefs.desktopDefault
        tabs.add(t); if (activate) select(t.id)
        if (url != null) open(t, url)
        return t
    }

    fun select(id: Long) {
        val old = current
        if (old != null && old.id != id) { old.capture(); old.webView?.onPause() }
        currentId = id
        val t = current ?: return
        t.lastUsed = System.currentTimeMillis()
        if (!t.isHome || t.pendingUrl != null) { if (!t.crashed) ensureWebView(t) }
        t.webView?.onResume()
        val alive = tabs.filter { it.webView != null && it.id != id }
        if (alive.size > 5) alive.minByOrNull { it.lastUsed }?.let { discard(it) }
    }

    fun closeTab(id: Long) {
        val i = tabs.indexOfFirst { it.id == id }; if (i < 0) return
        val t = tabs[i]; val wasCurrent = t.id == currentId
        if (!t.isPrivate && !t.isHome) {
            val cu = t.webView?.url ?: t.pendingUrl ?: t.url
            if (cu.startsWith("http")) { closed.addLast(cu to t.desktop); if (closed.size > 15) closed.removeFirst() }
        }
        t.webView?.let { destroyWebView(it) }; t.webView = null
        tabs.removeAt(i)
        if (t.isPrivate && tabs.none { it.isPrivate }) deletePrivateData()
        if (tabs.isEmpty()) { newTab(); return }
        if (wasCurrent) select((tabs.firstOrNull { it.id == t.parentId } ?: tabs[minOf(i, tabs.size - 1)]).id)
    }

    /** إعادة فتح آخر تبويب مغلق (غير الخاص). */
    fun reopenClosed(): Boolean {
        val last = closed.removeLastOrNull() ?: return false
        val t = newTab(null); t.desktop = last.second; open(t, last.first)
        return true
    }

    fun closeAll(private: Boolean) {
        tabs.filter { it.isPrivate == private }.map { it.id }.forEach { closeTab(it) }
    }

    private fun deletePrivateData() {
        if (!privateIsolated) return
        Handler(Looper.getMainLooper()).postDelayed({ try { ProfileStore.getInstance().deleteProfile(PROFILE) } catch (_: Throwable) {} }, 1000)
    }

    // ---------- التنقل والفحص ----------
    fun open(tab: Tab, raw: String, engine: Engine? = null, type: String = "web") {
        val p = app.prefs; val e = engine ?: Engines.current(p); val q = raw.trim()
        if (q.isEmpty()) return
        val r = resolveInput(q, "\u0000%s")
        val url = if (r.startsWith("\u0000")) Engines.urlFor(e, type, q) else r
        if (gate(tab, url)) return
        load(tab, url)
    }

    fun load(tab: Tab, url: String) {
        val wv = ensureWebView(tab)
        tab.isHome = false; tab.error = null; tab.warning = null; tab.crashed = false
        tab.url = url; tab.pendingUrl = null; tab.pageHost = hostOf(url).ifEmpty { null }
        if (app.prefs.gpc && url.startsWith("http")) wv.loadUrl(url, mapOf("DNT" to "1", "Sec-GPC" to "1")) else wv.loadUrl(url)
    }

    fun reload(tab: Tab) {
        tab.crashed = false; tab.error = null
        val wv = tab.webView
        if (wv == null || wv.url == null) { val u = tab.pendingUrl ?: tab.url; if (u.isNotBlank()) load(tab, u) } else wv.reload()
    }

    fun gate(tab: Tab, url: String): Boolean {
        val p = app.prefs
        if (!url.startsWith("http")) return false
        val host = hostOf(url)
        if (host in tab.okHosts) return false
        if (!p.securityScan && !hostMatches(p.blocked, host)) return false
        val r = UrlSecurity.scan(url, p.trusted, p.blocked)
        if (r.verdict == Verdict.SAFE) return false
        raiseWarning(tab, url, "scan", r.verdict, r.reasons); return true
    }

    fun raiseWarning(tab: Tab, url: String, kind: String, v: Verdict, reasons: List<String>) {
        tab.warning = Warning(url, kind, v, reasons)
        Stats.threat()
        app.scope.launch(Dispatchers.IO) { app.db.threats().insert(ThreatEvent(url = url, level = kind + ":" + v.name, reason = reasons.joinToString("؛ "))) }
    }

    fun continueAnyway(tab: Tab, trust: Boolean) {
        val w = tab.warning ?: return; tab.warning = null
        val host = hostOf(w.url)
        if (w.kind == "ssl") tab.sslOk.add(host) else { tab.okHosts.add(host); if (trust) app.setPref(K.trusted, app.prefs.trusted + host) }
        load(tab, w.url)
    }

    fun backToSafety(tab: Tab) {
        val w = tab.warning ?: return; tab.warning = null
        if (w.kind != "scan" && w.kind != "redirect") {
            val wv = tab.webView
            if (wv != null && wv.canGoBack()) wv.goBack() else { tab.isHome = true; tab.url = "" }
        }
    }

    fun allowedFile(u: Uri): Boolean = u.path?.startsWith(java.io.File(app.filesDir, "offline").absolutePath) == true

    fun external(i: Intent) { try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); app.startActivity(i) } catch (_: Exception) {} }

    fun goBack(): Boolean {
        val t = current ?: return false
        if (t.warning != null) { t.warning = null; return true }
        if (t.isHome) {
            val u = t.webView?.url
            if (u != null && u != "about:blank") { t.isHome = false; t.url = u; return true }
            return false
        }
        val wv = t.webView
        if (wv != null && wv.canGoBack()) { wv.goBack(); return true }
        if (t.parentId >= 0 && tabs.any { it.id == t.parentId }) { val pid = t.parentId; closeTab(t.id); select(pid); return true }
        return false
    }

    fun goHome(tab: Tab) { tab.isHome = true; tab.title = ""; tab.error = null; tab.warning = null }

    fun toggleDesktop(tab: Tab) {
        tab.desktop = !tab.desktop
        tab.webView?.let { applySettings(it, tab); it.reload() }
    }

    fun toggleDarkWeb(tab: Tab) {
        tab.darkWeb = !tab.darkWeb
        tab.webView?.evaluateJavascript(if (tab.darkWeb) DARK_ON_JS else DARK_OFF_JS, null)
    }

    // ---------- أدوات الصفحة ----------
    fun evalRaw(tab: Tab, js: String, cb: (String?) -> Unit) { tab.webView?.evaluateJavascript(js) { cb(it) } ?: cb(null) }
    fun pageText(tab: Tab, max: Int = 12000, cb: (String) -> Unit) {
        val wv = tab.webView ?: return cb("")
        wv.evaluateJavascript("(document.body?document.body.innerText:'').substring(0,$max)") { cb(jsString(it)) }
    }

    fun openReader(tab: Tab) {
        evalRaw(tab, Reader.JS) { r ->
            val a = Reader.parse(jsString(r))
            if (a == null || a.items.isEmpty()) toast(tr("لم أجد مقالاً قابلاً للقراءة في هذه الصفحة", "No readable article found"))
            else { article = a; com.zerodev.zerobrowser.ui.Nav.go("reader") }
        }
    }

    // ---------- التنزيل ----------
    private fun onDownload(tab: Tab, url: String, ua: String?, cd: String?, mime: String?, len: Long) {
        if (url.startsWith("blob:") || url.startsWith("data:")) {
            toast(tr("تنزيلات blob/data غير مدعومة حالياً", "blob/data downloads are not supported yet")); return
        }
        val name = URLUtil.guessFileName(url, cd, mime)
        dlRequest = DlRequest(url, ua ?: mobileUa, cd, mime, len, tab.webView?.url ?: tab.url, name, CookieManager.getInstance().getCookie(url))
    }

    // ---------- الأذونات ----------
    fun askSite(host: String, kinds: List<String>, decision: (Boolean) -> Unit) {
        val saved = kinds.map { SitePerms.get(host, it) }
        if (saved.all { it == "allow" }) { decision(true); return }
        if (saved.any { it == "deny" }) { decision(false); return }
        if (sitePrompt != null) { decision(false); return }
        sitePrompt = SitePrompt(host, kinds) { allow, remember ->
            sitePrompt = null
            if (remember) kinds.forEach { SitePerms.set(host, it, if (allow) "allow" else "deny") }
            decision(allow)
        }
    }

    fun showCustomView(v: View, cb: WebChromeClient.CustomViewCallback) { customCb = cb; customView = v }
    fun hideCustomView() { customCb?.onCustomViewHidden(); customCb = null; customView = null }

    // ---------- كلمات المرور ----------
    fun offerPassword(tab: Tab, user: String, pass: String) {
        if (tab.isPrivate || pass.isBlank()) return
        val host = hostOf(tab.webView?.url ?: tab.url); if (host.isEmpty()) return
        app.scope.launch {
            val ex = withContext(Dispatchers.IO) { app.db.passwords().forHost(host) }
            val same = ex.firstOrNull { it.username == user }
            if (same != null && runCatching { Crypto.dec(same.cipher) }.getOrNull() == pass) return@launch
            pwOffer = PwOffer(host, user, pass)
        }
    }

    fun savePassword(o: PwOffer) {
        app.scope.launch(Dispatchers.IO) {
            val ex = app.db.passwords().forHost(o.host).firstOrNull { it.username == o.user }
            val c = Crypto.enc(o.pass)
            if (ex != null) app.db.passwords().update(ex.copy(cipher = c)) else app.db.passwords().insert(PasswordEntry(host = o.host, username = o.user, cipher = c))
            toast(tr("تم حفظ كلمة المرور", "Password saved"))
        }
    }

    fun fill(tab: Tab, user: String, pass: String) {
        val js = "(function(u,p){function set(el,v){var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;d.call(el,v);" +
            "el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}" +
            "var pw=document.querySelector('input[type=password]');if(!pw)return;" +
            "var us=document.querySelector('input[type=email],input[autocomplete=username],input[type=text],input[type=tel]');" +
            "if(us)set(us,u);set(pw,p);})(${JSONObject.quote(user)},${JSONObject.quote(pass)})"
        tab.webView?.evaluateJavascript(js, null)
    }

    // ---------- بيانات ----------
    fun clearData(history: Boolean, cookies: Boolean, cache: Boolean, storage: Boolean) {
        if (history) app.scope.launch(Dispatchers.IO) { app.db.history().clear() }
        if (cookies) { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush() }
        if (cache) { tabs.forEach { it.webView?.clearCache(true) }; try { WebView(app).apply { clearCache(true); destroy() } } catch (_: Throwable) {} }
        if (storage) { WebStorage.getInstance().deleteAllData(); WebViewDatabase.getInstance(app).clearHttpAuthUsernamePassword() }
    }

    fun clearSite(host: String) {
        val cm = CookieManager.getInstance()
        val domains = ArrayList<String>().also { var h = host; while (h.contains('.')) { it.add(h); h = h.substringAfter('.') } }
        for (base in listOf("https://$host/", "http://$host/")) {
            cm.getCookie(base)?.split(';')?.map { it.substringBefore('=').trim() }?.filter { it.isNotEmpty() }?.forEach { n ->
                cm.setCookie(base, "$n=; Max-Age=0; Path=/")
                domains.forEach { d -> cm.setCookie(base, "$n=; Max-Age=0; Path=/; Domain=$d") }
            }
        }
        cm.flush()
        WebStorage.getInstance().deleteOrigin("https://$host"); WebStorage.getInstance().deleteOrigin("http://$host")
        app.scope.launch(Dispatchers.IO) { app.db.history().deleteHost(host) }
    }

    // ---------- دورة الحياة ----------
    fun onPause() { current?.webView?.let { it.onPause(); it.pauseTimers() }; saveSession(); Stats.updateData(); Stats.flush() }
    fun onResume() { current?.webView?.let { it.resumeTimers(); it.onResume() } }

    fun saveSession() {
        val a = JSONArray(); var idx = 0; var i = 0
        for (t in tabs) {
            if (t.isPrivate) continue
            a.put(JSONObject().put("u", if (t.isHome) "" else (t.webView?.url ?: t.pendingUrl ?: t.url)).put("t", t.title).put("d", t.desktop))
            if (t.id == currentId) idx = i; i++
        }
        sp.edit().putString("tabs", a.toString()).putInt("cur", idx).apply()
    }

    fun restoreSession() {
        if (tabs.isNotEmpty()) return
        try {
            val a = JSONArray(sp.getString("tabs", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val t = Tab(nextId++, false); t.desktop = o.optBoolean("d")
                val u = o.optString("u")
                if (u.isNotEmpty()) { t.isHome = false; t.pendingUrl = u; t.url = u; t.title = o.optString("t") }
                tabs.add(t)
            }
            if (tabs.isNotEmpty()) select(tabs[sp.getInt("cur", 0).coerceIn(0, tabs.size - 1)].id)
        } catch (_: Exception) {}
        if (tabs.isEmpty()) newTab()
    }

    fun detachActivity() { tabs.forEach { (it.webView?.context as? MutableContextWrapper)?.baseContext = app } }
}
