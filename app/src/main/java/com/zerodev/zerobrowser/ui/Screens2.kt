package com.zerodev.zerobrowser.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import com.zerodev.zerobrowser.BuildConfig
import com.zerodev.zerobrowser.MainActivity
import com.zerodev.zerobrowser.R
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.data.*
import com.zerodev.zerobrowser.web.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun ChoiceDialog(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Column { options.forEachIndexed { i, o -> Row(Modifier.fillMaxWidth().clickable { onPick(i); onClose() }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected == i, { onPick(i); onClose() }); Text(o) } } } },
        confirmButton = {}, dismissButton = { TextButton(onClick = onClose) { Text(t("إغلاق", "Close")) } })
}

// ---------------- الإعدادات ----------------
@Composable
fun SettingsScreen(act: MainActivity) {
    val app = ZeroApp.instance; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val p by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    var dlg by remember { mutableStateOf("") }
    val langTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
            app.setPref(K.dlTree, uri.toString()) }
    }

    Screen(t("الإعدادات", "Settings")) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { SectionTitle(t("عام", "General")) }
            item { GlassColumn {
                ClickRow(t("محرك البحث", "Search engine"), Engines.current(p).name, Icons.Default.Search) { dlg = "engine" }
                SwitchRow(t("اقتراحات البحث", "Search suggestions"), t("يُرسل ما تكتبه إلى محرك البحث المختار لجلب الاقتراحات", "What you type is sent to your search engine for suggestions"), p.suggestions) { app.setPref(K.suggestions, it) }
                ClickRow(t("اللغة", "Language"), when { langTag.startsWith("ar") -> "العربية"; langTag.startsWith("en") -> "English"; else -> t("لغة النظام", "System") }, Icons.Default.Language) { dlg = "lang" }
                ClickRow(t("المظهر", "Theme"), listOf(t("النظام", "System"), t("فاتح", "Light"), t("داكن", "Dark"))[p.theme], Icons.Default.Palette) { dlg = "theme" }
                ClickRow(t("حجم الخط: ${p.textZoom}%", "Text size: ${p.textZoom}%"), null, Icons.Default.Description) { dlg = "zoom" }
                SwitchRow(t("تفعيل JavaScript", "Enable JavaScript"), t("إيقافه يكسر كثيراً من المواقع", "Turning it off breaks many sites"), p.js) { app.setPref(K.js, it) }
                SwitchRow(t("نسخة سطح المكتب افتراضياً", "Desktop site by default"), null, p.desktopDefault) { app.setPref(K.desktopDefault, it) }
                SwitchRow(t("تقليل المؤثرات الزجاجية", "Reduce glass effects"), t("لأداء أسرع على الأجهزة الضعيفة (يُفعَّل تلقائياً عليها)", "Faster on low-end devices (auto-enabled there)"), p.reduceEffects) { app.setPref(K.reduceEffects, it) }
                SwitchRow(t("أخبار الصفحة الرئيسية", "Home page news"), t("اختياري: يجلب عناوين من رابط RSS أدناه", "Optional: fetches headlines from the RSS link below"), p.newsEnabled) { app.setPref(K.newsEnabled, it) }
                if (p.newsEnabled) ClickRow(t("رابط RSS", "RSS URL"), p.newsUrl) { dlg = "news" }
                ClickRow(t("جعل ZERO المتصفح الافتراضي", "Make ZERO the default browser"), null, Icons.Default.Public) {
                    try { ctx.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } catch (e: Exception) { ctx.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
            } }
            item { SectionTitle(t("الحماية", "Protection")) }
            item { GlassColumn {
                ClickRow("ZERO AdBlock", listOf(t("متوقف", "Off"), t("بسيط", "Simple"), t("متقدم", "Advanced"), t("مخصص", "Custom"))[p.adLevel], Icons.Default.Shield) { dlg = "adlevel" }
                SwitchRow(t("حظر النوافذ المنبثقة", "Block popups"), null, p.blockPopups) { app.setPref(K.blockPopups, it) }
                SwitchRow(t("حظر أدوات التتبع", "Block trackers"), null, p.blockTrackers) { app.setPref(K.blockTrackers, it) }
                SwitchRow(t("إخفاء عناصر الإعلانات داخل الصفحة", "Hide ad elements in pages"), t("في المستوى المتقدم", "Advanced level"), p.cosmetic) { app.setPref(K.cosmetic, it) }
                ClickRow(t("قوائم الفلترة والقواعد المخصصة", "Filter lists & custom rules"), null, Icons.Default.Block) { Nav.go("filters") }
                SwitchRow("ZERO Security", t("فحص الروابط قبل فتحها (محلي)", "Scan links before opening (local)"), p.securityScan) { app.setPref(K.securityScan, it) }
                SwitchRow(t("التصفح الآمن Safe Browsing", "Safe Browsing"), t("خدمة Google داخل WebView: قد ترسل بصمات روابط مشبوهة إلى Google", "Google service inside WebView: may send hashes of suspicious URLs to Google"), p.safeBrowsing) { app.setPref(K.safeBrowsing, it) }
                ClickRow(t("سجل التهديدات والمواقع الموثوقة/المحظورة", "Threat log, trusted & blocked sites"), null, Icons.Default.Security) { Nav.go("security") }
            } }
            item { SectionTitle(t("الخصوصية", "Privacy")) }
            item { GlassColumn {
                SwitchRow(t("إشارة عدم التتبع (GPC/DNT)", "Do-Not-Track (GPC/DNT)"), null, p.gpc) { app.setPref(K.gpc, it) }
                SwitchRow(t("حظر كوكيز الطرف الثالث", "Block third-party cookies"), null, p.blockTpCookies) { app.setPref(K.blockTpCookies, it) }
                SwitchRow(t("حفظ سجل التصفح", "Save browsing history"), null, p.saveHistory) { app.setPref(K.saveHistory, it) }
                SwitchRow(t("مسح البيانات عند الإغلاق", "Clear data on exit"), t("السجل والكوكيز وبيانات المواقع", "History, cookies and site data"), p.clearOnExit) { app.setPref(K.clearOnExit, it) }
                ClickRow(t("حذف السجل تلقائياً", "Auto-delete history"), if (p.autoDeleteDays == 0) t("معطل", "Off") else t("بعد ${p.autoDeleteDays} يوماً", "after ${p.autoDeleteDays} days"), Icons.Default.History) { dlg = "autodel" }
                SwitchRow(t("قفل كلمات المرور بالبصمة", "Lock passwords with biometrics"), null, p.lockPasswords) { app.setPref(K.lockPasswords, it) }
                ClickRow(t("مسح بيانات التصفح الآن", "Clear browsing data now"), null, Icons.Default.Delete) { Nav.go("clear") }
                ClickRow(t("أذونات المواقع", "Site permissions"), null, Icons.Default.Security) { Nav.go("siteperms") }
            } }
            item { SectionTitle(t("التنزيلات والحفظ", "Downloads & storage")) }
            item { GlassColumn {
                ClickRow(t("مكان الحفظ", "Save location"), if (p.dlTree.isBlank()) t("التنزيلات/ZERO Browser (افتراضي)", "Downloads/ZERO Browser (default)") else Uri.decode(p.dlTree).substringAfterLast(':'), Icons.Default.Folder) { folder.launch(null) }
                if (p.dlTree.isNotBlank()) ClickRow(t("العودة للمكان الافتراضي", "Reset to default")) { app.setPref(K.dlTree, "") }
                SwitchRow(t("تنظيم الملفات حسب النوع", "Organize files by type"), null, p.dlOrganize) { app.setPref(K.dlOrganize, it) }
                ClickRow(t("حد تخزين الصفحات المحفوظة", "Offline storage limit"), "${p.offlineLimitMb} MB", Icons.Default.CloudOff) { dlg = "offlimit" }
            } }
            item { SectionTitle("ZERO AI") }
            item { GlassColumn {
                SwitchRow(t("تفعيل مساعد الذكاء الاصطناعي", "Enable AI assistant"), t("معطّل افتراضياً. لا يُرسل شيء قبل تفعيله وموافقتك", "Off by default. Nothing is sent before you enable and consent"), p.aiEnabled) { app.setPref(K.aiEnabled, it) }
                if (p.aiEnabled) {
                    SwitchRow(t("أوافق على إرسال نص الصفحة إلى المزوّد", "I consent to send page text to the provider"), p.aiBase, p.aiConsent) { app.setPref(K.aiConsent, it) }
                    ClickRow(t("عنوان الخدمة (متوافق مع OpenAI)", "Endpoint (OpenAI-compatible)"), p.aiBase) { dlg = "aibase" }
                    ClickRow(t("النموذج", "Model"), p.aiModel) { dlg = "aimodel" }
                    ClickRow(t("مفتاح API", "API key"), if (p.aiKeyEnc.isBlank()) t("غير مُدخل", "Not set") else "••••••••  " + t("(مخزن مشفّراً)", "(stored encrypted)")) { dlg = "aikey" }
                }
            } }
            item { SectionTitle(t("بياناتي", "My data")) }
            item { GlassColumn {
                ClickRow(t("ZERO Sync: نسخ احتياطي واستعادة مشفّرة", "ZERO Sync: encrypted backup & restore"), null, Icons.Default.Sync) { Nav.go("sync") }
                ClickRow(t("الإضافات", "Extensions"), null, Icons.Default.Extension) { Nav.go("extensions") }
                ClickRow(t("الخزنة المشفّرة", "Encrypted vault"), null, Icons.Default.Security) { Nav.go("vault") }
            } }
            item { SectionTitle(t("القانونية والمعلومات", "Legal & about")) }
            item { GlassColumn {
                ClickRow(t("سياسة الخصوصية", "Privacy Policy"), null, Icons.Default.Info) { Nav.go("legal_privacy") }
                ClickRow(t("شروط الاستخدام", "Terms of Use"), null, Icons.Default.Info) { Nav.go("legal_terms") }
                ClickRow(t("الأذونات ولماذا نطلبها", "Permissions explained"), null, Icons.Default.Info) { Nav.go("legal_perms") }
                ClickRow(t("التراخيص مفتوحة المصدر", "Open-source licenses"), null, Icons.Default.Info) { Nav.go("legal_licenses") }
                ClickRow(t("عن ZERO Browser", "About ZERO Browser"), "v${BuildConfig.VERSION_NAME}", Icons.Default.Info) { Nav.go("about") }
            } }
        }
    }

    when (dlg) {
        "engine" -> EngineDialog(p) { dlg = "" }
        "lang" -> ChoiceDialog(t("اللغة", "Language"), listOf(t("لغة النظام", "System"), "العربية", "English"),
            when { langTag.startsWith("ar") -> 1; langTag.startsWith("en") -> 2; else -> 0 }, { i ->
                AppCompatDelegate.setApplicationLocales(if (i == 0) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(if (i == 1) "ar" else "en")) }) { dlg = "" }
        "theme" -> ChoiceDialog(t("المظهر", "Theme"), listOf(t("النظام", "System"), t("فاتح", "Light"), t("داكن", "Dark")), p.theme, { app.setPref(K.theme, it) }) { dlg = "" }
        "adlevel" -> ChoiceDialog("ZERO AdBlock", listOf(t("متوقف", "Off"), t("بسيط (قائمة مدمجة)", "Simple (built-in)"), t("متقدم (قوائم محدّثة + إخفاء عناصر)", "Advanced (updated lists + cosmetic)"), t("مخصص (قواعدي فقط)", "Custom (my rules only)")), p.adLevel, { app.setPref(K.adLevel, it) }) { dlg = "" }
        "autodel" -> ChoiceDialog(t("حذف السجل تلقائياً", "Auto-delete history"), listOf(t("معطل", "Off"), t("7 أيام", "7 days"), t("30 يوماً", "30 days"), t("90 يوماً", "90 days")),
            listOf(0, 7, 30, 90).indexOf(p.autoDeleteDays).coerceAtLeast(0), { app.setPref(K.autoDeleteDays, listOf(0, 7, 30, 90)[it]) }) { dlg = "" }
        "offlimit" -> ChoiceDialog(t("حد التخزين", "Storage limit"), listOf("100 MB", "500 MB", "1 GB", "2 GB"), listOf(100, 500, 1000, 2000).indexOf(p.offlineLimitMb).coerceAtLeast(0),
            { app.setPref(K.offlineLimitMb, listOf(100, 500, 1000, 2000)[it]) }) { dlg = "" }
        "zoom" -> { var z by remember { mutableStateOf(p.textZoom.toFloat()) }
            AlertDialog(onDismissRequest = { dlg = "" }, title = { Text(t("حجم الخط", "Text size")) },
                text = { Column { Text("${z.toInt()}%"); Slider(z, { z = it }, valueRange = 70f..200f, steps = 12) } },
                confirmButton = { TextButton(onClick = { app.setPref(K.textZoom, z.toInt()); dlg = "" }) { Text(t("حفظ", "Save"), color = Gold) } }) }
        "news" -> InputDialog(t("رابط RSS", "RSS URL"), p.newsUrl, "https://...", onDone = { if (it.startsWith("https://")) app.setPref(K.newsUrl, it) }, onDismiss = { dlg = "" })
        "aibase" -> InputDialog(t("عنوان الخدمة", "Endpoint"), p.aiBase, "https://api.openai.com/v1", onDone = { if (it.startsWith("https://")) app.setPref(K.aiBase, it.trim()) }, onDismiss = { dlg = "" })
        "aimodel" -> InputDialog(t("النموذج", "Model"), p.aiModel, onDone = { app.setPref(K.aiModel, it.trim()) }, onDismiss = { dlg = "" })
        "aikey" -> InputDialog(t("مفتاح API", "API key"), "", secret = true, onDone = { if (it.isNotBlank()) app.setPref(K.aiKeyEnc, Crypto.enc(it.trim())) }, onDismiss = { dlg = "" })
    }
}

