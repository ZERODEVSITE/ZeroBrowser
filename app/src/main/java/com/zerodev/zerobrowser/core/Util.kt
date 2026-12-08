package com.zerodev.zerobrowser.core

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.data.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONTokener
import java.io.InputStream
import java.io.OutputStream
import java.net.URLEncoder
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

fun tr(ar: String, en: String): String = if (Locale.getDefault().language == "ar") ar else en

fun toast(msg: String) {
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        Toast.makeText(ZeroApp.instance, msg, Toast.LENGTH_SHORT).show()
    }
}

fun hostOf(url: String): String = try { Uri.parse(url).host?.lowercase().orEmpty() } catch (e: Exception) { "" }

private val SLD = setOf("co", "com", "org", "net", "gov", "edu", "ac", "or")
fun registrable(host: String): String {
    val p = host.lowercase().trimEnd('.').split('.')
    if (p.size <= 2) return p.joinToString(".")
    val tld = p.last(); val second = p[p.size - 2]
    return if (tld.length == 2 && second in SLD) p.takeLast(3).joinToString(".") else p.takeLast(2).joinToString(".")
}

fun hostMatches(set: Set<String>, host: String): Boolean {
    var h = host
    while (h.contains('.')) { if (set.contains(h)) return true; h = h.substringAfter('.') }
    return false
}

fun jsString(r: String?): String = try {
    if (r == null || r == "null") "" else (JSONTokener(r).nextValue() as? String).orEmpty()
} catch (e: Exception) { "" }

object Fmt {
    fun size(b: Long): String {
        if (b < 0) return "?"
        if (b < 1024) return "$b B"
        val kb = b / 1024.0; if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024; if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024)
    }
}

// ---------------- محركات البحث ----------------
data class Engine(val id: String, val name: String, val web: String, val suggest: String? = null,
                  val images: String? = null, val videos: String? = null, val news: String? = null)

object Engines {
    val all = listOf(
        Engine("google", "Google", "https://www.google.com/search?q=%s", "https://suggestqueries.google.com/complete/search?client=firefox&q=%s",
            "https://www.google.com/search?tbm=isch&q=%s", "https://www.google.com/search?tbm=vid&q=%s", "https://www.google.com/search?tbm=nws&q=%s"),
        Engine("bing", "Bing", "https://www.bing.com/search?q=%s", "https://api.bing.com/osjson.aspx?query=%s",
            "https://www.bing.com/images/search?q=%s", "https://www.bing.com/videos/search?q=%s", "https://www.bing.com/news/search?q=%s"),
        Engine("yahoo", "Yahoo", "https://search.yahoo.com/search?p=%s", null,
            "https://images.search.yahoo.com/search/images?p=%s", "https://video.search.yahoo.com/search/video?p=%s", "https://news.search.yahoo.com/search?p=%s"),
        Engine("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com/ac/?type=list&q=%s",
            "https://duckduckgo.com/?q=%s&iax=images&ia=images", "https://duckduckgo.com/?q=%s&iax=videos&ia=videos", "https://duckduckgo.com/?q=%s&iar=news&ia=news"),
        Engine("brave", "Brave Search", "https://search.brave.com/search?q=%s", "https://search.brave.com/api/suggest?q=%s",
            "https://search.brave.com/images?q=%s", "https://search.brave.com/videos?q=%s", "https://search.brave.com/news?q=%s"),
        Engine("ecosia", "Ecosia", "https://www.ecosia.org/search?q=%s", null,
            "https://www.ecosia.org/images?q=%s", "https://www.ecosia.org/videos?q=%s", "https://www.ecosia.org/news?q=%s"),
        Engine("startpage", "Startpage", "https://www.startpage.com/do/search?q=%s"),
        Engine("qwant", "Qwant", "https://www.qwant.com/?q=%s", null,
            "https://www.qwant.com/?q=%s&t=images", "https://www.qwant.com/?q=%s&t=videos", "https://www.qwant.com/?q=%s&t=news"),
        Engine("mojeek", "Mojeek", "https://www.mojeek.com/search?q=%s"),
    )

    fun current(p: Prefs): Engine =
        if (p.engine == "custom" && p.customUrl.contains("%s")) Engine("custom", p.customName.ifBlank { "Custom" }, p.customUrl)
        else all.firstOrNull { it.id == p.engine } ?: all[0]

    fun choices(p: Prefs): List<Engine> =
        if (p.customUrl.contains("%s")) all + Engine("custom", p.customName.ifBlank { "Custom" }, p.customUrl) else all

