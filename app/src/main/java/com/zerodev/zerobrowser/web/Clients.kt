package com.zerodev.zerobrowser.web

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.view.View
import android.webkit.*
import androidx.annotation.RequiresApi
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.data.HistoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

class ZeroClient(private val tm: TabManager, private val tab: Tab) : WebViewClient() {
    private val app get() = ZeroApp.instance
    private var lastRec = ""

    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
        val u = r.url; val scheme = u.scheme?.lowercase() ?: ""
        return when (scheme) {
            "http", "https" -> {
                if (r.isForMainFrame) {
                    if (!r.hasGesture()) {
                        val n = System.currentTimeMillis(); tab.navTimes.addLast(n)
                        while (tab.navTimes.isNotEmpty() && n - tab.navTimes.first() > 4000) tab.navTimes.removeFirst()
                        if (tab.navTimes.size >= 6) {
                            tab.navTimes.clear()
                            tm.raiseWarning(tab, u.toString(), "redirect", Verdict.WARN,
                                listOf(tr("إعادة توجيه متكررة بشكل غير طبيعي", "Unusual repeated redirects")))
                            return true
                        }
                    } else tab.navTimes.clear()
                    if (tm.gate(tab, u.toString())) return true
                }
                false
            }
            "tel", "mailto", "sms", "smsto", "geo" -> { tm.external(Intent(Intent.ACTION_VIEW, u)); true }
            "intent" -> {
                try {
                    val fb = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
                    if (fb != null && fb.startsWith("http")) v.loadUrl(fb)
                } catch (_: Exception) {}
                true
            }
            "file" -> !tm.allowedFile(u)
            else -> true
        }
    }

    override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
        val kind = AdBlock.check(r.url, tab.pageHost, r.isForMainFrame) ?: return null
        Stats.blocked(kind == AdBlock.Kind.TRACKER, r.url.host.orEmpty(), tab.pageHost)
        return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }

    override fun onPageStarted(v: WebView, url: String, fav: Bitmap?) {
        tab.url = url; tab.progress = 0; tab.error = null; tab.isHome = false
        tab.pageHost = hostOf(url).ifEmpty { null }
        tab.secure = url.startsWith("https://") || url.startsWith("file:")
        tab.favicon = null; tab.canBack = v.canGoBack(); tab.canForward = v.canGoForward()
        if (url.startsWith("http") && app.prefs.gpc)
            v.evaluateJavascript("try{Object.defineProperty(navigator,'globalPrivacyControl',{value:true});Object.defineProperty(navigator,'doNotTrack',{value:'1'})}catch(e){}", null)
    }

    override fun onPageFinished(v: WebView, url: String) {
        tab.progress = 100; tab.canBack = v.canGoBack(); tab.canForward = v.canGoForward()
        v.title?.let { if (it.isNotBlank()) tab.title = it }
        if (url.startsWith("http")) {
            AdBlock.cosmeticJs(tab.pageHost)?.let { v.evaluateJavascript(it, null) }
            if (tab.darkWeb) v.evaluateJavascript(DARK_ON_JS, null)
            if (!tab.isPrivate) v.evaluateJavascript(PW_CAPTURE_JS, null)
            Extensions.run(v, url)
            if (!tab.isPrivate && app.prefs.saveHistory && url != lastRec) {
                lastRec = url; val t = (v.title ?: "").ifBlank { url }
                app.scope.launch(Dispatchers.IO) { app.db.history().insert(HistoryItem(title = t, url = url)) }
            }
        }
    }

    override fun doUpdateVisitedHistory(v: WebView, url: String, isReload: Boolean) {
        tab.url = url; tab.canBack = v.canGoBack(); tab.canForward = v.canGoForward()
    }

    override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
        val host = hostOf(e.url)
        if (host in tab.sslOk) { h.proceed(); return }
        h.cancel()
        if (host == tab.pageHost) {
            tab.secure = false
            val why = when (e.primaryError) {
                SslError.SSL_UNTRUSTED -> tr("شهادة الأمان غير صادرة من جهة موثوقة", "Certificate is not from a trusted authority")
                SslError.SSL_EXPIRED -> tr("شهادة الأمان منتهية الصلاحية", "Certificate has expired")
                SslError.SSL_IDMISMATCH -> tr("شهادة الأمان لا تطابق اسم الموقع", "Certificate does not match the site name")
                SslError.SSL_NOTYETVALID -> tr("شهادة الأمان غير سارية بعد", "Certificate is not yet valid")
                else -> tr("خطأ في شهادة الأمان", "Certificate error")
            }
            tm.raiseWarning(tab, e.url, "ssl", Verdict.BLOCK, listOf(why, tr("الاتصال غير آمن وقد تُسرق بياناتك", "The connection is not secure and your data may be stolen")))
        }
    }

    override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
        if (r.isForMainFrame && e.errorCode != WebViewClient.ERROR_UNSUPPORTED_SCHEME && tab.warning == null) tab.error = e.description?.toString().orEmpty().ifBlank { "error" }
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    override fun onSafeBrowsingHit(v: WebView, r: WebResourceRequest, threatType: Int, cb: SafeBrowsingResponse) {
        cb.backToSafety(true)
        tm.raiseWarning(tab, r.url.toString(), "safebrowsing", Verdict.BLOCK,
            listOf(tr("حظرت خدمة التصفح الآمن (Safe Browsing) هذه الصفحة لأنها خطيرة (تصيّد أو برمجيات خبيثة)", "Blocked by Safe Browsing: phishing or malware")))
    }

    override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
        tab.crashed = true; tab.error = tr("توقفت الصفحة (نقص ذاكرة أو عطل). اضغط إعادة المحاولة.", "The page crashed. Tap retry.")
        tm.discard(tab); return true
    }
}

