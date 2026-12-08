package com.zerodev.zerobrowser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.net.Uri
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
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
    var immersive by remember { mutableStateOf(false) }
    var textDlg by remember { mutableStateOf(false) }
    var fillList by remember { mutableStateOf<List<PasswordEntry>?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler(enabled = Nav.stack.isEmpty()) {
        when {
            tm.customView != null -> tm.hideCustomView()
            immersive -> immersive = false
            editing -> editing = false
            menu -> menu = false
            find -> { find = false; tab.webView?.clearMatches() }
            site -> site = false
            else -> if (!tm.goBack()) act.moveTaskToBack(true)
        }
    }
    LaunchedEffect(immersive) {
        val c = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (immersive) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else c.show(WindowInsetsCompat.Type.systemBars())
    }
    LaunchedEffect(tab.isPrivate) {
        if (tab.isPrivate) act.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else act.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    Column(Modifier.fillMaxSize().zeroBg().systemBarsPadding()) {
        if (!immersive) TopBar(tab, onEdit = { editing = true }, onSite = { site = true })
        if (tab.progress in 1..99 && !tab.isHome) LinearProgressIndicator(progress = { tab.progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp), color = Gold)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (tab.isHome) HomeScreen(act, tab, onEdit = { editing = true })
            else if (!tab.crashed) WebContent(act, tab)
            tab.error?.let { ErrorOverlay(tab) }
            tab.warning?.let { WarningOverlay(tab) }
            if (immersive) IconButton(onClick = { immersive = false },
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(46.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
                Icon(Ico.Close, t("إنهاء ملء الشاشة", "Exit full screen"), tint = Color.White)
            }
        }
        if (find && !immersive) FindBar(tab) { find = false }
        if (!immersive) BottomBar(tab, onMenu = { menu = true })
    }

    if (editing) AddressEditor(act, tab) { editing = false }
    if (site) SiteDialog(tab) { site = false }
    if (textDlg) TextSizeDialog { textDlg = false }

    fillList?.let { l ->
        AlertDialog(onDismissRequest = { fillList = null }, title = { Text(t("اختر الحساب", "Choose account")) },
            text = { Column { l.forEach { e -> ClickRow(e.username.ifBlank { e.host }) {
                runCatching { Crypto.dec(e.cipher) }.getOrNull()?.let { tm.fill(tab, e.username, it) }; fillList = null } } } },
            confirmButton = {}, dismissButton = { TextButton(onClick = { fillList = null }) { Text(t("إلغاء", "Cancel")) } })
    }

    if (menu) {
        val url = tab.webView?.url ?: tab.url
        val live = !tab.isHome
        val close = { menu = false }
        fun share() { act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null)) }
        fun copyLink() {
            val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("url", url)); toast(tr("تم نسخ الرابط", "Link copied"))
        }
        fun openExternal() {
            try { act.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(url)), null)) }
            catch (e: Exception) { toast(tr("لا يوجد تطبيق يفتح هذا الرابط", "No app can open this link")) }
        }
        fun pinHome() {
            try {
                if (!ShortcutManagerCompat.isRequestPinShortcutSupported(act)) { toast(tr("غير مدعوم على هذا الجهاز", "Not supported on this device")); return }
                val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setClass(act, MainActivity::class.java)
                val sc = ShortcutInfoCompat.Builder(act, "zero_" + url.hashCode()).setShortLabel(tab.title.ifBlank { hostOf(url) }.take(24))
                    .setIcon(IconCompat.createWithResource(act, R.mipmap.ic_launcher)).setIntent(i).build()
                ShortcutManagerCompat.requestPinShortcut(act, sc, null)
            } catch (e: Exception) { toast(tr("تعذّرت إضافة الاختصار", "Could not add the shortcut")) }
        }
        val scan = rememberQr { tm.open(tab, it) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val maxH = LocalConfiguration.current.screenHeightDp.dp * 0.94f

        val quick = listOf(
            MI(Ico.Star, t("حفظ في المفضلة", "Bookmark")) {
                close()
                if (live) scope.launch(Dispatchers.IO) {
                    val ex = app.db.bookmarks().byUrl(url)
                    if (ex != null) { app.db.bookmarks().delete(ex.id); toast(tr("أُزيلت من المفضلة", "Removed from bookmarks")) }
                    else { app.db.bookmarks().insert(Bookmark(title = tab.title.ifBlank { url }, url = url)); toast(tr("أُضيفت إلى المفضلة", "Bookmarked")) }
                }
            },
            MI(Ico.Share, t("مشاركة", "Share")) { close(); if (live) share() },
            MI(Ico.Link, t("نسخ الرابط", "Copy link")) { close(); if (live) copyLink() },
            MI(Ico.Refresh, t("تحديث", "Reload")) { close(); if (live) tm.reload(tab) },
        )
        val tabsSec = listOf(
            MI(Ico.Add, t("تبويب جديد", "New tab")) { tm.newTab(); close() },
            MI(Ico.Incognito, t("تبويب خاص", "Private tab")) { tm.newTab(private = true); close() },
            MI(Ico.Tab, t("كل التبويبات (${tm.tabs.size})", "All tabs (${tm.tabs.size})")) { close(); tab.capture(); Nav.go("tabs") },
            MI(Ico.Undo, t("إعادة فتح تبويب مغلق", "Reopen closed tab")) {
                close(); if (!tm.reopenClosed()) toast(tr("لا توجد تبويبات مغلقة حديثاً", "No recently closed tabs"))
            },
            MI(Ico.Copy, t("تكرار التبويب", "Duplicate tab")) { close(); if (live) tm.newTab(url, private = tab.isPrivate) },
        )
        val pageSec = listOf(
            MI(Ico.FindInPage, t("بحث في الصفحة", "Find in page")) { close(); if (live) find = true },
            MI(Ico.Description, t("وضع القراءة", "Reader")) { close(); if (live) tm.openReader(tab) },
            MI(Ico.Translate, t("ترجمة الصفحة", "Translate")) {
                close(); if (live && url.startsWith("http")) {
                    val lang = if (java.util.Locale.getDefault().language == "ar") "ar" else "en"
                    toast(tr("سيتم إرسال رابط الصفحة إلى Google Translate", "The page link will be sent to Google Translate"))
                    tm.open(tab, "https://translate.google.com/translate?sl=auto&tl=$lang&u=" + URLEncoder.encode(url, "UTF-8"))
                }
            },
            MI(Ico.Computer, if (tab.desktop) t("نسخة الجوال", "Mobile site") else t("نسخة سطح المكتب", "Desktop site"), tab.desktop) { close(); tm.toggleDesktop(tab) },
            MI(Ico.Moon, t("وضع الصفحة الداكن", "Dark page"), tab.darkWeb) { close(); if (live) tm.toggleDarkWeb(tab) },
            MI(Ico.TextSize, t("حجم الخط", "Text size")) { close(); textDlg = true },
            MI(Ico.Fullscreen, t("ملء الشاشة", "Full screen")) { close(); if (live) immersive = true },
            MI(Ico.PictureAsPdf, t("طباعة / PDF", "Print / PDF")) {
                close(); val wv = tab.webView
                if (wv != null && live) { val n = tab.title.ifBlank { "page" }
                    (act.getSystemService(Context.PRINT_SERVICE) as PrintManager).print(n, wv.createPrintDocumentAdapter(n), PrintAttributes.Builder().build()) }
            },
            MI(Ico.SavePage, t("حفظ دون اتصال", "Save offline")) { close(); Offline.save(tab) },
            MI(Ico.AddToHome, t("إضافة للشاشة الرئيسية", "Add to home screen")) { close(); if (live && url.startsWith("http")) pinHome() },
            MI(Ico.External, t("فتح في تطبيق آخر", "Open in another app")) { close(); if (live && url.startsWith("http")) openExternal() },
            MI(Ico.QrCode, t("إنشاء QR", "Create QR")) { close(); Nav.go("qrgen", if (live) url else "") },
            MI(Ico.QrCodeScanner, t("مسح QR", "Scan QR")) { close(); scan() },
            MI(Ico.Cast, t("إرسال/عرض", "Cast")) {
                close(); try { act.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) } catch (e: Exception) { if (live) share() }
            },
        )
        val libSec = listOf(
            MI(Ico.Bookmarks, t("المفضلة", "Bookmarks")) { close(); Nav.go("bookmarks") },
            MI(Ico.History, t("السجل", "History")) { close(); Nav.go("history") },
            MI(Ico.Download, t("التنزيلات", "Downloads")) { close(); Nav.go("downloads") },
            MI(Ico.CloudOff, t("الصفحات المحفوظة", "Offline pages")) { close(); Nav.go("offline") },
            MI(Ico.Edit, t("الملاحظات", "Notes")) { close(); Nav.go("notes") },
            MI(Ico.Security, t("الخزنة", "Vault")) { close(); Nav.go("vault") },
            MI(Ico.VpnKey, t("كلمات المرور", "Passwords")) { close(); Nav.go("passwords") },
            MI(Ico.Check, t("ملء كلمة المرور", "Autofill")) {
                close(); val h = hostOf(url)
                if (live && h.isNotEmpty()) Auth.require(act, tr("ملء كلمة المرور", "Autofill")) {
                    scope.launch {
                        val l = withContext(Dispatchers.IO) { app.db.passwords().forHost(h) }
                        when { l.isEmpty() -> toast(tr("لا توجد كلمة مرور محفوظة لهذا الموقع", "No saved password for this site"))
                            l.size == 1 -> runCatching { Crypto.dec(l[0].cipher) }.getOrNull()?.let { tm.fill(tab, l[0].username, it) }
                            else -> fillList = l }
                    }
                }
            },
        )
        val toolsSec = listOf(
            MI(Ico.AutoAwesome, "ZERO AI") { close(); Nav.go("ai") },
            MI(Ico.Extension, t("الإضافات", "Extensions")) { close(); Nav.go("extensions") },
            MI(Ico.Dashboard, t("لوحة ZERO", "Dashboard")) { close(); Nav.go("dashboard") },
            MI(Ico.Delete, t("مسح البيانات", "Clear data")) { close(); Nav.go("clear") },
            MI(Ico.Settings, t("الإعدادات", "Settings")) { close(); Nav.go("settings") },
        )

        ModalBottomSheet(onDismissRequest = { menu = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxH).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).glass(CircleShape), contentAlignment = Alignment.Center) {
                        Icon(if (!live) Ico.Home else if (tab.secure) Ico.Lock else Ico.Warning, null, tint = Gold, modifier = Modifier.size(26.dp))
                    }
                    Column(Modifier.padding(start = 14.dp).weight(1f)) {
                        Text(if (live) tab.title.ifBlank { hostOf(url) } else "ZERO Browser", fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (live) hostOf(url).removePrefix("www.") else t("الصفحة الرئيسية", "Home page"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(10.dp))
                MenuSection(null, quick, 4)
                MenuSection(t("التبويبات", "Tabs"), tabsSec)
                MenuSection(t("الصفحة", "Page"), pageSec)
                MenuSection(t("مكتبتي", "Library"), libSec)
                MenuSection(t("الأدوات والإعدادات", "Tools & settings"), toolsSec)
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun TextSizeDialog(onClose: () -> Unit) {
    val app = ZeroApp.instance
    var z by remember { mutableStateOf(app.prefs.textZoom.toFloat()) }
    AlertDialog(onDismissRequest = onClose, title = { Text(t("حجم الخط", "Text size"), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("${z.toInt()}%", fontWeight = FontWeight.Black, fontSize = 30.sp, color = Gold)
                Slider(z, { z = it }, valueRange = 50f..200f, steps = 14)
            }
        },
        confirmButton = { TextButton(onClick = { app.setPref(K.textZoom, z.toInt()); onClose() }) { Text(t("حفظ", "Save"), color = Gold) } },
        dismissButton = { TextButton(onClick = onClose) { Text(t("إلغاء", "Cancel")) } })
}

@Composable
private fun TopBar(tab: Tab, onEdit: () -> Unit, onSite: () -> Unit) {
    val tm = ZeroApp.instance.tabs
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(56.dp).glass(RoundedCornerShape(28.dp)).clickable(onClick = onEdit).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tab.isHome) Icon(Ico.Search, null, tint = Gold, modifier = Modifier.size(24.dp))
            else Icon(if (tab.secure) Ico.Lock else Ico.Warning, null, tint = if (tab.secure) Gold else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp).clickable(onClick = onSite))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                val host = if (tab.url.startsWith("file:")) t("صفحة محفوظة", "Saved page") else hostOf(tab.url).removePrefix("www.").ifEmpty { tab.url }
                Text(if (tab.isHome) t("ابحث أو اكتب عنواناً", "Search or type a URL") else host, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Black, style = MaterialTheme.typography.bodyLarge)
                if (!tab.isHome && tab.title.isNotBlank()) Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!tab.isHome) {
                val loading = tab.progress in 1..99
                Icon(if (loading) Ico.Close else Ico.Refresh, null, Modifier.size(26.dp).clickable { if (loading) tab.webView?.stopLoading() else tm.reload(tab) })
            }
        }
        if (tab.isPrivate) { Spacer(Modifier.width(8.dp)); Icon(Ico.Incognito, t("خاص", "Private"), tint = Gold, modifier = Modifier.size(30.dp)) }
    }
}