    fun urlFor(e: Engine, type: String, q: String): String {
        val t = when (type) { "images" -> e.images; "videos" -> e.videos; "news" -> e.news; else -> null } ?: e.web
        return t.replace("%s", URLEncoder.encode(q, "UTF-8"))
    }

    fun suggest(http: OkHttpClient, e: Engine, q: String): List<String> {
        val tpl = e.suggest ?: return emptyList()
        return try {
            val body = http.newCall(Request.Builder().url(tpl.replace("%s", URLEncoder.encode(q, "UTF-8"))).build())
                .execute().use { it.body?.string().orEmpty() }
            val arr = JSONArray(body).getJSONArray(1)
            (0 until minOf(arr.length(), 6)).map { arr.getString(it) }
        } catch (e: Exception) { emptyList() }
    }
}

fun resolveInput(raw: String, searchTpl: String): String {
    val s = raw.trim()
    if (s.isEmpty()) return ""
    if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*").matches(s)) return s
    val looksHost = !s.contains(' ') && (s.contains('.') || s.startsWith("localhost")) && !s.endsWith(".") && !s.startsWith(".")
    if (looksHost) {
        val h = s.substringBefore('/').substringBefore(':')
        val local = h == "localhost" || Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(h)
        return (if (local) "http://" else "https://") + s
    }
    return searchTpl.replace("%s", URLEncoder.encode(s, "UTF-8"))
}

// ---------------- التشفير (Android Keystore) ----------------
object Crypto {
    private const val ALIAS = "zero_master_key"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }
    fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        return c.iv + c.doFinal(plain)
    }
    fun decrypt(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        return c.doFinal(data, 12, data.size - 12)
    }
    fun enc(s: String): String = Base64.encodeToString(encrypt(s.toByteArray()), Base64.NO_WRAP)
    fun dec(s: String): String = String(decrypt(Base64.decode(s, Base64.NO_WRAP)))
    fun encryptStream(out: OutputStream): OutputStream {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        out.write(c.iv); return CipherOutputStream(out, c)
    }
    fun decryptStream(inp: InputStream): InputStream {
        val iv = ByteArray(12); var r = 0
        while (r < 12) { val n = inp.read(iv, r, 12 - r); if (n < 0) error("bad file"); r += n }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return CipherInputStream(inp, c)
    }
}

// ---------------- المصادقة (بصمة / قفل الشاشة) ----------------
object Auth {
    @Volatile var lastOk = 0L
    private const val FLAGS = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    fun require(a: FragmentActivity, title: String, force: Boolean = false, onOk: () -> Unit) {
        if (!force && System.currentTimeMillis() - lastOk < 60_000) { onOk(); return }
        if (BiometricManager.from(a).canAuthenticate(FLAGS) != BiometricManager.BIOMETRIC_SUCCESS) {
            toast(tr("لا يوجد قفل شاشة/بصمة على الجهاز. فعّل قفل الشاشة لحماية بياناتك.", "No screen lock set. Enable one to protect your data."))
            lastOk = System.currentTimeMillis(); onOk(); return
        }
        val prompt = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                lastOk = System.currentTimeMillis(); onOk()
            }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(FLAGS).build())
    }
}

// ---------------- الإحصائيات ----------------
object Stats {
    data class Counts(val ads: Long = 0, val trackers: Long = 0, val popups: Long = 0, val threats: Long = 0,
                      val downloads: Long = 0, val dataBytes: Long = 0)
    val flow = MutableStateFlow(Counts())
    val recent = ArrayList<String>()
    private lateinit var sp: SharedPreferences
    private var c = Counts(); private var dirty = 0
    private var lastRaw = 0L

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("stats", 0)
        c = Counts(sp.getLong("ads", 0), sp.getLong("trk", 0), sp.getLong("pop", 0), sp.getLong("thr", 0), sp.getLong("dl", 0), sp.getLong("data", 0))
        lastRaw = sp.getLong("lastRaw", 0); flow.value = c
    }
    private val on get() = ZeroApp.instance.prefs.stats
    @Synchronized fun blocked(tracker: Boolean, host: String, page: String?) {
        if (!on) return
        c = if (tracker) c.copy(trackers = c.trackers + 1) else c.copy(ads = c.ads + 1)
        recent.add(0, (if (tracker) "T " else "A ") + host + (if (page != null) "  ←  $page" else ""))
        if (recent.size > 100) recent.removeAt(recent.lastIndex)
        bump()
    }
    @Synchronized fun recentList(): List<String> = recent.toList()
    @Synchronized fun popup() { if (on) { c = c.copy(popups = c.popups + 1); bump() } }
    @Synchronized fun threat() { if (on) { c = c.copy(threats = c.threats + 1); bump() } }
    @Synchronized fun download() { if (on) { c = c.copy(downloads = c.downloads + 1); bump() } }
    private fun bump() { flow.value = c; if (++dirty >= 20) flush() }
    @Synchronized fun updateData() {
        if (!on) return
        val raw = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid()) + android.net.TrafficStats.getUidTxBytes(android.os.Process.myUid())
        if (raw < 0) return
        val delta = if (raw >= lastRaw) raw - lastRaw else raw
        lastRaw = raw; c = c.copy(dataBytes = c.dataBytes + delta); flow.value = c; flush()
    }
    @Synchronized fun flush() {
        dirty = 0
        sp.edit().putLong("ads", c.ads).putLong("trk", c.trackers).putLong("pop", c.popups).putLong("thr", c.threats)
            .putLong("dl", c.downloads).putLong("data", c.dataBytes).putLong("lastRaw", lastRaw).apply()
    }
    @Synchronized fun reset() { c = Counts(); recent.clear(); flow.value = c; flush() }
}

