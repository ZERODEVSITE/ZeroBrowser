package com.zerodev.zerobrowser.ui

import android.Manifest
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.WindowManager
import android.webkit.URLUtil
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zerodev.zerobrowser.MainActivity
import com.zerodev.zerobrowser.R
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.web.*
import kotlinx.coroutines.launch

@Composable
fun Root(act: MainActivity) {
    val app = ZeroApp.instance
    val prefs by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    val lowRam = remember { act.getSystemService(ActivityManager::class.java).isLowRamDevice }
    ZeroTheme(prefs.theme, prefs.reduceEffects || lowRam) {
        Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
            val sp = remember { act.getSharedPreferences("app", 0) }
            var onboarded by remember { mutableStateOf(sp.getBoolean("onboarded", false)) }
            Box(Modifier.fillMaxSize()) {
                BrowserScreen(act)
                if (!onboarded) Onboarding(act) { sp.edit().putBoolean("onboarded", true).apply(); onboarded = true }
                when (Nav.top) {
                    "tabs" -> TabsScreen()
                    "bookmarks" -> BookmarksScreen()
                    "history" -> HistoryScreen()
                    "downloads" -> DownloadsScreen()
                    "passwords" -> PasswordsScreen(act)
                    "offline" -> OfflineScreen()
                    "reader" -> ReaderScreen()
                    "dashboard" -> DashboardScreen()
                    "settings" -> SettingsScreen(act)
                    "filters" -> FiltersScreen()
                    "security" -> SecurityScreen()
                    "clear" -> ClearDataScreen()
                    "extensions" -> ExtensionsScreen()
                    "notes" -> NotesScreen()
                    "vault" -> VaultScreen(act)
                    "qrgen" -> QrGenScreen()
                    "ai" -> AiScreen()
                    "sync" -> SyncScreen()
                    "pdf" -> PdfScreen()
                    "siteperms" -> SitePermsScreen()
                    "legal_privacy" -> LegalScreen(t("سياسة الخصوصية", "Privacy Policy"), "legal/privacy_ar.txt")
                    "legal_terms" -> LegalScreen(t("شروط الاستخدام", "Terms of Use"), "legal/terms_ar.txt")
                    "legal_perms" -> LegalScreen(t("الأذونات ولماذا نطلبها", "Permissions"), "legal/permissions_ar.txt")
                    "legal_licenses" -> LegalScreen(t("التراخيص مفتوحة المصدر", "Open-source licenses"), "legal/licenses.txt")
                    "about" -> AboutScreen()
                }
                BackHandler(enabled = Nav.stack.isNotEmpty()) { Nav.back() }
                GlobalDialogs(act)
                FullscreenVideo(act)
            }
        }
    }
}

@Composable
fun Onboarding(act: MainActivity, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().zeroBg().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(150.dp).clip(RoundedCornerShape(28.dp)))
            Spacer(Modifier.height(16.dp))
            Text(t("أهلاً بك في ZERO Browser", "Welcome to ZERO Browser"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            GlassColumn(Modifier.padding(0.dp)) {
                Text(t("• لا نجمع بياناتك ولا نملك خوادم تتبّع. كل بياناتك تبقى على جهازك.\n" +
                    "• حظر إعلانات ومتتبعات وفحص روابط ضارة يعمل محلياً.\n" +
                    "• لا نطلب أي إذن إلا وقت حاجتك له.\n" +
                    "• بالمتابعة فأنت توافق على سياسة الخصوصية وشروط الاستخدام.",
                    "• We do not collect your data and run no tracking servers.\n• Ad/tracker blocking and link scanning run locally.\n• Permissions are requested only when needed.\n• By continuing you accept the Privacy Policy and Terms."),
                    Modifier.padding(16.dp))
            }
            Row { TextButton(onClick = { Nav.go("legal_privacy") }) { Text(t("سياسة الخصوصية", "Privacy"), color = Gold) }
                TextButton(onClick = { Nav.go("legal_terms") }) { Text(t("شروط الاستخدام", "Terms"), color = Gold) } }
        }
        GoldButton(t("أوافق وابدأ", "Accept & start"), Modifier.fillMaxWidth().height(52.dp)) {
            if (Build.VERSION.SDK_INT >= 33) act.requestPerms(arrayOf(Manifest.permission.POST_NOTIFICATIONS), true) {}
            onDone()
        }
    }
}

