package com.zerodev.zerobrowser.ui

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.Settings
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zerodev.zerobrowser.MainActivity
import com.zerodev.zerobrowser.R
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.data.*
import com.zerodev.zerobrowser.web.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(act: MainActivity) {
    val app = ZeroApp.instance; val tm = app.tabs
    val tab = tm.current ?: return
    var editing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf(false) }
    var site by remember { mutableStateOf(false) }
    var fillList by remember { mutableStateOf<List<PasswordEntry>?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler(enabled = Nav.stack.isEmpty()) {
        when {
            tm.customView != null -> tm.hideCustomView()
            editing -> editing = false
            menu -> menu = false
            find -> { find = false; tab.webView?.clearMatches() }
            site -> site = false
            else -> if (!tm.goBack()) act.moveTaskToBack(true)
        }
    }
    LaunchedEffect(tab.isPrivate) {
        if (tab.isPrivate) act.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else act.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    Column(Modifier.fillMaxSize().zeroBg().systemBarsPadding()) {
        TopBar(tab, onEdit = { editing = true }, onSite = { site = true })
        if (tab.progress in 1..99 && !tab.isHome) LinearProgressIndicator(progress = { tab.progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp), color = Gold)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (tab.isHome) HomeScreen(act, tab, onEdit = { editing = true })
            else if (!tab.crashed) WebContent(act, tab)
            tab.error?.let { ErrorOverlay(tab) }
            tab.warning?.let { WarningOverlay(tab) }
        }
        if (find) FindBar(tab) { find = false }
        BottomBar(tab, onMenu = { menu = true })
    }

    if (editing) AddressEditor(act, tab) { editing = false }
    if (site) SiteDialog(tab) { site = false }

    fillList?.let { l ->
        AlertDialog(onDismissRequest = { fillList = null }, title = { Text(t("اختر الحساب", "Choose account")) },
            text = { Column { l.forEach { e -> ClickRow(e.username.ifBlank { e.host }) {
                runCatching { Crypto.dec(e.cipher) }.getOrNull()?.let { tm.fill(tab, e.username, it) }; fillList = null } } } },
            confirmButton = {}, dismissButton = { TextButton(onClick = { fillList = null }) { Text(t("إلغاء", "Cancel")) } })
    }

    if (menu) {
        val url = tab.webView?.url ?: tab.url
        val close = { menu = false }
        fun share() { act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null)) }
        val scan = rememberQr { tm.open(tab, it) }
        val items = listOf(
            MI(Icons.Default.Add, t("تبويب جديد", "New tab")) { tm.newTab(); close() },
            MI(Icons.Default.Lock, t("تبويب خاص", "Private tab")) { tm.newTab(private = true); close() },
            MI(Icons.Default.Star, t("حفظ في المفضلة", "Bookmark")) {
                close()
                if (!tab.isHome) scope.launch(Dispatchers.IO) {
                    val ex = app.db.bookmarks().byUrl(url)
                    if (ex != null) { app.db.bookmarks().delete(ex.id); toast(tr("أُزيلت من المفضلة", "Removed from bookmarks")) }
                    else { app.db.bookmarks().insert(Bookmark(title = tab.title.ifBlank { url }, url = url)); toast(tr("أُضيفت إلى المفضلة", "Bookmarked")) }
                }
            },
            MI(Icons.Default.Bookmarks, t("المفضلة", "Bookmarks")) { close(); Nav.go("bookmarks") },
            MI(Icons.Default.History, t("السجل", "History")) { close(); Nav.go("history") },
            MI(Icons.Default.Download, t("التنزيلات", "Downloads")) { close(); Nav.go("downloads") },
            MI(Icons.Default.Share, t("مشاركة", "Share")) { close(); if (!tab.isHome) share() },
            MI(Icons.Default.FindInPage, t("بحث في الصفحة", "Find in page")) { close(); if (!tab.isHome) find = true },
            MI(Icons.Default.Computer, if (tab.desktop) t("نسخة الجوال", "Mobile site") else t("نسخة سطح المكتب", "Desktop site")) { close(); tm.toggleDesktop(tab) },
            MI(Icons.Default.CloudOff, t("حفظ دون اتصال", "Save offline")) { close(); Offline.save(tab) },
            MI(Icons.Default.PictureAsPdf, t("طباعة / PDF", "Print / PDF")) {
                close(); val wv = tab.webView
                if (wv != null && !tab.isHome) { val n = tab.title.ifBlank { "page" }
                    (act.getSystemService(Context.PRINT_SERVICE) as PrintManager).print(n, wv.createPrintDocumentAdapter(n), PrintAttributes.Builder().build()) }
            },
            MI(Icons.Default.Description, t("وضع القراءة", "Reader")) { close(); if (!tab.isHome) tm.openReader(tab) },
            MI(Icons.Default.Translate, t("ترجمة الصفحة", "Translate")) {
                close(); if (!tab.isHome && url.startsWith("http")) {
                    val lang = if (java.util.Locale.getDefault().language == "ar") "ar" else "en"
                    toast(tr("سيتم إرسال رابط الصفحة إلى Google Translate", "The page link will be sent to Google Translate"))
                    tm.open(tab, "https://translate.google.com/translate?sl=auto&tl=$lang&u=" + URLEncoder.encode(url, "UTF-8"))
                }
            },
            MI(Icons.Default.AutoAwesome, "ZERO AI") { close(); Nav.go("ai") },
            MI(Icons.Default.VpnKey, t("كلمات المرور", "Passwords")) { close(); Nav.go("passwords") },
            MI(Icons.Default.Check, t("ملء كلمة المرور", "Autofill")) {
                close(); val h = hostOf(url)
                if (!tab.isHome && h.isNotEmpty()) Auth.require(act, tr("ملء كلمة المرور", "Autofill")) {
                    scope.launch {
                        val l = withContext(Dispatchers.IO) { app.db.passwords().forHost(h) }
                        when { l.isEmpty() -> toast(tr("لا توجد كلمة مرور محفوظة لهذا الموقع", "No saved password for this site"))
                            l.size == 1 -> runCatching { Crypto.dec(l[0].cipher) }.getOrNull()?.let { tm.fill(tab, l[0].username, it) }
                            else -> fillList = l }
                    }
                }
            },
            MI(Icons.Default.CloudOff, t("الصفحات المحفوظة", "Offline pages")) { close(); Nav.go("offline") },
            MI(Icons.Default.Extension, t("الإضافات", "Extensions")) { close(); Nav.go("extensions") },
            MI(Icons.Default.Description, t("الملاحظات", "Notes")) { close(); Nav.go("notes") },
            MI(Icons.Default.Security, t("الخزنة", "Vault")) { close(); Nav.go("vault") },
            MI(Icons.Default.QrCodeScanner, t("مسح QR", "Scan QR")) { close(); scan() },
            MI(Icons.Default.QrCode, t("إنشاء QR", "Create QR")) { close(); Nav.go("qrgen", if (tab.isHome) "" else url) },
            MI(Icons.Default.Cast, t("إرسال/عرض", "Cast")) {
                close(); try { act.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) } catch (e: Exception) { if (!tab.isHome) share() }
            },
            MI(Icons.Default.Dashboard, t("لوحة ZERO", "Dashboard")) { close(); Nav.go("dashboard") },
            MI(Icons.Default.Delete, t("مسح البيانات", "Clear data")) { close(); Nav.go("clear") },
            MI(Icons.Default.Settings, t("الإعدادات", "Settings")) { close(); Nav.go("settings") },
        )
        ModalBottomSheet(onDismissRequest = { menu = false }, containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)) {
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.heightIn(max = 560.dp), contentPadding = PaddingValues(12.dp)) {
                items(items) { m ->
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { m.on() }.padding(vertical = 10.dp, horizontal = 2.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(46.dp).glass(CircleShape), contentAlignment = Alignment.Center) { Icon(m.icon, null, tint = Gold) }
                        Spacer(Modifier.height(6.dp))
                        Text(m.label, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

class MI(val icon: ImageVector, val label: String, val on: () -> Unit)

@Composable
private fun TopBar(tab: Tab, onEdit: () -> Unit, onSite: () -> Unit) {
    val tm = ZeroApp.instance.tabs
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(48.dp).glass(RoundedCornerShape(24.dp)).clickable(onClick = onEdit).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tab.isHome) Icon(Icons.Default.Search, null, tint = Gold, modifier = Modifier.size(20.dp))
            else Icon(if (tab.secure) Icons.Default.Lock else Icons.Default.Warning, null, tint = if (tab.secure) Gold else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp).clickable(onClick = onSite))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                val host = if (tab.url.startsWith("file:")) t("صفحة محفوظة", "Saved page") else hostOf(tab.url).removePrefix("www.").ifEmpty { tab.url }
                Text(if (tab.isHome) t("ابحث أو اكتب عنواناً", "Search or type a URL") else host, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                if (!tab.isHome && tab.title.isNotBlank()) Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!tab.isHome) {
                val loading = tab.progress in 1..99
                Icon(if (loading) Icons.Default.Close else Icons.Default.Refresh, null, Modifier.size(22.dp).clickable { if (loading) tab.webView?.stopLoading() else tm.reload(tab) })
            }
        }
        if (tab.isPrivate) { Spacer(Modifier.width(8.dp)); Icon(Icons.Default.Lock, t("خاص", "Private"), tint = Gold) }
    }
}