// ---------------- أذونات المواقع ----------------
object SitePerms {
    private val sp get() = ZeroApp.instance.getSharedPreferences("site_perms", 0)
    fun get(host: String, kind: String): String? = sp.getString("$host|$kind", null)
    fun set(host: String, kind: String, v: String) { sp.edit().putString("$host|$kind", v).apply() }
    fun all(): Map<String, String> = sp.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    fun remove(key: String) { sp.edit().remove(key).apply() }
    fun clear() { sp.edit().clear().apply() }
}

// ---------------- أدوات كلمات المرور / CSV / QR ----------------
object PwUtil {
    fun generate(len: Int = 16, upper: Boolean = true, digits: Boolean = true, symbols: Boolean = true): String {
        val pools = ArrayList<String>().apply {
            add("abcdefghijkmnopqrstuvwxyz"); if (upper) add("ABCDEFGHJKLMNPQRSTUVWXYZ")
            if (digits) add("23456789"); if (symbols) add("!@#$%^&*-_=+?")
        }
        val r = SecureRandom(); val all = pools.joinToString("")
        val out = ArrayList<Char>()
        pools.forEach { out.add(it[r.nextInt(it.length)]) }
        while (out.size < len) out.add(all[r.nextInt(all.length)])
        out.shuffle(r); return out.joinToString("")
    }
    /** 0 ضعيفة جداً … 4 قوية */
    fun strength(p: String): Int {
        var s = 0
        if (p.length >= 8) s++; if (p.length >= 12) s++
        if (p.any { it.isUpperCase() } && p.any { it.isLowerCase() }) s++
        if (p.any { it.isDigit() } && p.any { !it.isLetterOrDigit() }) s++
        if (p.lowercase() in setOf("123456", "password", "12345678", "qwerty", "111111", "123456789")) s = 0
        return s.coerceIn(0, 4)
    }
}

object Csv {
    fun parse(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val sb = StringBuilder(); var q = false; var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (q) { if (ch == '"') { if (i + 1 < text.length && text[i + 1] == '"') { sb.append('"'); i++ } else q = false } else sb.append(ch) }
            else when (ch) {
                '"' -> q = true
                ',' -> { row.add(sb.toString()); sb.clear() }
                '\n' -> { row.add(sb.toString().trimEnd('\r')); sb.clear(); rows.add(row); row = ArrayList() }
                else -> sb.append(ch)
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) { row.add(sb.toString().trimEnd('\r')); rows.add(row) }
        return rows
    }
    fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
}

fun qrBitmap(text: String, size: Int = 720): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8"))
    val px = IntArray(size * size)
    for (y in 0 until size) for (x in 0 until size) px[y * size + x] = if (m[x, y]) Color.BLACK else Color.WHITE
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

object Cat {
    fun of(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic" -> "Images"
        "mp4", "mkv", "webm", "avi", "mov", "3gp" -> "Videos"
        "mp3", "m4a", "wav", "ogg", "flac", "aac" -> "Audio"
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub" -> "Documents"
        "zip", "rar", "7z", "tar", "gz" -> "Archives"
        "apk", "apks", "xapk" -> "Apps"
        else -> "Other"
    }
    private val danger = setOf("apk", "apks", "xapk", "exe", "msi", "bat", "cmd", "scr", "vbs", "jar", "com", "pif", "dmg")
    fun dangerous(name: String) = name.substringAfterLast('.', "").lowercase() in danger
}