// ---------------- قوائم الفلترة والقواعد ----------------
@Composable
fun FiltersScreen() {
    val app = ZeroApp.instance; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val src by FilterLists.sources.collectAsState(); val p by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    var rules by remember { mutableStateOf(p.customRules) }; var adding by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    Screen(t("قوائم الفلترة", "Filter lists"), actions = {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Gold, strokeWidth = 2.dp)
        IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, null) }
        IconButton(onClick = { busy = true; scope.launch { val n = FilterLists.update(ctx); busy = false; toast(tr("تم تحديث $n قائمة", "$n lists updated")) } }) { Icon(Icons.Default.Refresh, null) }
    }) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Text(t("القائمة المدمجة: ${AdBlock.builtinCount} نطاقاً. القوائم المحدّثة: ${AdBlock.listCount} نطاقاً. قوائم التهديدات: ${UrlSecurity.threatCount}. تُحدَّث أسبوعياً تلقائياً.",
                "Built-in: ${AdBlock.builtinCount} domains. Updated lists: ${AdBlock.listCount}. Threat list: ${UrlSecurity.threatCount}. Auto-updates weekly."), Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
            items(src, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(s.name, fontWeight = FontWeight.Bold)
                        Text((if (s.type == "threat") t("تهديدات", "Threats") else t("إعلانات", "Ads")) + " · ${s.count} · " + (if (s.updated == 0L) t("لم تُحدَّث", "never updated") else fmtDate(s.updated)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Switch(s.enabled, { on -> FilterLists.save(src.map { if (it.id == s.id) it.copy(enabled = on) else it }); scope.launch(Dispatchers.IO) { FilterLists.rebuild(ctx) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = androidx.compose.ui.graphics.Color.Black))
                    if (s.id.startsWith("custom_")) IconButton(onClick = { FilterLists.save(src.filter { it.id != s.id }); FilterLists.file(ctx, s.id).delete() }) { Icon(Icons.Default.Delete, null) }
                }
            }
            item { SectionTitle(t("قواعدي المخصصة", "My custom rules")) }
            item {
                Text(t("سطر لكل قاعدة:\n||ads.example.com^  ← حظر نطاق\n/banner/  ← حظر أي رابط يحوي النص\n@@||site.com^  ← استثناء\n##.popup  ← إخفاء عنصر في كل المواقع\nsite.com##.ad  ← إخفاء عنصر في موقع محدد\n! تعليق",
                    "One rule per line:\n||ads.example.com^  → block domain\n/banner/  → block URLs containing text\n@@||site.com^  → exception\n##.popup  → hide element everywhere\nsite.com##.ad  → hide on one site\n! comment"),
                    Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(rules, { rules = it }, Modifier.fillMaxWidth().padding(12.dp).heightIn(min = 160.dp))
                GoldButton(t("حفظ القواعد", "Save rules"), Modifier.padding(horizontal = 12.dp)) { app.setPref(K.customRules, rules); toast(tr("تم الحفظ", "Saved")) }
            }
            item { SectionTitle(t("مواقع مستثناة من الحظر", "Sites excluded from blocking")) }
            items(p.adOff.toList()) { h -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(h, Modifier.weight(1f)); IconButton(onClick = { app.setPref(K.adOff, p.adOff - h) }) { Icon(Icons.Default.Close, null) } } }
            item { Text(t("تنبيه: حظر الإعلانات داخل WebView له حدود؛ لا نضمن حظر كل إعلان في كل موقع (مثل إعلانات الفيديو المدمجة).", "Note: ad blocking inside WebView has limits; we do not guarantee blocking every ad (e.g. in-stream video ads)."),
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (adding) {
        var n by remember { mutableStateOf("") }; var u by remember { mutableStateOf("") }; var type by remember { mutableStateOf("ads") }
        AlertDialog(onDismissRequest = { adding = false }, title = { Text(t("إضافة قائمة", "Add list")) },
            text = { Column { OutlinedTextField(n, { n = it }, label = { Text(t("الاسم", "Name")) }, singleLine = true)
                OutlinedTextField(u, { u = it }, label = { Text("https://…/list.txt") }, singleLine = true)
                Row { Chip(t("إعلانات", "Ads"), type == "ads") { type = "ads" }; Spacer(Modifier.width(6.dp)); Chip(t("تهديدات", "Threats"), type == "threat") { type = "threat" } }
                Text(t("صيغة hosts أو ‎||domain^ فقط.", "hosts or ||domain^ format only."), style = MaterialTheme.typography.bodySmall) } },
            confirmButton = { TextButton(onClick = { if (u.startsWith("https://")) { FilterLists.save(src + FilterLists.Src("custom_" + System.currentTimeMillis(), n.ifBlank { u }, u, type, true, 0, 0)); adding = false } else toast(tr("الرابط يجب أن يبدأ بـ https://", "URL must start with https://")) }) { Text(t("إضافة", "Add"), color = Gold) } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(t("إلغاء", "Cancel")) } })
    }
}

// ---------------- الأمان ----------------
@Composable
fun SecurityScreen() {
    val app = ZeroApp.instance; val p by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    val log by app.db.threats().all().collectAsState(emptyList())
    var tab by remember { mutableStateOf(0) }; var adding by remember { mutableStateOf(false) }
    Screen("ZERO Security", actions = {
        if (tab == 0) TextButton(onClick = { app.scope.launch(Dispatchers.IO) { app.db.threats().clear() } }) { Text(t("مسح", "Clear"), color = Gold) } else IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, null) }
    }) {
        TabRow(selectedTabIndex = tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            listOf(t("السجل", "Log"), t("موثوقة", "Trusted"), t("محظورة", "Blocked")).forEachIndexed { i, s -> androidx.compose.material3.Tab(tab == i, { tab = i }, text = { Text(s) }) }
        }
        LazyColumn(Modifier.weight(1f)) {
            when (tab) {
                0 -> { if (log.isEmpty()) item { Empty(t("لا توجد تهديدات مسجلة", "No threats logged"), Icons.Default.Shield) }
                    items(log, key = { it.id }) { e -> Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(e.url, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                        Text(e.level + " · " + fmtDate(e.at), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Text(e.reason, style = MaterialTheme.typography.bodySmall) } } }
                1 -> items(p.trusted.toList()) { h -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(h, Modifier.weight(1f)); IconButton(onClick = { app.setPref(K.trusted, p.trusted - h) }) { Icon(Icons.Default.Close, null) } } }
                else -> items(p.blocked.toList()) { h -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(h, Modifier.weight(1f)); IconButton(onClick = { app.setPref(K.blocked, p.blocked - h) }) { Icon(Icons.Default.Close, null) } } }
            }
        }
    }
    if (adding) InputDialog(t("أضف نطاقاً (example.com)", "Add domain (example.com)"), onDone = { v ->
        val h = hostOf(if (v.contains("://")) v else "https://$v").removePrefix("www.")
        if (h.contains('.')) { if (tab == 1) app.setPref(K.trusted, p.trusted + h) else app.setPref(K.blocked, p.blocked + h) } }, onDismiss = { adding = false })
}

