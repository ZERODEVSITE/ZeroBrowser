package com.zerodev.zerobrowser.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zerodev.zerobrowser.MainActivity
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.data.*
import com.zerodev.zerobrowser.web.Downloads
import com.zerodev.zerobrowser.web.Offline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun openInCurrent(url: String) {
    Nav.stack.clear()
    val tm = ZeroApp.instance.tabs
    tm.current?.let { tm.open(it, url) }
}

@Composable
private fun SearchField(v: String, onChange: (String) -> Unit) {
    OutlinedTextField(v, onChange, singleLine = true, shape = RoundedCornerShape(24.dp), leadingIcon = { Icon(Icons.Default.Search, null) },
        placeholder = { Text(t("بحث", "Search")) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
}

// ---------------- المفضلة ----------------
@Composable
fun BookmarksScreen() {
    val app = ZeroApp.instance; val scope = rememberCoroutineScope()
    val all by app.db.bookmarks().all().collectAsState(emptyList())
    var q by remember { mutableStateOf("") }; var edit by remember { mutableStateOf<Bookmark?>(null) }
    val list = all.filter { q.isBlank() || it.title.contains(q, true) || it.url.contains(q, true) }
    Screen(t("المفضلة", "Bookmarks")) {
        SearchField(q) { q = it }
        if (list.isEmpty()) Empty(t("لا توجد مفضلات بعد", "No bookmarks yet"), Icons.Default.Star)
        LazyColumn(Modifier.weight(1f)) {
            list.groupBy { it.folder }.forEach { (folder, group) ->
                if (folder.isNotBlank()) item { SectionTitle(folder) }
                items(group, key = { it.id }) { b ->
                    Row(Modifier.fillMaxWidth().clickable { openInCurrent(b.url) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, null, tint = Gold, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                            Text(b.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { edit = b }) { Icon(Icons.Default.Edit, null) }
                        IconButton(onClick = { scope.launch(Dispatchers.IO) { app.db.bookmarks().delete(b.id) } }) { Icon(Icons.Default.Delete, null) }
                    }
                }
            }
        }
    }
    edit?.let { b ->
        var title by remember(b) { mutableStateOf(b.title) }; var folder by remember(b) { mutableStateOf(b.folder) }
        AlertDialog(onDismissRequest = { edit = null }, title = { Text(t("تعديل", "Edit")) },
            text = { Column { OutlinedTextField(title, { title = it }, label = { Text(t("العنوان", "Title")) }, singleLine = true)
                OutlinedTextField(folder, { folder = it }, label = { Text(t("المجموعة (اختياري)", "Group (optional)")) }, singleLine = true) } },
            confirmButton = { TextButton(onClick = { scope.launch(Dispatchers.IO) { app.db.bookmarks().delete(b.id); app.db.bookmarks().insert(b.copy(id = 0, title = title, folder = folder.trim())) }; edit = null }) { Text(t("حفظ", "Save"), color = Gold) } },
            dismissButton = { TextButton(onClick = { edit = null }) { Text(t("إلغاء", "Cancel")) } })
    }
}

// ---------------- السجل ----------------
@Composable
fun HistoryScreen() {
    val app = ZeroApp.instance; val scope = rememberCoroutineScope()
    val all by app.db.history().all().collectAsState(emptyList())
    var q by remember { mutableStateOf("") }; var menu by remember { mutableStateOf(false) }
    val list = all.filter { q.isBlank() || it.title.contains(q, true) || it.url.contains(q, true) }
    Screen(t("السجل", "History"), actions = {
        Box { IconButton(onClick = { menu = true }) { Icon(Icons.Default.Delete, null) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text(t("آخر ساعة", "Last hour")) }, onClick = { menu = false; scope.launch(Dispatchers.IO) { app.db.history().deleteSince(System.currentTimeMillis() - 3_600_000) } })
                DropdownMenuItem(text = { Text(t("اليوم", "Today")) }, onClick = { menu = false; scope.launch(Dispatchers.IO) { app.db.history().deleteSince(System.currentTimeMillis() - 86_400_000) } })
                DropdownMenuItem(text = { Text(t("الكل", "All")) }, onClick = { menu = false; scope.launch(Dispatchers.IO) { app.db.history().clear() } })
            } }
    }) {
        SearchField(q) { q = it }
        if (list.isEmpty()) Empty(t("السجل فارغ", "History is empty"), Icons.Default.History)
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.id }) { h ->
                Row(Modifier.fillMaxWidth().clickable { openInCurrent(h.url) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(h.title.ifBlank { h.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                        Text(hostOf(h.url) + " · " + fmtDate(h.visitedAt), maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { scope.launch(Dispatchers.IO) { app.db.history().delete(h.id) } }) { Icon(Icons.Default.Close, null) }
                }
            }
        }
    }
}

// ---------------- التنزيلات ----------------
@Composable
fun DownloadsScreen() {
    val app = ZeroApp.instance; val ctx = LocalContext.current
    val all by app.db.downloads().all().collectAsState(emptyList())
    var cat by remember { mutableStateOf("") }; var del by remember { mutableStateOf<DownloadItem?>(null) }
    val list = all.filter { cat.isEmpty() || it.category == cat }
    Screen(t("التنزيلات", "Downloads"), actions = {
        TextButton(onClick = { app.scope.launch(Dispatchers.IO) { app.db.downloads().clearFinished() } }) { Text(t("مسح المنتهية", "Clear finished"), color = Gold) }
    }) {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val cats = listOf("" to t("الكل", "All"), "Images" to t("صور", "Images"), "Videos" to t("فيديو", "Videos"), "Audio" to t("صوت", "Audio"),
                "Documents" to t("مستندات", "Docs"), "Archives" to t("مضغوطات", "Archives"), "Apps" to "APK", "Other" to t("أخرى", "Other"))
            items(cats) { (k, n) -> Chip(n, cat == k) { cat = k } }
        }
        if (list.isEmpty()) Empty(t("لا توجد تنزيلات", "No downloads"), Icons.Default.Download)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { d ->
                Column(Modifier.fillMaxWidth().glass().clickable(enabled = d.status == "DONE") { Downloads.open(ctx, d) }.padding(12.dp)) {
                    Text(d.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    val status = when (d.status) { "DONE" -> t("مكتمل", "Done"); "RUNNING" -> t("جارٍ التنزيل", "Downloading"); "PAUSED" -> t("متوقف مؤقتاً", "Paused")
                        "FAILED" -> t("فشل", "Failed"); else -> t("في الانتظار", "Queued") }
                    Text("$status · ${Fmt.size(d.done)}" + (if (d.total > 0) " / ${Fmt.size(d.total)}" else "") + (if (d.status == "RUNNING" && d.speed > 0) " · ${Fmt.size(d.speed)}/s" else ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (d.status == "RUNNING" || d.status == "PAUSED" || d.status == "QUEUED")
                        if (d.total > 0) LinearProgressIndicator(progress = { (d.done.toFloat() / d.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Gold)
                        else LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Gold)
                    Row {
                        when (d.status) {
                            "RUNNING", "QUEUED" -> TextButton(onClick = { Downloads.pause(d.id) }) { Icon(Icons.Default.Pause, null); Text(t(" إيقاف", " Pause")) }
                            "PAUSED" -> TextButton(onClick = { Downloads.start(d.id) }) { Icon(Icons.Default.PlayArrow, null); Text(t(" استكمال", " Resume")) }
                            "FAILED" -> TextButton(onClick = { Downloads.start(d.id) }) { Icon(Icons.Default.Refresh, null); Text(t(" إعادة المحاولة", " Retry")) }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { del = d }) { Icon(Icons.Default.Delete, null) }
                    }
                }
            }
        }
    }
    del?.let { d ->
        AlertDialog(onDismissRequest = { del = null }, title = { Text(t("حذف التنزيل", "Delete download")) }, text = { Text(d.fileName) },
            confirmButton = { TextButton(onClick = { Downloads.remove(d, true); del = null }) { Text(t("حذف مع الملف", "Delete with file"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { Row { TextButton(onClick = { Downloads.remove(d, false); del = null }) { Text(t("من القائمة فقط", "List only")) }
                TextButton(onClick = { del = null }) { Text(t("إلغاء", "Cancel")) } } })
    }
}

// ---------------- كلمات المرور ----------------
@Composable
fun PasswordsScreen(act: MainActivity) {
    val app = ZeroApp.instance; val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    val list by app.db.passwords().all().collectAsState(emptyList())
    var unlocked by remember { mutableStateOf(!app.prefs.lockPasswords) }
    fun unlock() { Auth.require(act, tr("فتح كلمات المرور", "Unlock passwords"), force = true) { unlocked = true } }
    LaunchedEffect(Unit) { if (!unlocked) unlock() }
    var sel by remember { mutableStateOf<PasswordEntry?>(null) }; var adding by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val plain = remember(list, unlocked) { if (unlocked) list.associate { it.id to runCatching { Crypto.dec(it.cipher) }.getOrDefault("") } else emptyMap() }
    val dupes = plain.values.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().filter { it.value > 1 }.keys

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val sb = StringBuilder("name,url,username,password,note\n")
            list.forEach { sb.append(Csv.esc(it.host)).append(',').append(Csv.esc("https://" + it.host)).append(',').append(Csv.esc(it.username)).append(',').append(Csv.esc(plain[it.id].orEmpty())).append(",\"\"\n") }
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray()) }
            toast(tr("تم التصدير. احذف الملف بعد الاستخدام: كلمات المرور فيه غير مشفّرة!", "Exported. Delete the file after use: it is NOT encrypted!"))
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val rows = Csv.parse(ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty())
            if (rows.size < 2) { toast(tr("ملف غير صالح", "Invalid file")); return@launch }
            val h = rows[0].map { it.trim().lowercase() }
            val iu = h.indexOf("url").takeIf { it >= 0 } ?: h.indexOf("name"); val iun = h.indexOf("username"); val ip = h.indexOf("password")
            if (iu < 0 || iun < 0 || ip < 0) { toast(tr("الأعمدة غير مدعومة", "Unsupported columns")); return@launch }
            var n = 0
            for (r in rows.drop(1)) { if (r.size <= maxOf(iu, iun, ip) || r[ip].isEmpty()) continue
                val host = hostOf(r[iu]).ifEmpty { r[iu] }.removePrefix("www.")
                if (app.db.passwords().forHost(host).any { it.username == r[iun] }) continue
                app.db.passwords().insert(PasswordEntry(host = host, username = r[iun], cipher = Crypto.enc(r[ip]))); n++ }
            toast(tr("تم استيراد $n كلمة مرور", "Imported $n passwords"))
        }
    }

    Screen(t("كلمات المرور", "Passwords"), actions = {
        if (unlocked) { IconButton(onClick = { import.launch(arrayOf("*/*")) }) { Icon(Icons.Default.Upload, null) }
            IconButton(onClick = { export.launch("zero-passwords.csv") }) { Icon(Icons.Default.Download, null) }
            IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, null) } }
    }) {
        if (!unlocked) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Lock, null, tint = Gold, modifier = Modifier.size(64.dp)); Spacer(Modifier.height(12.dp))
                GoldButton(t("فتح بالبصمة / قفل الشاشة", "Unlock with biometrics / screen lock")) { unlock() }
            }
        } else {
            SearchField(q) { q = it }
            if (list.isEmpty()) Empty(t("لا توجد كلمات مرور محفوظة", "No saved passwords"), Icons.Default.VpnKey)
            LazyColumn(Modifier.weight(1f)) {
                items(list.filter { q.isBlank() || it.host.contains(q, true) || it.username.contains(q, true) }, key = { it.id }) { e ->
                    val p = plain[e.id].orEmpty()
                    Row(Modifier.fillMaxWidth().clickable { sel = e }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VpnKey, null, tint = Gold, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(e.host, fontWeight = FontWeight.Bold); Text(e.username.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (PwUtil.strength(p) <= 1) Text(t("ضعيفة", "Weak"), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        else if (p in dupes) Text(t("مكررة", "Reused"), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (adding) PwEditDialog(null, "", { adding = false }) { h, u, p ->
        scope.launch(Dispatchers.IO) { app.db.passwords().insert(PasswordEntry(host = h.removePrefix("www."), username = u, cipher = Crypto.enc(p))) } }
    sel?.let { e ->
        var show by remember(e) { mutableStateOf(false) }; var editing by remember(e) { mutableStateOf(false) }; val p = plain[e.id].orEmpty()
        if (editing) PwEditDialog(e, p, { editing = false; sel = null }) { h, u, np -> scope.launch(Dispatchers.IO) { app.db.passwords().update(e.copy(host = h, username = u, cipher = Crypto.enc(np))) } }
        else AlertDialog(onDismissRequest = { sel = null }, title = { Text(e.host, fontWeight = FontWeight.Bold) },
            text = { Column { Text(t("المستخدم: ", "User: ") + e.username)
                Text(t("كلمة المرور: ", "Password: ") + if (show) p else "••••••••")
                Text(t("القوة: ", "Strength: ") + listOf("ضعيفة جداً", "ضعيفة", "متوسطة", "جيدة", "قوية")[PwUtil.strength(p)], style = MaterialTheme.typography.bodySmall)
                Row { TextButton(onClick = { show = !show }) { Text(if (show) t("إخفاء", "Hide") else t("إظهار", "Show")) }
                    TextButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("pw", p); clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                        cm.setPrimaryClip(clip); toast(tr("نُسخت وستُمسح بعد 30 ثانية", "Copied; clears in 30s"))
                        app.scope.launch { delay(30_000); cm.setPrimaryClip(ClipData.newPlainText("", "")) }
                    }) { Text(t("نسخ", "Copy")) } } } },
            confirmButton = { TextButton(onClick = { editing = true }) { Text(t("تعديل", "Edit"), color = Gold) } },
            dismissButton = { Row { TextButton(onClick = { scope.launch(Dispatchers.IO) { app.db.passwords().delete(e.id) }; sel = null }) { Text(t("حذف", "Delete"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { sel = null }) { Text(t("إغلاق", "Close")) } } })
    }
}

@Composable
private fun PwEditDialog(e: PasswordEntry?, plain: String, onClose: () -> Unit, onSave: (String, String, String) -> Unit) {
    var h by remember { mutableStateOf(e?.host ?: "") }; var u by remember { mutableStateOf(e?.username ?: "") }; var p by remember { mutableStateOf(plain) }
    AlertDialog(onDismissRequest = onClose, title = { Text(if (e == null) t("إضافة", "Add") else t("تعديل", "Edit")) },
        text = { Column {
            OutlinedTextField(h, { h = it }, label = { Text(t("الموقع (example.com)", "Site (example.com)")) }, singleLine = true)
            OutlinedTextField(u, { u = it }, label = { Text(t("اسم المستخدم", "Username")) }, singleLine = true)
            OutlinedTextField(p, { p = it }, label = { Text(t("كلمة المرور", "Password")) }, singleLine = true)
            TextButton(onClick = { p = PwUtil.generate() }) { Text(t("إنشاء كلمة مرور قوية", "Generate strong password"), color = Gold) } } },
        confirmButton = { TextButton(onClick = { if (h.isNotBlank() && p.isNotEmpty()) { onSave(h.trim().lowercase(), u.trim(), p); onClose() } }) { Text(t("حفظ", "Save"), color = Gold) } },
        dismissButton = { TextButton(onClick = onClose) { Text(t("إلغاء", "Cancel")) } })
}

// ---------------- الصفحات المحفوظة ----------------
@Composable
fun OfflineScreen() {
    val app = ZeroApp.instance; val scope = rememberCoroutineScope()
    val all by app.db.offline().all().collectAsState(emptyList())
    var q by remember { mutableStateOf("") }
    val list = all.filter { q.isBlank() || it.title.contains(q, true) || it.text.contains(q, true) }
    Screen(t("الصفحات المحفوظة", "Offline pages"), actions = { Text(Fmt.size(all.sumOf { it.size }), Modifier.padding(end = 12.dp), color = Gold) }) {
        SearchField(q) { q = it }
        if (list.isEmpty()) Empty(t("احفظ صفحة من القائمة ← «حفظ دون اتصال»", "Save a page from Menu → Save offline"), Icons.Default.CloudOff)
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.id }) { p ->
                Row(Modifier.fillMaxWidth().clickable { openInCurrent("file://" + p.path) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                        Text(hostOf(p.url) + " · " + Fmt.size(p.size) + " · " + fmtDate(p.savedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton(onClick = { scope.launch(Dispatchers.IO) { Offline.delete(p) } }) { Icon(Icons.Default.Delete, null) }
                }
            }
        }
        TextButton(onClick = { scope.launch(Dispatchers.IO) { all.filter { it.savedAt < System.currentTimeMillis() - 30L * 86_400_000 }.forEach { Offline.delete(it) } } },
            modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(t("حذف الصفحات الأقدم من 30 يوماً", "Delete pages older than 30 days"), color = Gold) }
    }
}

// ---------------- وضع القراءة ----------------
@Composable
fun ReaderScreen() {
    val tm = ZeroApp.instance.tabs; val a = tm.article; var size by remember { mutableStateOf(18) }; var mode by remember { mutableStateOf(0) }
    val bg = when (mode) { 1 -> Color(0xFFF4ECD8); 2 -> Color.White; else -> Color(0xFF111111) }
    val fg = if (mode == 0) Color(0xFFE8E8E8) else Color(0xFF222222)
    val rtl = a?.title?.any { it in '\u0600'..'\u06FF' } == true || a?.items?.firstOrNull()?.text?.any { it in '\u0600'..'\u06FF' } == true
    Screen(t("وضع القراءة", "Reader"), actions = {
        IconButton(onClick = { if (size > 12) size -= 2 }) { Icon(Icons.Default.Remove, null) }
        IconButton(onClick = { if (size < 34) size += 2 }) { Icon(Icons.Default.Add, null) }
        IconButton(onClick = { mode = (mode + 1) % 3 }) { Icon(Icons.Default.Palette, null) }
    }) {
        if (a == null) Empty(t("لا يوجد مقال", "No article"))
        else CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            SelectionContainer(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize().background(bg), contentPadding = PaddingValues(20.dp)) {
                    item { Text(a.title, color = fg, fontSize = (size + 6).sp, fontWeight = FontWeight.Black, lineHeight = (size + 14).sp); Spacer(Modifier.height(12.dp)) }
                    items(a.items) { it -> Text(it.text, color = fg, fontSize = (if (it.tag.startsWith("h")) size + 3 else size).sp, lineHeight = ((size) * 1.7f).sp,
                        fontWeight = if (it.tag.startsWith("h")) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(vertical = 6.dp)) }
                }
            }
        }
    }
}

// ---------------- لوحة ZERO ----------------
@Composable
fun DashboardScreen() {
    val app = ZeroApp.instance; val tm = app.tabs
    val s by Stats.flow.collectAsState(); val prefs by app.prefsRepo.flow.collectAsState(initial = app.prefs)
    val top by app.db.history().top().collectAsState(emptyList())
    LaunchedEffect(Unit) { Stats.updateData() }
    @Composable fun Card(n: String, label: String, modifier: Modifier) {
        Column(modifier.glass().padding(14.dp)) { Text(n, fontWeight = FontWeight.Black, fontSize = 24.sp, color = Gold); Text(label, style = MaterialTheme.typography.bodySmall) }
    }
    Screen(t("لوحة ZERO", "ZERO Dashboard")) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Card("${s.ads}", t("إعلان محظور", "Ads blocked"), Modifier.weight(1f)); Card("${s.trackers}", t("متتبع محظور", "Trackers blocked"), Modifier.weight(1f)) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Card("${s.threats}", t("روابط حُذّر منها", "Link warnings"), Modifier.weight(1f)); Card("${s.popups}", t("نوافذ منبثقة", "Popups blocked"), Modifier.weight(1f)) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Card("${s.downloads}", t("تنزيلات", "Downloads"), Modifier.weight(1f)); Card(Fmt.size(s.dataBytes), t("استهلاك البيانات", "Data used"), Modifier.weight(1f)) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Card("${tm.tabs.size}", t("التبويبات", "Tabs"), Modifier.weight(1f))
                Card(if (tm.current?.secure != false) t("آمن", "Secure") else t("غير آمن", "Not secure"), t("حالة الاتصال", "Connection"), Modifier.weight(1f)) } }
            item { GlassColumn { ClickRow(t("حالة المزامنة", "Sync status"), t("محلية: نسخ احتياطي مشفّر يدوي. لا مزامنة سحابية.", "Local: manual encrypted backup. No cloud sync."), Icons.Default.Sync) { Nav.go("sync") } } }
            item { SectionTitle(t("المواقع الأكثر زيارة", "Most visited")) }
            items(top) { Text("${it.c} × " + it.title.ifBlank { hostOf(it.url) }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), maxLines = 1) }
            item { SectionTitle(t("آخر عمليات الحظر", "Recent blocks")) }
            items(Stats.recentList().take(30)) { Text(it, Modifier.padding(horizontal = 16.dp), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item {
                SwitchRow(t("جمع الإحصائيات", "Collect statistics"), t("محلياً فقط. إيقافه يوقف العدّادات.", "Local only. Turning off stops counters."), prefs.stats) { app.setPref(K.stats, it) }
                TextButton(onClick = { Stats.reset() }) { Text(t("تصفير الإحصائيات", "Reset statistics"), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