@Composable
private fun BarBtn(icon: ImageVector, desc: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(58.dp)) { Icon(icon, desc, modifier = Modifier.size(28.dp)) }
}

@Composable
private fun BottomBar(tab: Tab, onMenu: () -> Unit) {
    val tm = ZeroApp.instance.tabs
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).glass(RoundedCornerShape(34.dp)).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        BarBtn(Ico.ArrowBack, t("رجوع", "Back")) { tm.goBack() }
        BarBtn(Ico.ArrowForward, t("تقدم", "Forward"), tab.canForward) { tab.webView?.goForward() }
        BarBtn(Ico.Home, t("الرئيسية", "Home")) { tm.goHome(tab) }
        IconButton(onClick = { tab.capture(); Nav.go("tabs") }, modifier = Modifier.size(58.dp)) {
            Box(Modifier.size(30.dp).border(2.5.dp, MaterialTheme.colorScheme.onBackground, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                Text("${tm.tabs.size}", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }
        BarBtn(Ico.Menu, t("القائمة", "Menu"), true, onMenu)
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
        Icon(Ico.CloudOff, null, tint = Gold, modifier = Modifier.size(72.dp))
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
        Icon(Ico.Warning, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(80.dp))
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
    var cnt by remember { mutableStateOf("") }
    DisposableEffect(tab.webView) {
        tab.webView?.setFindListener { i, n, _ -> cnt = if (n == 0) "0/0" else "${i + 1}/$n" }
        onDispose { tab.webView?.setFindListener(null) }
    }
    Row(Modifier.fillMaxWidth().imePadding().padding(horizontal = 10.dp, vertical = 4.dp).glass(RoundedCornerShape(24.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(q, { q = it; tab.webView?.findAllAsync(it) }, singleLine = true, modifier = Modifier.weight(1f).padding(vertical = 4.dp),
            placeholder = { Text(t("بحث في الصفحة", "Find in page")) })
        if (q.isNotEmpty()) Text(cnt, fontWeight = FontWeight.Bold, color = Gold, modifier = Modifier.padding(horizontal = 6.dp))
        IconButton(onClick = { tab.webView?.findNext(false) }) { Icon(Ico.KeyboardArrowUp, null) }
        IconButton(onClick = { tab.webView?.findNext(true) }) { Icon(Ico.KeyboardArrowDown, null) }
        IconButton(onClick = { tab.webView?.clearMatches(); onClose() }) { Icon(Ico.Close, null) }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (tab.secure) Ico.Lock else Ico.Warning, null, tint = if (tab.secure) Gold else MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (tab.secure) t("الاتصال مشفّر (HTTPS)", "Connection is encrypted (HTTPS)") else t("الاتصال غير مشفّر أو غير موثوق", "Connection is not encrypted or not trusted"),
                        fontWeight = FontWeight.Bold)
                }
                if (cert != null) Text(t("الشهادة صادرة من: ", "Issued by: ") + (cert.issuedBy?.cName ?: cert.issuedBy?.oName ?: "?") + "\n" +
                    t("صالحة حتى: ", "Valid until: ") + (cert.validNotAfterDate?.let { fmtDate(it.time) } ?: "?"), style = MaterialTheme.typography.bodySmall)
                if (host.isNotEmpty()) {
                    SwitchRow(t("حظر الإعلانات في هذا الموقع", "Ad blocking on this site"), null, host !in prefs.adOff) { on ->
                        app.setPref(K.adOff, if (on) prefs.adOff - host else prefs.adOff + host); tab.webView?.reload() }
                    SwitchRow(t("الوثوق بالموقع (تخطّي الفحص)", "Trust site (skip scan)"), null, host in prefs.trusted) { on ->
                        app.setPref(K.trusted, if (on) prefs.trusted + host else prefs.trusted - host) }
                    SwitchRow(t("حظر هذا الموقع", "Block this site"), null, host in prefs.blocked) { on ->
                        app.setPref(K.blocked, if (on) prefs.blocked + host else prefs.blocked - host) }
                    ClickRow(t("حذف كوكيز وبيانات الموقع", "Clear cookies & site data"), null, Ico.Delete) { tm.clearSite(host); toast(tr("تم الحذف", "Cleared")); onClose() }
                }
                ClickRow(t("أذونات المواقع المحفوظة", "Saved site permissions"), null, Ico.Security) { onClose(); Nav.go("siteperms") }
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
        item { Image(painterResource(R.drawable.logo), null, Modifier.size(128.dp).clip(RoundedCornerShape(32.dp))) }
        item {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(62.dp).glass(RoundedCornerShape(31.dp)).clickable(onClick = onEdit).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ico.Search, null, tint = Gold, modifier = Modifier.size(26.dp))
                Text(t("ابحث أو اكتب عنواناً", "Search or type a URL"), Modifier.weight(1f).padding(horizontal = 12.dp), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = voice, modifier = Modifier.size(50.dp)) { Icon(Ico.Mic, t("بحث صوتي", "Voice search"), modifier = Modifier.size(26.dp)) }
                IconButton(onClick = qr, modifier = Modifier.size(50.dp)) { Icon(Ico.QrCodeScanner, t("مسح QR", "Scan QR"), modifier = Modifier.size(26.dp)) }
            }
            TextButton(onClick = { engDlg = true }) { Text(t("محرك البحث: ", "Search engine: ") + eng.name, color = Gold) }
        }
        if (tab.isPrivate) {
            item {
                Column(Modifier.fillMaxWidth().glass().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Ico.Lock, null, tint = Gold, modifier = Modifier.size(40.dp))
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
                        row.forEach { (n, u) -> Column(Modifier.width(82.dp).clip(RoundedCornerShape(16.dp)).clickable { tm.open(tab, u) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(62.dp).glass(CircleShape), contentAlignment = Alignment.Center) { Text(n.take(1).uppercase(), fontWeight = FontWeight.Black, color = Gold, fontSize = 24.sp) }
                            Spacer(Modifier.height(4.dp))
                            Text(n, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } }
                    }
                }
            }
            item {
                Spacer(Modifier.height(10.dp))
                val quick = listOf(
                    MI(Ico.Bookmarks, t("المفضلة", "Bookmarks")) { Nav.go("bookmarks") },
                    MI(Ico.History, t("السجل", "History")) { Nav.go("history") },
                    MI(Ico.Download, t("التنزيلات", "Downloads")) { Nav.go("downloads") },
                    MI(Ico.VpnKey, t("كلمات المرور", "Passwords")) { Nav.go("passwords") },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { quick.forEach { m -> MenuTile(m, Modifier.weight(1f), 96.dp) } }
            }
            item {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().glass().clickable { Nav.go("dashboard") }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ico.Shield, null, tint = Gold, modifier = Modifier.size(40.dp))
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
                    Icon(Ico.History, null, tint = Gold, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp))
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
                trailingIcon = { if (tf.text.isNotEmpty()) IconButton(onClick = { tf = TextFieldValue("") }) { Icon(Ico.Close, null) } })
            IconButton(onClick = voice) { Icon(Ico.Mic, null) }
            IconButton(onClick = qr) { Icon(Ico.QrCodeScanner, null) }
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
            items(local) { s -> SugRow(Ico.History, s, { go(s) }) { tf = TextFieldValue(s, TextRange(s.length)) } }
            items(remote) { s -> SugRow(Ico.Search, s, { go(s) }) { tf = TextFieldValue(s, TextRange(s.length)) } }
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
        Icon(Ico.Edit, null, Modifier.size(18.dp).clickable(onClick = onFill))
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
        IconButton(onClick = { tm.newTab(private = priv); Nav.back() }) { Icon(Ico.Add, null) }
    }) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(t("عادية (${tm.tabs.count { !it.isPrivate }})", "Normal (${tm.tabs.count { !it.isPrivate }})"), !priv) { priv = false }
            Chip(t("خاصة (${tm.tabs.count { it.isPrivate }})", "Private (${tm.tabs.count { it.isPrivate }})"), priv) { priv = true }
        }
        if (list.isEmpty()) Empty(t("لا توجد تبويبات", "No tabs"), Ico.Tab)
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { t0 ->
                Column(Modifier.glass().border(if (t0.id == tm.currentId) 2.dp else 0.dp, Gold, RoundedCornerShape(22.dp)).clickable { tm.select(t0.id); Nav.back() }) {
                    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t0.title.ifBlank { if (t0.isHome) t("تبويب جديد", "New tab") else t0.url }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { tm.closeTab(t0.id) }, Modifier.size(34.dp)) { Icon(Ico.Close, null, Modifier.size(16.dp)) }
                    }
                    Box(Modifier.fillMaxWidth().height(150.dp).background(Color.Black.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                        val bmp = t0.thumbnail
                        if (bmp != null && !t0.isPrivate) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                        else Icon(if (t0.isPrivate) Ico.Lock else Ico.Public, null, tint = Gold, modifier = Modifier.size(40.dp))
                    }
                }
            }
        }
    }
}