// ---------------- مسح البيانات ----------------
@Composable
fun ClearDataScreen() {
    val tm = ZeroApp.instance.tabs
    var h by remember { mutableStateOf(true) }; var c by remember { mutableStateOf(true) }; var ca by remember { mutableStateOf(true) }; var s by remember { mutableStateOf(true) }; var ask by remember { mutableStateOf(false) }
    Screen(t("مسح بيانات التصفح", "Clear browsing data")) {
        GlassColumn {
            SwitchRow(t("سجل التصفح", "Browsing history"), null, h) { h = it }
            SwitchRow(t("الكوكيز", "Cookies"), null, c) { c = it }
            SwitchRow(t("الذاكرة المؤقتة (الكاش)", "Cache"), null, ca) { ca = it }
            SwitchRow(t("بيانات المواقع وكلمات مرور HTTP", "Site data & HTTP auth"), null, s) { s = it }
        }
        Spacer(Modifier.height(12.dp))
        GoldButton(t("مسح الآن", "Clear now"), Modifier.padding(horizontal = 12.dp).fillMaxWidth()) { ask = true }
        Text(t("لا يمسح هذا الإجراء كلمات المرور المحفوظة ولا المفضلة ولا التنزيلات.", "This does not delete saved passwords, bookmarks or downloads."), Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
    }
    if (ask) ConfirmDialog(t("مسح البيانات؟", "Clear data?"), t("لا يمكن التراجع.", "This cannot be undone."), danger = true,
        onOk = { tm.clearData(h, c, ca, s); toast(tr("تم المسح", "Cleared")) }, onDismiss = { ask = false })
}

@Composable
fun SitePermsScreen() {
    var all by remember { mutableStateOf(SitePerms.all()) }
    Screen(t("أذونات المواقع", "Site permissions"), actions = { TextButton(onClick = { SitePerms.clear(); all = emptyMap() }) { Text(t("مسح الكل", "Reset all"), color = Gold) } }) {
        if (all.isEmpty()) Empty(t("لا توجد أذونات محفوظة", "No saved permissions"), Icons.Default.Security)
        LazyColumn { items(all.toList()) { (k, v) -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(k.substringBefore('|'), fontWeight = FontWeight.Bold); Text(k.substringAfter('|') + " → " + if (v == "allow") t("مسموح", "allowed") else t("مرفوض", "denied"), style = MaterialTheme.typography.bodySmall) }
            IconButton(onClick = { SitePerms.remove(k); all = SitePerms.all() }) { Icon(Icons.Default.Close, null) } } } }
    }
}