@Composable
private fun BottomBar(tab: Tab, onMenu: () -> Unit) {
    val tm = ZeroApp.instance.tabs
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).glass(RoundedCornerShape(30.dp)), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { tm.goBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("رجوع", "Back")) }
        IconButton(onClick = { tab.webView?.goForward() }, enabled = tab.canForward) { Icon(Icons.AutoMirrored.Filled.ArrowForward, t("تقدم", "Forward")) }
        IconButton(onClick = { tm.goHome(tab) }) { Icon(Icons.Default.Home, t("الرئيسية", "Home")) }
        IconButton(onClick = { tab.capture(); Nav.go("tabs") }) {
            Box(Modifier.size(26.dp).border(2.dp, MaterialTheme.colorScheme.onBackground, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                Text("${tm.tabs.size}", fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
        }
        IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, t("القائمة", "Menu")) }
    }
}

@Composable
private fun WebContent(act: MainActivity, tab: Tab) {
    val tm = ZeroApp.instance.tabs
    key(tab.id, tab.wvVersion) {
        AndroidView(factory = { FrameLayout(it) }, modifier = Modifier.fillMaxSize(), update = { f ->
            val wv = tab.webView ?: tm.ensureWebView(tab)
            (wv.context as? MutableContextWrapper)?.baseContext = act
            if (f.childCount != 1 || f.getChildAt(0) !== wv) {
                f.removeAllViews(); (wv.parent as? ViewGroup)?.removeView(wv)
                f.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        })
    }
}

@Composable
private fun ErrorOverlay(tab: Tab) {
    val tm = ZeroApp.instance.tabs
    Column(Modifier.fillMaxSize().zeroBg().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.CloudOff, null, tint = Gold, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(t("تعذر تحميل الصفحة", "Can't load the page"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        Text(tab.error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
        Spacer(Modifier.height(12.dp))
        GoldButton(t("إعادة المحاولة", "Retry")) { tm.reload(tab) }
        TextButton(onClick = { Nav.go("offline") }) { Text(t("عرض الصفحات المحفوظة دون اتصال", "Open saved offline pages"), color = Gold) }
    }
}

@Composable
private fun WarningOverlay(tab: Tab) {
    val tm = ZeroApp.instance.tabs; val w = tab.warning ?: return
    Column(Modifier.fillMaxSize().background(Color(0xFF2A0A0A)).padding(24.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Icon(Icons.Default.Warning, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(80.dp))
        Text(if (w.verdict == Verdict.BLOCK) t("موقع خطير", "Dangerous site") else t("تحذير أمني", "Security warning"),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
        Text(w.url, color = Color(0xFFFFB4B4), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.padding(8.dp))
        Column(Modifier.fillMaxWidth().glass().padding(14.dp)) { w.reasons.forEach { Text("• $it", color = Color.White, modifier = Modifier.padding(vertical = 2.dp)) } }
        Spacer(Modifier.height(20.dp))
        GoldButton(t("العودة إلى بر الأمان", "Back to safety"), Modifier.fillMaxWidth().height(52.dp)) { tm.backToSafety(tab) }
        if (w.kind != "safebrowsing") {
            TextButton(onClick = { tm.continueAnyway(tab, false) }) { Text(t("المتابعة رغم التحذير (غير مستحسن)", "Continue anyway (not recommended)"), color = Color(0xFFFF8A8A)) }
            if (w.kind == "scan") TextButton(onClick = { tm.continueAnyway(tab, true) }) { Text(t("أثق بهذا الموقع دائماً", "Always trust this site"), color = Color.White.copy(alpha = 0.7f)) }
        }
    }
}

@Composable
private fun FindBar(tab: Tab, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().imePadding().padding(horizontal = 10.dp, vertical = 4.dp).glass(RoundedCornerShape(20.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(q, { q = it; tab.webView?.findAllAsync(it) }, singleLine = true, modifier = Modifier.weight(1f).padding(vertical = 4.dp),
            placeholder = { Text(t("بحث في الصفحة", "Find in page")) })
        IconButton(onClick = { tab.webView?.findNext(false) }) { Icon(Icons.Default.KeyboardArrowUp, null) }
        IconButton(onClick = { tab.webView?.findNext(true) }) { Icon(Icons.Default.KeyboardArrowDown, null) }
        IconButton(onClick = { tab.webView?.clearMatches(); onClose() }) { Icon(Icons.Default.Close, null) }
    }
}

@Composable
private fun SiteDialog(tab: Tab, onClose: () -> Unit) {
    val app = ZeroApp.instance; val tm = app.tabs; val prefs by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    val host = hostOf(tab.webView?.url ?: tab.url)
    val cert = tab.webView?.certificate
    AlertDialog(onDismissRequest = onClose, title = { Text(host.ifEmpty { t("الموقع", "Site") }, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(if (tab.secure) t("🔒 الاتصال مشفّر (HTTPS)", "🔒 Connection is encrypted (HTTPS)") else t("⚠ الاتصال غير مشفّر أو غير موثوق", "⚠ Connection is not encrypted or not trusted"),
                    fontWeight = FontWeight.Bold)
                if (cert != null) Text(t("الشهادة صادرة من: ", "Issued by: ") + (cert.issuedBy?.cName ?: cert.issuedBy?.oName ?: "?") + "\n" +
                    t("صالحة حتى: ", "Valid until: ") + (cert.validNotAfterDate?.let { fmtDate(it.time) } ?: "?"), style = MaterialTheme.typography.bodySmall)
                if (host.isNotEmpty()) {
                    SwitchRow(t("حظر الإعلانات في هذا الموقع", "Ad blocking on this site"), null, host !in prefs.adOff) { on ->
                        app.setPref(K.adOff, if (on) prefs.adOff - host else prefs.adOff + host); tab.webView?.reload() }
                    SwitchRow(t("الوثوق بالموقع (تخطّي الفحص)", "Trust site (skip scan)"), null, host in prefs.trusted) { on ->
                        app.setPref(K.trusted, if (on) prefs.trusted + host else prefs.trusted - host) }
                    SwitchRow(t("حظر هذا الموقع", "Block this site"), null, host in prefs.blocked) { on ->
                        app.setPref(K.blocked, if (on) prefs.blocked + host else prefs.blocked - host) }
                    ClickRow(t("حذف كوكيز وبيانات الموقع", "Clear cookies & site data"), null, Icons.Default.Delete) { tm.clearSite(host); toast(tr("تم الحذف", "Cleared")); onClose() }
                }
                ClickRow(t("أذونات المواقع المحفوظة", "Saved site permissions"), null, Icons.Default.Security) { onClose(); Nav.go("siteperms") }
            }
        }, confirmButton = { TextButton(onClick = onClose) { Text(t("إغلاق", "Close"), color = Gold) } })
}

// ---------------- الشاشة الرئيسية ----------------
private val defaultShortcuts = listOf("YouTube" to "https://m.youtube.com", "Wikipedia" to "https://ar.wikipedia.org", "Facebook" to "https://m.facebook.com",
    "X" to "https://x.com", "Amazon" to "https://www.amazon.com", "GitHub" to "https://github.com", "Reddit" to "https://www.reddit.com", "Gmail" to "https://mail.google.com")

@Composable
private fun HomeScreen(act: MainActivity, tab: Tab, onEdit: () -> Unit) {
    val app = ZeroApp.instance; val tm = app.tabs
    val prefs by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    val top by app.db.history().top().collectAsState(emptyList())
    val favs by app.db.bookmarks().all().collectAsState(emptyList())
    val recent by app.db.history().recent().collectAsState(emptyList())
    val stats by Stats.flow.collectAsState()
    var news by remember { mutableStateOf<List<News.Item>>(emptyList()) }
    var engDlg by remember { mutableStateOf(false) }
    LaunchedEffect(prefs.newsEnabled, prefs.newsUrl) { news = if (prefs.newsEnabled) News.fetch(prefs.newsUrl) else emptyList() }
    val voice = rememberVoice { tm.open(tab, it) }
    val qr = rememberQr { tm.open(tab, it) }
    val eng = Engines.current(prefs)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Image(painterResource(R.drawable.logo), null, Modifier.size(140.dp).clip(RoundedCornerShape(28.dp))) }
        item {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(54.dp).glass(RoundedCornerShape(27.dp)).clickable(onClick = onEdit).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, tint = Gold)
                Text(t("ابحث أو اكتب عنواناً", "Search or type a URL"), Modifier.weight(1f).padding(horizontal = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = voice) { Icon(Icons.Default.Mic, t("بحث صوتي", "Voice search")) }
                IconButton(onClick = qr) { Icon(Icons.Default.QrCodeScanner, t("مسح QR", "Scan QR")) }
            }
            TextButton(onClick = { engDlg = true }) { Text(t("محرك البحث: ", "Search engine: ") + eng.name, color = Gold) }
        }
        if (tab.isPrivate) {
            item {
                Column(Modifier.fillMaxWidth().glass().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Lock, null, tint = Gold, modifier = Modifier.size(40.dp))
                    Text(t("أنت في التصفح الخاص", "You are in private browsing"), fontWeight = FontWeight.Black)
                    Text(t("لا يُحفظ السجل ولا كلمات المرور، ويُمنع أخذ لقطات الشاشة. تُحذف بيانات هذه التبويبات عند إغلاقها" +
                        (if (tm.privateIsolated) "." else " (على هذا الجهاز قد تُشارَك الكوكيز مع التبويبات العادية بسبب إصدار WebView)."),
                        "History and passwords are not saved and screenshots are blocked. Data is deleted when private tabs close" +
                            (if (tm.privateIsolated) "." else " (on this device cookies may be shared with normal tabs due to the WebView version).")),
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
        } else {
            item {
                Spacer(Modifier.height(10.dp))
                val list = (top.filter { it.url.startsWith("http") }.take(4).map { (it.title.ifBlank { hostOf(it.url) }) to it.url } + defaultShortcuts).distinctBy { hostOf(it.second) }.take(8)
                list.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { (n, u) -> Column(Modifier.width(72.dp).clip(RoundedCornerShape(14.dp)).clickable { tm.open(tab, u) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(52.dp).glass(CircleShape), contentAlignment = Alignment.Center) { Text(n.take(1).uppercase(), fontWeight = FontWeight.Black, color = Gold, fontSize = 20.sp) }
                            Text(n, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } }
                    }
                }
            }
            item {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().glass().clickable { Nav.go("dashboard") }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, null, tint = Gold, modifier = Modifier.size(32.dp))
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(t("حماية ZERO نشطة", "ZERO protection active"), fontWeight = FontWeight.Black)
                        Text(t("${stats.ads} إعلان · ${stats.trackers} متتبع · ${stats.threats} تحذير", "${stats.ads} ads · ${stats.trackers} trackers · ${stats.threats} warnings"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (favs.isNotEmpty()) {
                item { SectionTitle(t("المفضلة", "Favorites")) }
                item { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(favs.take(10)) { b ->
                    Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp).glass(RoundedCornerShape(16.dp)).clickable { tm.open(tab, b.url) }.padding(horizontal = 14.dp, vertical = 10.dp))
                } } }
            }
            val rec = recent.distinctBy { it.url }.take(5)
            if (rec.isNotEmpty()) {
                item { SectionTitle(t("زيارات أخيرة", "Recent")) }
                items(rec) { h -> Row(Modifier.fillMaxWidth().clickable { tm.open(tab, h.url) }.padding(vertical = 8.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, null, tint = Gold, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp))
                    Text(h.title.ifBlank { h.url }, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            }
            if (news.isNotEmpty()) {
                item { SectionTitle(t("الأخبار", "News")) }
                items(news) { n -> Text(n.title, Modifier.fillMaxWidth().padding(vertical = 4.dp).glass(RoundedCornerShape(16.dp)).clickable { tm.open(tab, n.link) }.padding(12.dp), maxLines = 3) }
            }
        }
    }
    if (engDlg) EngineDialog(prefs) { engDlg = false }
}

@Composable
fun EngineDialog(prefs: Prefs, onClose: () -> Unit) {
    val app = ZeroApp.instance
    var name by remember { mutableStateOf(prefs.customName) }; var url by remember { mutableStateOf(prefs.customUrl) }
    AlertDialog(onDismissRequest = onClose, title = { Text(t("محرك البحث", "Search engine"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Engines.choices(prefs).forEach { e ->
                    Row(Modifier.fillMaxWidth().clickable { app.setPref(K.engine, e.id); onClose() }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(prefs.engine == e.id, { app.setPref(K.engine, e.id); onClose() }); Text(e.name)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(t("إضافة محرك مخصص (استخدم %s مكان كلمة البحث)", "Custom engine (use %s for the query)"), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(name, { name = it }, label = { Text(t("الاسم", "Name")) }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("https://example.com/search?q=%s") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = {
            if (url.startsWith("https://") && url.contains("%s")) { app.setPref(K.customName, name); app.setPref(K.customUrl, url); app.setPref(K.engine, "custom"); onClose() }
            else toast(tr("الرابط يجب أن يبدأ بـ https:// ويحتوي %s", "URL must start with https:// and contain %s"))
        }) { Text(t("حفظ المخصص", "Save custom"), color = Gold) } },
        dismissButton = { TextButton(onClick = onClose) { Text(t("إغلاق", "Close")) } })
}

// ---------------- شريط العنوان الموحد ----------------
@Composable
private fun AddressEditor(act: MainActivity, tab: Tab, onClose: () -> Unit) {
    val app = ZeroApp.instance; val tm = app.tabs
    val prefs by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    val start = if (tab.isHome) "" else (tab.webView?.url ?: tab.url)
    var tf by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    var eng by remember { mutableStateOf(Engines.current(app.prefs)) }
    var type by remember { mutableStateOf("web") }
    var local by remember { mutableStateOf<List<String>>(emptyList()) }
    var remote by remember { mutableStateOf<List<String>>(emptyList()) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { fr.requestFocus() }
    LaunchedEffect(tf.text, eng.id) {
        val q = tf.text.trim()
        if (q.length < 2 || q == start) { local = emptyList(); remote = emptyList(); return@LaunchedEffect }
        local = withContext(Dispatchers.IO) {
            (app.db.history().search(q).map { it.url } + app.db.bookmarks().allOnce().filter { it.url.contains(q, true) || it.title.contains(q, true) }.map { it.url }).distinct().take(5)
        }
        delay(250)
        remote = if (prefs.suggestions) withContext(Dispatchers.IO) { Engines.suggest(app.http, eng, q) } else emptyList()
    }
    fun go(s: String) { tm.open(tab, s, eng, type); onClose() }
    val voice = rememberVoice { go(it) }
    val qr = rememberQr { tm.open(tab, it); onClose() }

    Column(Modifier.fillMaxSize().zeroBg().systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(tf, { tf = it }, modifier = Modifier.weight(1f).focusRequester(fr), singleLine = true, shape = RoundedCornerShape(26.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri), keyboardActions = KeyboardActions(onGo = { go(tf.text) }),
                placeholder = { Text(t("ابحث أو اكتب عنواناً", "Search or type a URL")) },
                trailingIcon = { if (tf.text.isNotEmpty()) IconButton(onClick = { tf = TextFieldValue("") }) { Icon(Icons.Default.Close, null) } })
            IconButton(onClick = voice) { Icon(Icons.Default.Mic, null) }
            IconButton(onClick = qr) { Icon(Icons.Default.QrCodeScanner, null) }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(Engines.choices(prefs)) { e -> Chip(e.name, eng.id == e.id) { eng = e; if (type != "web" && e.images == null) type = "web" } }
        }
        if (eng.images != null) Row(Modifier.padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(t("ويب", "Web"), type == "web") { type = "web" }; Chip(t("صور", "Images"), type == "images") { type = "images" }
            Chip(t("فيديو", "Videos"), type == "videos") { type = "videos" }; Chip(t("أخبار", "News"), type == "news") { type = "news" }
        }
        if (eng.id != prefs.engine && eng.id != "custom") TextButton(onClick = { app.setPref(K.engine, eng.id); toast(tr("تم تعيينه كمحرك افتراضي", "Set as default")) }) {
            Text(t("تعيين ${eng.name} كمحرك افتراضي", "Make ${eng.name} default"), color = Gold) }
        LazyColumn(Modifier.weight(1f)) {
            items(local) { s -> SugRow(Icons.Default.History, s, { go(s) }) { tf = TextFieldValue(s, TextRange(s.length)) } }
            items(remote) { s -> SugRow(Icons.Default.Search, s, { go(s) }) { tf = TextFieldValue(s, TextRange(s.length)) } }
        }
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(t("إلغاء", "Cancel")) }
    }
    BackHandler { onClose() }
}

@Composable
private fun SugRow(icon: ImageVector, s: String, onClick: () -> Unit, onFill: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Gold, modifier = Modifier.size(20.dp))
        Text(s, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.Default.Edit, null, Modifier.size(18.dp).clickable(onClick = onFill))
    }
}

// ---------------- شاشة التبويبات ----------------
@Composable
fun TabsScreen() {
    val tm = ZeroApp.instance.tabs
    var priv by remember { mutableStateOf(tm.current?.isPrivate == true) }
    val list = tm.tabs.filter { it.isPrivate == priv }
    Screen(t("التبويبات", "Tabs"), actions = {
        TextButton(onClick = { tm.closeAll(priv); if (tm.tabs.none { it.isPrivate == priv } ) { if (tm.current == null || tm.current?.isPrivate == priv) tm.newTab(private = priv) }; Nav.back() }) { Text(t("إغلاق الكل", "Close all"), color = Gold) }
        IconButton(onClick = { tm.newTab(private = priv); Nav.back() }) { Icon(Icons.Default.Add, null) }
    }) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(t("عادية (${tm.tabs.count { !it.isPrivate }})", "Normal (${tm.tabs.count { !it.isPrivate }})"), !priv) { priv = false }
            Chip(t("خاصة (${tm.tabs.count { it.isPrivate }})", "Private (${tm.tabs.count { it.isPrivate }})"), priv) { priv = true }
        }
        if (list.isEmpty()) Empty(t("لا توجد تبويبات", "No tabs"), Icons.Default.Tab)
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { t0 ->
                Column(Modifier.glass().border(if (t0.id == tm.currentId) 2.dp else 0.dp, Gold, RoundedCornerShape(22.dp)).clickable { tm.select(t0.id); Nav.back() }) {
                    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t0.title.ifBlank { if (t0.isHome) t("تبويب جديد", "New tab") else t0.url }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { tm.closeTab(t0.id) }, Modifier.size(34.dp)) { Icon(Icons.Default.Close, null, Modifier.size(16.dp)) }
                    }
                    Box(Modifier.fillMaxWidth().height(150.dp).background(Color.Black.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                        val bmp = t0.thumbnail
                        if (bmp != null && !t0.isPrivate) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                        else Icon(if (t0.isPrivate) Icons.Default.Lock else Icons.Default.Public, null, tint = Gold, modifier = Modifier.size(40.dp))
                    }
                }
            }
        }
    }
}