class ZeroChrome(private val tm: TabManager, private val tab: Tab) : WebChromeClient() {
    private val app get() = ZeroApp.instance

    override fun onProgressChanged(v: WebView, p: Int) { tab.progress = p }
    override fun onReceivedTitle(v: WebView, t: String?) { if (!t.isNullOrBlank()) tab.title = t }
    override fun onReceivedIcon(v: WebView, i: Bitmap?) { tab.favicon = i }

    override fun onCreateWindow(v: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
        if (!isUserGesture && app.prefs.blockPopups) { Stats.popup(); return false }
        val t = tm.newTab(null, tab.isPrivate, true, tab.id); t.isHome = false
        val nv = tm.ensureWebView(t)
        (resultMsg.obj as WebView.WebViewTransport).webView = nv; resultMsg.sendToTarget()
        return true
    }
    override fun onCloseWindow(w: WebView?) { tm.closeTab(tab.id) }

    override fun onJsAlert(v: WebView, url: String?, m: String, r: JsResult): Boolean {
        if (tm.jsDialog != null) { r.cancel(); return true }
        tm.jsDialog = JsDlg("alert", m, null, r, null); return true
    }
    override fun onJsConfirm(v: WebView, url: String?, m: String, r: JsResult): Boolean {
        if (tm.jsDialog != null) { r.cancel(); return true }
        tm.jsDialog = JsDlg("confirm", m, null, r, null); return true
    }
    override fun onJsPrompt(v: WebView, url: String?, m: String, def: String?, r: JsPromptResult): Boolean {
        if (tm.jsDialog != null) { r.cancel(); return true }
        tm.jsDialog = JsDlg("prompt", m, def, null, r); return true
    }

    override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
        tm.fileCallback?.onReceiveValue(null); tm.fileCallback = cb
        val a = tm.activity
        if (a == null) { tm.fileCallback = null; cb.onReceiveValue(null); return true }
        return try { a.fileChooser.launch(p.createIntent()); true } catch (e: Exception) { tm.fileCallback = null; cb.onReceiveValue(null); true }
    }

    override fun onPermissionRequest(req: PermissionRequest) {
        val host = req.origin.host.orEmpty()
        val kinds = ArrayList<String>(); val perms = ArrayList<String>(); val grant = ArrayList<String>()
        for (r in req.resources) when (r) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> { kinds.add("camera"); perms.add(Manifest.permission.CAMERA); grant.add(r) }
            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> { kinds.add("mic"); perms.add(Manifest.permission.RECORD_AUDIO); grant.add(r) }
        }
        if (grant.isEmpty()) { req.deny(); return }
        tm.askSite(host, kinds) { allow ->
            val a = tm.activity
            if (!allow || a == null) req.deny()
            else a.requestPerms(perms.toTypedArray(), true) { ok -> if (ok) req.grant(grant.toTypedArray()) else req.deny() }
        }
    }

    override fun onGeolocationPermissionsShowPrompt(origin: String, cb: GeolocationPermissions.Callback) {
        tm.askSite(hostOf(origin), listOf("location")) { allow ->
            val a = tm.activity
            if (!allow || a == null) cb.invoke(origin, false, false)
            else a.requestPerms(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), false) { ok -> cb.invoke(origin, ok, false) }
        }
    }

    override fun onShowCustomView(v: View, cb: CustomViewCallback) { tm.showCustomView(v, cb) }
    override fun onHideCustomView() { tm.hideCustomView() }
}

const val PW_CAPTURE_JS = "(function(){if(window.__zpw)return;window.__zpw=1;function grab(f){var p=f.querySelector('input[type=password]');" +
    "if(!p||!p.value)return;var u=f.querySelector('input[type=email],input[type=text],input[type=tel],input:not([type])');" +
    "try{ZeroPw.save(u?u.value:'',p.value);}catch(e){}}" +
    "document.addEventListener('submit',function(e){grab(e.target)},true);" +
    "document.addEventListener('click',function(e){var b=e.target.closest&&e.target.closest('button,input[type=submit]');if(b&&b.form)grab(b.form)},true);})();"