// ---------------- الإضافات ----------------
@Composable
fun ExtensionsScreen() {
    val app = ZeroApp.instance; val scope = rememberCoroutineScope()
    val list by app.db.scripts().all().collectAsState(emptyList())
    var review by remember { mutableStateOf<UserScript?>(null) }; var urlDlg by remember { mutableStateOf(false) }; var pasteDlg by remember { mutableStateOf(false) }
    Screen(t("الإضافات", "Extensions"), actions = {
        IconButton(onClick = { urlDlg = true }) { Icon(Icons.Default.Public, null) }
        IconButton(onClick = { pasteDlg = true }) { Icon(Icons.Default.Code, null) }
    }) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Text(t("إضافات ZERO هي سكربتات JavaScript تعمل داخل الصفحات (متوافقة مع WebView). لا تدعم إضافات Chrome المكتبية. ثبّت فقط ما تثق به: الإضافة تستطيع قراءة وتعديل الصفحات المطابقة لها.",
                "ZERO extensions are JavaScript scripts that run inside pages (WebView-compatible). Desktop Chrome extensions are not supported. Install only what you trust: an extension can read and modify matching pages."), Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
            item { SectionTitle(t("المثبّتة", "Installed")) }
            if (list.isEmpty()) item { Text(t("لا توجد إضافات", "None"), Modifier.padding(16.dp)) }
            items(list, key = { it.id }) { s -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(s.name, fontWeight = FontWeight.Bold); Text(t("الصلاحية: ", "Access: ") + s.matches, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (s.sourceUrl.startsWith("https://")) IconButton(onClick = { scope.launch { try { val code = Extensions.fetch(s.sourceUrl); val (n, m) = Extensions.parseMeta(code)
                    app.db.scripts().update(s.copy(code = code, matches = m.ifBlank { s.matches })); toast(tr("تم التحديث", "Updated")) } catch (e: Exception) { toast(tr("فشل التحديث", "Update failed")) } } }) { Icon(Icons.Default.Refresh, null) }
                Switch(s.enabled, { on -> scope.launch(Dispatchers.IO) { app.db.scripts().update(s.copy(enabled = on)) } }, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = androidx.compose.ui.graphics.Color.Black))
                IconButton(onClick = { scope.launch(Dispatchers.IO) { app.db.scripts().delete(s.id) } }) { Icon(Icons.Default.Delete, null) }
            } }
            item { SectionTitle(t("إضافات مدمجة موثوقة", "Built-in trusted")) }
            items(Extensions.catalog) { s -> ClickRow(s.name, t("اضغط للتثبيت", "Tap to install"), Icons.Default.Extension) { review = s } }
        }
    }
    review?.let { s ->
        AlertDialog(onDismissRequest = { review = null }, title = { Text(t("مراجعة الصلاحيات", "Review permissions"), fontWeight = FontWeight.Bold) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(s.name, fontWeight = FontWeight.Bold)
                Text(t("ستتمكن هذه الإضافة من قراءة وتعديل الصفحات التي تطابق:\n", "This extension can read and modify pages matching:\n") + s.matches, color = MaterialTheme.colorScheme.error)
                Text(t("\nالكود:\n", "\nCode:\n") + s.code.take(1500), fontSize = 11.sp) } },
            confirmButton = { TextButton(onClick = { scope.launch(Dispatchers.IO) { app.db.scripts().insert(s.copy(id = 0)) }; review = null }) { Text(t("تثبيت", "Install"), color = Gold) } },
            dismissButton = { TextButton(onClick = { review = null }) { Text(t("إلغاء", "Cancel")) } })
    }
    if (urlDlg) InputDialog(t("رابط سكربت (https فقط)", "Script URL (https only)"), "", "https://…/script.user.js", onDone = { u ->
        scope.launch { try { val code = Extensions.fetch(u.trim()); val (n, m) = Extensions.parseMeta(code)
            review = UserScript(name = n.ifBlank { hostOf(u) }, matches = m.ifBlank { "*" }, code = code, sourceUrl = u.trim()) } catch (e: Exception) { toast(tr("تعذر جلب السكربت", "Could not fetch script")) } } }, onDismiss = { urlDlg = false })
    if (pasteDlg) InputDialog(t("الصق كود JavaScript", "Paste JavaScript"), "", singleLine = false, onDone = { code ->
        val (n, m) = Extensions.parseMeta(code); review = UserScript(name = n.ifBlank { t0() }, matches = m.ifBlank { "*" }, code = code) }, onDismiss = { pasteDlg = false })
}
private fun t0() = tr("إضافة مخصصة", "Custom extension")

