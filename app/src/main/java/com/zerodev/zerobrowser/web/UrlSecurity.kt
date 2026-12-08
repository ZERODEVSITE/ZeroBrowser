package com.zerodev.zerobrowser.web

import android.net.Uri
import com.zerodev.zerobrowser.core.hostMatches
import com.zerodev.zerobrowser.core.registrable
import com.zerodev.zerobrowser.core.tr

enum class Verdict { SAFE, WARN, BLOCK }
data class ScanResult(val verdict: Verdict, val reasons: List<String>, val score: Int = 0)

/** فحص محلي للروابط. لا يُرسل أي رابط إلى أي خدمة خارجية (Safe Browsing يعمل داخل WebView من Google ويمكن إيقافه). */
object UrlSecurity {
    @Volatile private var threats: Set<String> = emptySet()
    fun setThreats(s: Set<String>) { threats = s }
    val threatCount get() = threats.size

    private val brands = mapOf(
        "paypal" to "paypal.com", "apple" to "apple.com", "icloud" to "icloud.com", "google" to "google.com",
        "gmail" to "gmail.com", "microsoft" to "microsoft.com", "outlook" to "outlook.com", "facebook" to "facebook.com",
        "instagram" to "instagram.com", "whatsapp" to "whatsapp.com", "amazon" to "amazon.com", "netflix" to "netflix.com",
        "binance" to "binance.com", "vodafone" to "vodafone.com", "etisalat" to "etisalat.com", "telegram" to "telegram.org",
        "tiktok" to "tiktok.com", "snapchat" to "snapchat.com", "linkedin" to "linkedin.com", "dropbox" to "dropbox.com",
    )
    private val badTld = setOf("zip", "mov", "top", "xyz", "tk", "ml", "ga", "cf", "gq", "click", "country", "kim", "work",
        "loan", "men", "icu", "cyou", "rest", "monster", "buzz")
    private val words = listOf("login", "signin", "verify", "secure", "account", "update", "confirm", "wallet", "password",
        "bank", "billing", "suspend", "unlock", "recover", "claim", "bonus")
    private val ip = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun scan(url: String, trusted: Set<String>, blocked: Set<String>): ScanResult {
        val uri = try { Uri.parse(url) } catch (e: Exception) { return ScanResult(Verdict.WARN, listOf(tr("رابط غير صالح", "Invalid link"))) }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return ScanResult(Verdict.SAFE, emptyList())
        val host = uri.host?.lowercase() ?: return ScanResult(Verdict.WARN, listOf(tr("رابط بلا اسم نطاق", "Link without host")))
        if (hostMatches(trusted, host)) return ScanResult(Verdict.SAFE, emptyList())
        if (hostMatches(blocked, host)) return ScanResult(Verdict.BLOCK, listOf(tr("الموقع ضمن قائمة الحظر الخاصة بك", "Site is in your block list")), 99)
        if (hostMatches(threats, host)) return ScanResult(Verdict.BLOCK, listOf(tr("الموقع مدرج في قائمة تهديدات معروفة (برمجيات خبيثة)", "Site is in a known threat list (malware)")), 99)

        var s = 0; val why = ArrayList<String>()
        if (ip.matches(host)) { s += 3; why.add(tr("الرابط يستخدم عنوان IP بدل اسم نطاق", "Link uses an IP address instead of a domain")) }
        if (host.contains("xn--") || host.any { it.code > 127 }) { s += 3; why.add(tr("اسم النطاق يحتوي رموزاً قد تنتحل موقعاً آخر", "Domain uses look-alike characters")) }
        if (uri.userInfo != null) { s += 4; why.add(tr("الرابط يحتوي على @ لإخفاء الوجهة الحقيقية", "Link contains @ to hide the real destination")) }
        val labels = host.split('.')
        if (labels.size >= 5) { s += 1; why.add(tr("نطاقات فرعية كثيرة بشكل غير طبيعي", "Unusually many subdomains")) }
        if (labels.last() in badTld) { s += 2; why.add(tr("امتداد نطاق يكثر استخدامه في الاحتيال", "Domain extension often used in scams")) }
        val tokens = host.split('.', '-')
        val reg = registrable(host)
        for ((b, official) in brands) if (b in tokens && reg != official) {
            s += 4; why.add(tr("الاسم يشبه موقع $b لكنه ليس الموقع الرسمي", "Name imitates $b but is not the official site")); break
        }
        val text = host + (uri.path ?: "")
        if (words.count { text.contains(it) } >= 2) { s += 2; why.add(tr("كلمات شائعة في صفحات التصيّد (تسجيل دخول/تحقق)", "Words common in phishing pages")) }
        if (host.count { it == '-' } >= 3) { s += 1 }
        if (url.length > 250) { s += 1 }
        if (scheme == "http" && words.any { text.contains(it) }) { s += 2; why.add(tr("صفحة حساسة بدون تشفير HTTPS", "Sensitive page without HTTPS")) }

        return when { s >= 7 -> ScanResult(Verdict.BLOCK, why, s); s >= 3 -> ScanResult(Verdict.WARN, why, s); else -> ScanResult(Verdict.SAFE, emptyList(), s) }
    }
}