@Composable
fun GlobalDialogs(act: MainActivity) {
    val app = ZeroApp.instance; val tm = app.tabs; val scope = rememberCoroutineScope()

    tm.dlRequest?.let { r ->
        val danger = Cat.dangerous(r.fileName)
        val pdf = (r.mime ?: "").contains("pdf") || r.fileName.lowercase().endsWith(".pdf")
        val scan = remember(r) { UrlSecurity.scan(r.url, app.prefs.trusted, app.prefs.blocked) }
        AlertDialog(onDismissRequest = { tm.dlRequest = null },
            title = { Text(if (danger || scan.verdict != Verdict.SAFE) t("⚠ تحذير قبل التنزيل", "⚠ Warning before download") else t("تنزيل ملف", "Download file"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(r.fileName, fontWeight = FontWeight.Bold)
                    Text("${Fmt.size(r.len)} · ${hostOf(r.url)}", style = MaterialTheme.typography.bodySmall)
                    if (danger) Text(t("هذا النوع من الملفات (APK/تنفيذي) قد يحتوي برمجيات خبيثة. نزّله فقط إذا كنت تثق بالمصدر تماماً.",
                        "This file type (APK/executable) may contain malware. Download only if you fully trust the source."), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                    scan.reasons.forEach { Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { Downloads.enqueue(r); tm.dlRequest = null }) { Text(t("تنزيل", "Download"), color = Gold) } },
            dismissButton = {
                Row {
                    if (pdf) TextButton(onClick = {
                        tm.dlRequest = null
                        scope.launch { val f = Downloads.fetchTemp(r); if (f != null) Nav.go("pdf", f.absolutePath) else toast(tr("تعذر فتح الملف", "Could not open file")) }
                    }) { Text(t("فتح هنا", "Open here")) }
                    TextButton(onClick = { tm.dlRequest = null }) { Text(t("إلغاء", "Cancel")) }
                }
            })
    }

    tm.sitePrompt?.let { p ->
        var keep by remember(p) { mutableStateOf(false) }
        val tCam = t("الكاميرا", "camera"); val tMic = t("الميكروفون", "microphone"); val tLoc = t("موقعك", "location")
        val what = p.kinds.joinToString("، ") { when (it) { "camera" -> tCam; "mic" -> tMic; else -> tLoc } }
        AlertDialog(onDismissRequest = { p.onResult(false, false) },
            title = { Text(t("طلب إذن", "Permission request"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(t("يريد الموقع ${p.host} استخدام: $what", "${p.host} wants to use: $what"))
                    Row(Modifier.clickable { keep = !keep }.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(keep, { keep = it }); Text(t("تذكّر اختياري لهذا الموقع", "Remember for this site"))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { p.onResult(true, keep) }) { Text(t("السماح", "Allow"), color = Gold) } },
            dismissButton = { TextButton(onClick = { p.onResult(false, keep) }) { Text(t("رفض", "Deny")) } })
    }

    tm.pwOffer?.let { o ->
        AlertDialog(onDismissRequest = { tm.pwOffer = null },
            title = { Text(t("حفظ كلمة المرور؟", "Save password?"), fontWeight = FontWeight.Bold) },
            text = { Text(t("الموقع: ${o.host}\nالمستخدم: ${o.user.ifBlank { "-" }}\nستُحفظ مشفّرة على جهازك فقط.", "Site: ${o.host}\nUser: ${o.user.ifBlank { "-" }}\nStored encrypted on this device only.")) },
            confirmButton = { TextButton(onClick = { tm.savePassword(o); tm.pwOffer = null }) { Text(t("حفظ", "Save"), color = Gold) } },
            dismissButton = { TextButton(onClick = { tm.pwOffer = null }) { Text(t("ليس الآن", "Not now")) } })
    }

    tm.jsDialog?.let { d ->
        var txt by remember(d) { mutableStateOf(d.default ?: "") }
        fun cancel() { d.result?.cancel(); d.prompt?.cancel(); tm.jsDialog = null }
        AlertDialog(onDismissRequest = { cancel() }, title = { Text(t("رسالة من الصفحة", "Message from page"), fontWeight = FontWeight.Bold) },
            text = { Column { Text(d.msg); if (d.kind == "prompt") OutlinedTextField(txt, { txt = it }, singleLine = true) } },
            confirmButton = { TextButton(onClick = { d.result?.confirm(); d.prompt?.confirm(txt); tm.jsDialog = null }) { Text("OK", color = Gold) } },
            dismissButton = { if (d.kind != "alert") TextButton(onClick = { cancel() }) { Text(t("إلغاء", "Cancel")) } })
    }

    tm.linkMenu?.let { m ->
        val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        AlertDialog(onDismissRequest = { tm.linkMenu = null }, title = { Text(m.url, maxLines = 2, style = MaterialTheme.typography.bodySmall) },
            text = {
                Column {
                    ClickRow(t("فتح في تبويب جديد", "Open in new tab")) { tm.newTab(m.url, false, true, m.tabId); tm.linkMenu = null }
                    ClickRow(t("فتح في تبويب خاص", "Open in private tab")) { tm.newTab(m.url, true); tm.linkMenu = null }
                    ClickRow(t("نسخ الرابط", "Copy link")) { cm.setPrimaryClip(ClipData.newPlainText("url", m.url)); tm.linkMenu = null }
                    ClickRow(t("مشاركة", "Share")) { act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, m.url), null)); tm.linkMenu = null }
                    if (m.isImage) ClickRow(t("تنزيل الصورة", "Download image")) {
                        tm.dlRequest = DlRequest(m.url, "", null, null, -1, tm.current?.url, URLUtil.guessFileName(m.url, null, null), android.webkit.CookieManager.getInstance().getCookie(m.url)); tm.linkMenu = null
                    }
                }
            }, confirmButton = {}, dismissButton = { TextButton(onClick = { tm.linkMenu = null }) { Text(t("إغلاق", "Close")) } })
    }
}

@Composable
fun FullscreenVideo(act: MainActivity) {
    val tm = ZeroApp.instance.tabs; val v = tm.customView
    LaunchedEffect(v != null) {
        val c = WindowCompat.getInsetsController(act.window, act.window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (v != null) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
    }
    if (v != null) {
        BackHandler { tm.hideCustomView() }
        AndroidView(factory = { (v.parent as? android.view.ViewGroup)?.removeView(v); v }, modifier = Modifier.fillMaxSize().background(Color.Black))
    }
}