// ---------------- الملاحظات ----------------
@Composable
fun NotesScreen() {
    val app = ZeroApp.instance; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val list by app.db.notes().all().collectAsState(emptyList())
    var edit by remember { mutableStateOf<Note?>(null) }
    Screen(t("الملاحظات", "Notes"), actions = { IconButton(onClick = { edit = Note(title = "", body = "") }) { Icon(Icons.Default.Add, null) } }) {
        if (list.isEmpty()) Empty(t("لا توجد ملاحظات", "No notes"), Icons.Default.Description)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { n -> Column(Modifier.fillMaxWidth().glass().clickable { edit = n }.padding(14.dp)) {
                Text(n.title.ifBlank { t("بدون عنوان", "Untitled") }, fontWeight = FontWeight.Bold); Text(n.body, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                Text(fmtDate(n.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        }
    }
    edit?.let { n ->
        var title by remember(n) { mutableStateOf(n.title) }; var body by remember(n) { mutableStateOf(n.body) }
        AlertDialog(onDismissRequest = { edit = null }, title = { Text(t("ملاحظة", "Note")) },
            text = { Column { OutlinedTextField(title, { title = it }, label = { Text(t("العنوان", "Title")) }, singleLine = true)
                OutlinedTextField(body, { body = it }, Modifier.heightIn(min = 160.dp), label = { Text(t("النص", "Text")) }) } },
            confirmButton = { TextButton(onClick = { scope.launch(Dispatchers.IO) { if (n.id == 0L) app.db.notes().insert(n.copy(title = title, body = body, updatedAt = System.currentTimeMillis())) else app.db.notes().update(n.copy(title = title, body = body, updatedAt = System.currentTimeMillis())) }; edit = null }) { Text(t("حفظ", "Save"), color = Gold) } },
            dismissButton = { Row {
                if (n.id != 0L) TextButton(onClick = { scope.launch(Dispatchers.IO) { app.db.notes().delete(n.id) }; edit = null }) { Text(t("حذف", "Delete"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, title + "\n\n" + body), null)) }) { Text(t("مشاركة", "Share")) } } })
    }
}

// ---------------- الخزنة ----------------
@Composable
fun VaultScreen(act: MainActivity) {
    val ctx = LocalContext.current; var unlocked by remember { mutableStateOf(false) }; var items by remember { mutableStateOf(Vault.list()) }
    var pending by remember { mutableStateOf<Vault.VItem?>(null) }; val scope = rememberCoroutineScope()
    fun unlock() { Auth.require(act, tr("فتح الخزنة", "Unlock vault"), force = true) { unlocked = true } }
    LaunchedEffect(Unit) { unlock() }
    val add = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) scope.launch(Dispatchers.IO) {
        val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> val i = c.getColumnIndex("_display_name"); if (c.moveToFirst() && i >= 0) c.getString(i) else null } ?: "file"
        val ok = Vault.add(ctx, uri, name); items = Vault.list(); toast(if (ok) tr("تم التشفير والحفظ", "Encrypted & saved") else tr("فشل (الحد 50MB)", "Failed (50MB limit)")) } }
    val out = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri -> val it = pending; if (uri != null && it != null) scope.launch(Dispatchers.IO) {
        toast(if (Vault.export(ctx, it, uri)) tr("تم فك التشفير وتصدير الملف", "Decrypted and exported") else tr("فشل", "Failed")) } }
    Screen(t("الخزنة المشفّرة", "Encrypted Vault"), actions = { if (unlocked) IconButton(onClick = { add.launch(arrayOf("*/*")) }) { Icon(Icons.Default.Add, null) } }) {
        if (!unlocked) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { GoldButton(t("فتح الخزنة", "Unlock")) { unlock() } }
        else {
            if (items.isEmpty()) Empty(t("الخزنة فارغة. أضف ملفات لتُشفَّر على جهازك (حتى 50MB للملف).", "Vault is empty. Add files to encrypt on-device (50MB each)."), Icons.Default.Security)
            LazyColumn(Modifier.weight(1f)) { items(items, key = { it.file.name }) { v -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(v.name, fontWeight = FontWeight.Bold, maxLines = 1); Text(Fmt.size(v.size), style = MaterialTheme.typography.bodySmall) }
                IconButton(onClick = { pending = v; out.launch(v.name) }) { Icon(Icons.Default.Download, null) }
                IconButton(onClick = { v.file.delete(); items = Vault.list() }) { Icon(Icons.Default.Delete, null) } } } }
        }
    }
}

