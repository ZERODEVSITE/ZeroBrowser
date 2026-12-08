package com.zerodev.zerobrowser.web

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Xml
import android.webkit.WebView
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// ---------------- ZERO OFFLINE ----------------
object Offline {
    private val app get() = ZeroApp.instance
    fun save(tab: Tab) {
        val wv = tab.webView
        if (wv == null || tab.isHome || !(wv.url ?: "").startsWith("http")) { toast(tr("افتح صفحة ويب أولاً", "Open a web page first")); return }
        val dir = File(app.filesDir, "offline").apply { mkdirs() }
        val f = File(dir, "${System.currentTimeMillis()}.mht")
        val title = tab.title.ifBlank { tab.url }; val url = wv.url ?: tab.url
        wv.saveWebArchive(f.absolutePath, false) { path ->
            if (path == null) { toast(tr("تعذر حفظ الصفحة", "Could not save page")); return@saveWebArchive }
            wv.evaluateJavascript("(document.body?document.body.innerText:'').substring(0,200000)") { r ->
                val text = jsString(r)
                app.scope.launch(Dispatchers.IO) {
                    app.db.offline().insert(OfflinePage(title = title, url = url, path = path, size = File(path).length(), text = text))
                    enforceLimit(); toast(tr("تم حفظ الصفحة للقراءة دون اتصال", "Page saved for offline reading"))
                }
            }
        }
    }
    suspend fun enforceLimit() {
        val limit = app.prefs.offlineLimitMb * 1024L * 1024L
        val all = app.db.offline().oldestFirst(); var total = all.sumOf { it.size }
        for (p in all) { if (total <= limit) break; delete(p); total -= p.size }
    }
    suspend fun delete(p: OfflinePage) { File(p.path).delete(); app.db.offline().delete(p.id) }
}

// ---------------- ZERO READER ----------------
object Reader {
    data class Item(val tag: String, val text: String)
    data class Article(val title: String, val items: List<Item>)
    const val JS = "(function(){var a=document.querySelector('article')||document.querySelector('main')||document.body;" +
        "var ps=[].slice.call(a.querySelectorAll('h1,h2,h3,p,li,blockquote')).map(function(e){return {t:e.tagName.toLowerCase(),x:(e.innerText||'').trim()}})" +
        ".filter(function(o){return o.x.length>(o.t.charAt(0)=='h'?2:40)});return JSON.stringify({title:document.title,items:ps.slice(0,400)});})()"
    fun parse(json: String): Article? = try {
        val o = JSONObject(json); val a = o.getJSONArray("items")
        Article(o.optString("title"), (0 until a.length()).map { Item(a.getJSONObject(it).getString("t"), a.getJSONObject(it).getString("x")) })
    } catch (e: Exception) { null }
}

// ---------------- ZERO AI ----------------
object Ai {
    suspend fun chat(system: String, user: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val app = ZeroApp.instance; val p = app.prefs
            if (p.aiKeyEnc.isBlank()) error(tr("أدخل مفتاح API في الإعدادات أولاً", "Enter your API key in settings first"))
            val key = Crypto.dec(p.aiKeyEnc)
            val body = JSONObject().put("model", p.aiModel).put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user))).toString()
            val req = Request.Builder().url(p.aiBase.trimEnd('/') + "/chat/completions").header("Authorization", "Bearer $key")
                .post(body.toRequestBody("application/json".toMediaType())).build()
            app.http.newCall(req).execute().use { r ->
                val s = r.body?.string().orEmpty()
                if (!r.isSuccessful) error("HTTP ${r.code}: ${s.take(200)}")
                Result.success(JSONObject(s).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"))
            }
        } catch (e: Exception) { Result.failure(e) }
    }
}

// ---------------- الأخبار الاختيارية (RSS) ----------------
object News {
    data class Item(val title: String, val link: String)
    suspend fun fetch(url: String): List<Item> = withContext(Dispatchers.IO) {
        try {
            val s = ZeroApp.instance.http.newCall(Request.Builder().url(url).build()).execute().use { it.body?.string().orEmpty() }
            val xp = Xml.newPullParser(); xp.setInput(StringReader(s))
            val out = ArrayList<Item>(); var inItem = false; var title = ""; var link = ""
            var ev = xp.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) when (xp.name) {
                    "item", "entry" -> { inItem = true; title = ""; link = "" }
                    "title" -> if (inItem) title = xp.nextText().trim()
                    "link" -> if (inItem) { val h = xp.getAttributeValue(null, "href"); link = h ?: xp.nextText().trim() }
                } else if (ev == XmlPullParser.END_TAG && (xp.name == "item" || xp.name == "entry")) {
                    if (title.isNotEmpty() && link.startsWith("http")) out.add(Item(title, link)); inItem = false
                }
                ev = xp.next()
            }
            out.take(15)
        } catch (e: Exception) { emptyList() }
    }
}

