package com.zerodev.zerobrowser

import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.web.Extensions
import com.zerodev.zerobrowser.web.FilterLists
import com.zerodev.zerobrowser.web.Rules
import org.junit.Assert.*
import org.junit.Test

class CoreTests {
    @Test fun registrableDomain() {
        assertEquals("example.com", registrable("a.b.example.com"))
        assertEquals("site.com.eg", registrable("www.site.com.eg"))
    }

    @Test fun resolveInputUrlOrSearch() {
        val tpl = "https://s.test/?q=%s"
        assertEquals("https://example.com", resolveInput("example.com", tpl))
        assertEquals("http://192.168.1.1", resolveInput("192.168.1.1", tpl))
        assertEquals("https://s.test/?q=hello+world", resolveInput("hello world", tpl))
        assertEquals("https://a.b/x", resolveInput("https://a.b/x", tpl))
    }

    @Test fun hostMatchesParents() {
        val set = setOf("ads.com")
        assertTrue(hostMatches(set, "x.y.ads.com"))
        assertFalse(hostMatches(set, "notads.com"))
    }

    @Test fun filterParserHostsAndAbp() {
        val d = FilterLists.parse(sequenceOf("# c", "0.0.0.0 bad.com", "127.0.0.1\tevil.net", "||ads.io^", "||x.com^\$third-party",
            "||path.com/ad^", "||opt.com^\$script", "! comment"))
        assertTrue(d.containsAll(listOf("bad.com", "evil.net", "ads.io", "x.com")))
        assertFalse(d.contains("path.com")); assertFalse(d.contains("opt.com"))
    }

    @Test fun customRules() {
        val r = Rules("||a.com^\n@@||ok.a.com^\n/banner/\n##.pop\nsite.org##.ad\n! c")
        assertTrue(r.domains.contains("a.com")); assertTrue(r.allow.contains("ok.a.com"))
        assertTrue(r.contains.contains("/banner/")); assertTrue(r.cssGlobal.contains(".pop"))
        assertEquals(listOf(".ad"), r.cssSite["site.org"])
    }

    @Test fun extensionMatching() {
        assertTrue(Extensions.matches("*://*.example.com/*", "https://www.example.com/a"))
        assertTrue(Extensions.matches("*", "http://x.y"))
        assertFalse(Extensions.matches("*://example.com/*", "https://other.com/"))
    }

    @Test fun passwordUtils() {
        val p = PwUtil.generate(20); assertEquals(20, p.length)
        assertTrue(PwUtil.strength(p) >= 3); assertEquals(0, PwUtil.strength("123456"))
    }

    @Test fun csvParsing() {
        val rows = Csv.parse("a,b\n\"x,1\",\"q\"\"z\"\n")
        assertEquals(listOf("x,1", "q\"z"), rows[1])
    }

    @Test fun dangerousFiles() { assertTrue(Cat.dangerous("a.apk")); assertFalse(Cat.dangerous("a.pdf")); assertEquals("Documents", Cat.of("a.pdf")) }
}