// ---------------- QR ----------------
@Composable
fun QrGenScreen() {
    val ctx = LocalContext.current; var text by remember { mutableStateOf(Nav.arg as? String ?: "") }
    val bmp = remember(text) { if (text.isBlank()) null else try { qrBitmap(text) } catch (e: Exception) { null } }
    Screen(t("إنشاء رمز QR", "Create QR")) {
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(12.dp), label = { Text(t("النص أو الرابط", "Text or URL")) })
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().padding(24.dp).aspectRatio(1f).clip(RoundedCornerShape(16.dp)))
            GoldButton(t("مشاركة الصورة", "Share image"), Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
                val f = File(ctx.cacheDir, "qr.png"); f.outputStream().use { o -> it.compress(Bitmap.CompressFormat.PNG, 100, o) }
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } }
    }
}

// ---------------- الذكاء الاصطناعي ----------------
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AiScreen() {
    val app = ZeroApp.instance; val tm = app.tabs; val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    val p by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    var out by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var q by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    val lang = if (java.util.Locale.getDefault().language == "ar") "Arabic" else "English"
    fun run(instruction: String, tabs: List<Tab>) {
        if (!p.aiConsent) { toast(tr("فعّل موافقة إرسال المحتوى من الإعدادات أولاً", "Enable content-sharing consent in settings first")); return }
        busy = true; out = ""
        val texts = ArrayList<String>(); var left = tabs.size
        if (tabs.isEmpty()) { busy = false; return }
        tabs.forEach { tb -> tm.pageText(tb) { txt -> texts.add("### ${tb.title.ifBlank { tb.url }}\n$txt"); if (--left == 0) scope.launch {
            val r = Ai.chat("You are a helpful assistant inside a web browser. Answer in $lang unless asked otherwise. Be concise and accurate.", "$instruction\n\n" + texts.joinToString("\n\n").take(24000))
            out = r.getOrElse { "⚠ " + (it.message ?: "error") }; busy = false } } }
    }
    val cur = tm.current
    Screen("ZERO AI") {
        if (!p.aiEnabled) { Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Default.AutoAwesome, null, tint = Gold, modifier = Modifier.size(56.dp))
            Text(t("المساعد معطّل. يعمل بمفتاح API الخاص بك لدى مزوّد متوافق مع OpenAI، ولا يُرسل أي شيء قبل أن تفعّله وتوافق.", "The assistant is off. It uses your own API key with an OpenAI-compatible provider; nothing is sent until you enable it and consent."), textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
            GoldButton(t("فتح الإعدادات", "Open settings")) { Nav.go("settings") } } }
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text(t("سيُرسل نص الصفحة إلى: ", "Page text will be sent to: ") + hostOf(p.aiBase), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            item { androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val c = cur
                fun act(i: String) { if (c != null) run(i, listOf(c)) }
                Chip(t("تلخيص", "Summarize"), false) { act("Summarize this page in clear bullet points.") }
                Chip(t("اشرح", "Explain"), false) { act("Explain the content of this page simply.") }
                Chip(t("معلومات رئيسية", "Key facts"), false) { act("Extract the key facts, names, numbers and dates from this page as a list.") }
                Chip(t("ترجم للعربية", "To Arabic"), false) { act("Translate the main text of this page into Arabic.") }
                Chip(t("ترجم للإنجليزية", "To English"), false) { act("Translate the main text of this page into English.") }
                Chip(t("ملاحظات", "Make notes"), false) { act("Turn this page into concise study notes.") }
            } }
            item { Row(verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(q, { q = it }, Modifier.weight(1f), placeholder = { Text(t("اسأل عن هذه الصفحة…", "Ask about this page…")) })
                IconButton(onClick = { val c = cur; if (c != null && q.isNotBlank()) run("Answer this question using only the page content: $q", listOf(c)) }) { Icon(Icons.Default.Search, null) } } }
            item { SectionTitle(t("مقارنة بين صفحات", "Compare pages")) }
            items(tm.tabs.filter { !it.isHome && !it.isPrivate }, key = { it.id }) { tb -> Row(Modifier.fillMaxWidth().clickable { picked = if (tb.id in picked) picked - tb.id else picked + tb.id }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(tb.id in picked, { picked = if (it) picked + tb.id else picked - tb.id }); Text(tb.title.ifBlank { tb.url }, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            item { if (picked.size >= 2) GoldButton(t("قارن المحدد", "Compare selected")) { run("Compare the information in these pages: similarities, differences, and which is more reliable/complete.", tm.tabs.filter { it.id in picked }) } }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold) }
            if (out.isNotBlank()) item { Column(Modifier.fillMaxWidth().glass().padding(14.dp)) {
                SelectionContainer { Text(out) }
                Row { TextButton(onClick = { app.scope.launch(Dispatchers.IO) { app.db.notes().insert(Note(title = cur?.title.orEmpty().ifBlank { "AI" }, body = out)) }; toast(tr("حُفظت كملاحظة", "Saved as note")) }) { Text(t("حفظ كملاحظة", "Save as note"), color = Gold) } } } }
        }
    }
}