// ---------------- ZERO EXTENSIONS ----------------
object Extensions {
    @Volatile var enabled: List<UserScript> = emptyList()

    private fun toRegex(p: String): Regex {
        var rest = p.trim(); var pre = ""
        if (rest.startsWith("*://")) { pre = "https?://"; rest = rest.substring(4) }
        return Regex(pre + rest.split("*").joinToString(".*") { Regex.escape(it) })
    }
    fun matches(patterns: String, url: String): Boolean = patterns.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.any {
        it == "*" || it == "<all_urls>" || try { toRegex(it).matches(url) } catch (e: Exception) { false }
    }
    fun run(v: WebView, url: String) {
        for (s in enabled) if (matches(s.matches, url))
            v.evaluateJavascript("(function(){try{window.ZERO=window.ZERO||{api:1,toast:function(m){ZeroSdk.toast(String(m))}};\n${s.code}\n}catch(e){console.error('ZERO extension error',e)}})();", null)
    }
    fun parseMeta(code: String): Pair<String, String> {
        var name = ""; val m = ArrayList<String>()
        for (l in code.lineSequence().take(60)) {
            val t = l.trim()
            Regex("^//\\s*@name\\s+(.+)$").find(t)?.let { name = it.groupValues[1].trim() }
            Regex("^//\\s*@(?:match|include)\\s+(.+)$").find(t)?.let { m.add(it.groupValues[1].trim()) }
        }
        return name to m.joinToString(",")
    }
    suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "https only" }
        ZeroApp.instance.http.newCall(Request.Builder().url(url).build()).execute().use {
            require(it.isSuccessful) { "HTTP ${it.code}" }
            val b = it.body!!.string(); require(b.length < 300_000) { "too large" }; b
        }
    }
    val catalog = listOf(
        UserScript(name = "وضع داكن للصفحات", matches = "*", sourceUrl = "builtin:dark",
            code = "var s=document.createElement('style');s.textContent='html{filter:invert(1) hue-rotate(180deg)!important;background:#fff}img,video,picture,canvas,svg,iframe{filter:invert(1) hue-rotate(180deg)!important}';(document.head||document.documentElement).appendChild(s);"),
        UserScript(name = "السماح بنسخ النص", matches = "*", sourceUrl = "builtin:copy",
            code = "var s=document.createElement('style');s.textContent='*{-webkit-user-select:text!important;user-select:text!important}';(document.head||document.documentElement).appendChild(s);['copy','cut','contextmenu','selectstart'].forEach(function(e){document.addEventListener(e,function(ev){ev.stopPropagation()},true)});"),
        UserScript(name = "تكبير الخط 120%", matches = "*", sourceUrl = "builtin:zoom",
            code = "document.documentElement.style.fontSize='120%';"),
    )
}