// ---------------- Sync (نسخ احتياطي مشفّر) ----------------
@Composable
fun SyncScreen() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var withHist by remember { mutableStateOf(false) }; var passDlg by remember { mutableStateOf("") }
    var bytes by remember { mutableStateOf<ByteArray?>(null) }; var pendingImport by remember { mutableStateOf<ByteArray?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val b = bytes; if (uri != null && b != null) scope.launch(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(b) }; toast(tr("تم إنشاء النسخة الاحتياطية المشفّرة", "Encrypted backup created")) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) { pendingImport = ctx.contentResolver.openInputStream(uri)?.readBytes(); passDlg = "import" } }
    Screen("ZERO Sync") {
        Text(t("في الإصدار 1.0 المزامنة تتم عبر ملف نسخ احتياطي مشفّر بكلمة مرور (AES-256) تنقله بنفسك بين أجهزتك (أو تضعه في مجلد سحابي تختاره). لا توجد خوادم مزامنة تابعة لنا، ولذلك لا توجد حسابات ولا بيانات لدينا.\n\nيشمل: المفضلة، كلمات المرور، الملاحظات، الإضافات، الإعدادات الأساسية، والسجل (اختياري).",
            "In v1.0 sync is an AES-256 password-encrypted backup file you move between devices yourself (or keep in a cloud folder you choose). We run no sync servers, so there are no accounts and we hold no data.\n\nIncludes bookmarks, passwords, notes, extensions, core settings and optionally history."), Modifier.padding(16.dp))
        GlassColumn {
            SwitchRow(t("تضمين سجل التصفح", "Include history"), null, withHist) { withHist = it }
            ClickRow(t("إنشاء نسخة احتياطية مشفّرة", "Create encrypted backup"), null, Icons.Default.Backup) { passDlg = "export" }
            ClickRow(t("استعادة من نسخة احتياطية", "Restore from backup"), null, Icons.Default.Upload) { open.launch(arrayOf("*/*")) }
        }
        Text(t("احفظ كلمة المرور جيداً: لا يمكن استرجاع النسخة بدونها.", "Keep the password safe: the backup cannot be recovered without it."), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
    }
    if (passDlg.isNotEmpty()) InputDialog(t("كلمة مرور النسخة (8 أحرف فأكثر)", "Backup password (8+ chars)"), "", secret = true, onDone = { pw ->
        if (pw.length < 8) toast(tr("كلمة المرور قصيرة", "Password too short"))
        else if (passDlg == "export") scope.launch { bytes = Backup.export(pw.toCharArray(), withHist); create.launch("zero-backup.zbk") }
        else scope.launch { val d = pendingImport; val n = if (d == null) -1 else Backup.import(d, pw.toCharArray())
            toast(if (n >= 0) tr("تمت استعادة $n عنصر", "Restored $n items") else tr("كلمة المرور أو الملف غير صحيح", "Wrong password or invalid file")) } }, onDismiss = { passDlg = "" })
}

// ---------------- PDF ----------------
@Composable
fun PdfScreen() {
    val ctx = LocalContext.current; val path = Nav.arg as? String ?: ""
    val renderer = remember(path) { try { PdfRenderer(ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)) } catch (e: Exception) { null } }
    DisposableEffect(path) { onDispose { try { renderer?.close() } catch (_: Exception) {} } }
    Screen("PDF", actions = { IconButton(onClick = { try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", File(path)), "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (_: Exception) {} }) { Icon(Icons.Default.Public, null) } }) {
        if (renderer == null) Empty(t("تعذر فتح الملف", "Could not open file"))
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(renderer.pageCount) { i ->
                val bmp by produceState<Bitmap?>(null, i) { value = withContext(Dispatchers.IO) { synchronized(renderer) {
                    val pg = renderer.openPage(i)
                    try { val w = 1080; val b = Bitmap.createBitmap(w, (w.toFloat() * pg.height / pg.width).toInt(), Bitmap.Config.ARGB_8888); b.eraseColor(AColor.WHITE)
                        pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); b } finally { pg.close() } } } }
                Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(androidx.compose.ui.graphics.Color.White)) { bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) } }
            }
        }
    }
}

// ---------------- القانونية / حول ----------------
@Composable
fun LegalScreen(title: String, asset: String) {
    val ctx = LocalContext.current
    val text = remember(asset) { try { ctx.assets.open(asset).bufferedReader().readText() } catch (e: Exception) { "—" } }
    Screen(title) { SelectionContainer(Modifier.weight(1f)) { Text(text, Modifier.verticalScroll(rememberScrollState()).padding(16.dp), lineHeight = 24.sp) } }
}

@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    Screen(t("عن ZERO Browser", "About")) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Image(painterResource(R.drawable.logo), null, Modifier.size(160.dp).clip(RoundedCornerShape(28.dp)))
            Text("ZERO Browser", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
            Text("v${BuildConfig.VERSION_NAME}", color = Gold)
            Text("A ZERO DEV PRODUCT", fontWeight = FontWeight.Bold, letterSpacing = 2.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            Text(t("متصفح واحد، منظومة متكاملة، وتجربة تصفح أكثر أماناً وخصوصية وتحكماً.", "One browser, a complete system, and a safer, more private, more controllable browsing experience."), textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            GlassColumn { Text(t("حدود معروفة في 1.0:\n• حظر الإعلانات يعمل ضمن حدود WebView ولا يضمن حظر كل إعلان.\n• لا يوجد VPN في هذا الإصدار (يتطلب خوادم وبنية تشغيل).\n• لا مزامنة سحابية: نسخ احتياطي مشفّر يدوي.\n• الإضافات سكربتات WebView وليست إضافات Chrome.\n• لا يدعم تنزيلات blob/data ولا تلخيص ملفات PDF بالذكاء الاصطناعي.",
                "Known limits in 1.0:\n• Ad blocking works within WebView limits; not every ad is blocked.\n• No VPN in this release.\n• No cloud sync: manual encrypted backup.\n• Extensions are WebView scripts, not Chrome extensions.\n• No blob/data downloads, no AI PDF summaries."), Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall) }
            TextButton(onClick = { Nav.go("legal_privacy") }) { Text(t("سياسة الخصوصية", "Privacy Policy"), color = Gold) }
            TextButton(onClick = { Nav.go("legal_terms") }) { Text(t("شروط الاستخدام", "Terms of Use"), color = Gold) }
        }
    }
}