// ---------------- ZERO SYNC (نسخ احتياطي مشفّر بكلمة مرور) ----------------
object Backup {
    private fun key(pass: CharArray, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pass, salt, 150_000, 256)).encoded, "AES")

    suspend fun export(pass: CharArray, withHistory: Boolean): ByteArray = withContext(Dispatchers.IO) {
        val app = ZeroApp.instance; val db = app.db; val j = JSONObject()
        j.put("bookmarks", JSONArray().apply { db.bookmarks().allOnce().forEach { put(JSONObject().put("t", it.title).put("u", it.url).put("f", it.folder)) } })
        j.put("notes", JSONArray().apply { db.notes().allOnce().forEach { put(JSONObject().put("t", it.title).put("b", it.body)) } })
        j.put("scripts", JSONArray().apply { db.scripts().allOnce().forEach { put(JSONObject().put("n", it.name).put("m", it.matches).put("c", it.code).put("s", it.sourceUrl)) } })
        j.put("passwords", JSONArray().apply { db.passwords().allOnce().forEach { put(JSONObject().put("h", it.host).put("u", it.username).put("p", Crypto.dec(it.cipher))) } })
        if (withHistory) j.put("history", JSONArray().apply { db.history().allOnce().forEach { put(JSONObject().put("t", it.title).put("u", it.url).put("a", it.visitedAt)) } })
        val p = app.prefs
        j.put("settings", JSONObject().put("engine", p.engine).put("customName", p.customName).put("customUrl", p.customUrl).put("rules", p.customRules)
            .put("trusted", JSONArray(p.trusted.toList())).put("blocked", JSONArray(p.blocked.toList())).put("adOff", JSONArray(p.adOff.toList())))
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }; val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        "ZB1".toByteArray() + salt + iv + c.doFinal(j.toString().toByteArray())
    }

    /** يعيد عدد العناصر المستوردة، أو -1 عند خطأ كلمة المرور/الملف */
    suspend fun import(data: ByteArray, pass: CharArray): Int = withContext(Dispatchers.IO) {
        try {
            if (data.size < 32 || String(data, 0, 3) != "ZB1") return@withContext -1
            val salt = data.copyOfRange(3, 19); val iv = data.copyOfRange(19, 31)
            val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
            val j = JSONObject(String(c.doFinal(data, 31, data.size - 31)))
            val app = ZeroApp.instance; val db = app.db; var n = 0
            val bm = db.bookmarks().allOnce().map { it.url }.toHashSet()
            j.optJSONArray("bookmarks")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (bm.add(o.getString("u"))) { db.bookmarks().insert(Bookmark(title = o.getString("t"), url = o.getString("u"), folder = o.optString("f"))); n++ } } }
            j.optJSONArray("notes")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i); db.notes().insert(Note(title = o.getString("t"), body = o.getString("b"))); n++ } }
            val sc = db.scripts().allOnce().map { it.name }.toHashSet()
            j.optJSONArray("scripts")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (sc.add(o.getString("n"))) { db.scripts().insert(UserScript(name = o.getString("n"), matches = o.getString("m"), code = o.getString("c"), sourceUrl = o.optString("s"))); n++ } } }
            val pw = db.passwords().allOnce().map { it.host + "|" + it.username }.toHashSet()
            j.optJSONArray("passwords")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (pw.add(o.getString("h") + "|" + o.getString("u"))) { db.passwords().insert(PasswordEntry(host = o.getString("h"), username = o.getString("u"), cipher = Crypto.enc(o.getString("p")))); n++ } } }
            j.optJSONArray("history")?.let { a -> for (i in 0 until a.length()) { val o = a.getJSONObject(i); db.history().insert(HistoryItem(title = o.getString("t"), url = o.getString("u"), visitedAt = o.getLong("a"))); n++ } }
            j.optJSONObject("settings")?.let { s ->
                app.setPref(K.engine, s.optString("engine", "google")); app.setPref(K.customName, s.optString("customName")); app.setPref(K.customUrl, s.optString("customUrl"))
                app.setPref(K.customRules, s.optString("rules"))
                fun set(k: String) = s.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
                app.setPref(K.trusted, set("trusted")); app.setPref(K.blocked, set("blocked")); app.setPref(K.adOff, set("adOff"))
            }
            n
        } catch (e: Exception) { -1 }
    }
}

// ---------------- ZERO VAULT (ملفات مشفرة محلياً) ----------------
object Vault {
    data class VItem(val name: String, val file: File, val size: Long)
    private val dir get() = File(ZeroApp.instance.filesDir, "vault").apply { mkdirs() }
    const val MAX = 50L * 1024 * 1024

    fun list(): List<VItem> = dir.listFiles { f -> f.name.endsWith(".zv") }.orEmpty().mapNotNull {
        try { VItem(String(Base64.decode(it.name.removeSuffix(".zv"), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)), it, it.length()) } catch (e: Exception) { null }
    }.sortedBy { it.name.lowercase() }

    fun add(ctx: Context, uri: Uri, name: String): Boolean = try {
        val size = ctx.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
        if (size > MAX) false else {
            val n = Base64.encodeToString(name.take(80).toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            ctx.contentResolver.openInputStream(uri)!!.use { i -> Crypto.encryptStream(File(dir, "$n.zv").outputStream()).use { o -> i.copyTo(o) } }
            true
        }
    } catch (e: Exception) { false }

    fun export(ctx: Context, item: VItem, out: Uri): Boolean = try {
        item.file.inputStream().use { i -> Crypto.decryptStream(i).use { d -> ctx.contentResolver.openOutputStream(out)!!.use { o -> d.copyTo(o) } } }; true
    } catch (e: Exception) { false }
}
