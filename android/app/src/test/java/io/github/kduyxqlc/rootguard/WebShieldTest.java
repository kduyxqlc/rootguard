package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;

import org.junit.Test;

public class WebShieldTest {
    @Test public void blocksThirdPartyOnly() {
        assertTrue(WebShield.blocks("example.com", "stats.g.doubleclick.net"));
        assertTrue(WebShield.blocks("news.example.com.vn", "media1.admicro.vn"));
        assertFalse(WebShield.blocks("www.mixpanel.com", "api.mixpanel.com"));
        assertFalse(WebShield.blocks("example.com", "cdn.example.com"));
        assertFalse(WebShield.blocks("example.com", "notdoubleclick.net"));
        assertFalse(WebShield.blocks("example.com", "github.githubassets.com"));
        assertFalse(WebShield.blocks("example.com", null));
        assertFalse(WebShield.blocks(null, "doubleclick.net"));
        assertFalse(WebShield.blocks("example.com", "www.facebook.com"));
        assertTrue(WebShield.listSize() > 150);
    }

    @Test public void site() {
        assertEquals("example.com.vn", WebShield.site("a.b.example.com.vn"));
        assertEquals("example.com", WebShield.site("www.example.com"));
        assertEquals("10.0.0.1", WebShield.site("10.0.0.1"));
        assertEquals("youtu.be", WebShield.site("youtu.be"));
    }

    @Test public void lookalike() {
        for (String h : new String[]{"githud.com", "www.github.com.tai-ve.xyz", "g00gle.com", "gooogle.com", "faecbook.com", "faceb00k.vn",
                "facebook-login.top", "dangnhap-facebook.com", "rnicrosoft.com", "xn--gthub-n4a.com", "githubb.io"})
            assertNotNull(h, WebShield.lookalike(h));
        assertEquals("github.com", WebShield.lookalike("githud.com"));
        assertEquals("google.com", WebShield.lookalike(java.net.IDN.toASCII("gооgle.com")));   // hai chữ о Kirin
        assertEquals("", WebShield.lookalike(java.net.IDN.toASCII("mуstore.com")));            // у Kirin lẫn Latin
        for (String h : new String[]{"github.com", "gist.github.com", "github.io", "kduyxqlc.github.io", "gitlab.com", "google.com.vn", "www.google.co.uk",
                "googletagmanager.com", "googleapis.com", "github.blog", "telegram.me", "t.me", "vnexpress.net", "voz.vn", "tinhte.vn", "10.0.0.1",
                "duckduckgo.com", "bing.com", "kernelpatch.org", "discordapp.com", "facebook.net", "microsoftonline.com", "xda-developers.com",
                java.net.IDN.toASCII("tênmiềntiếngviệt.vn"), java.net.IDN.toASCII("почта.рф"), "youtube-nocookie.com", "magiskmanager.com"})
            assertNull(h, WebShield.lookalike(h));
    }

    @Test public void desktop() {
        String d = WebShield.desktopUa("Mozilla/5.0 (Linux; Android 11; NX659J; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.135 Mobile Safari/537.36");
        assertTrue(d.contains("Chrome/131.0.6778.135") && !d.contains("Mobile") && !d.contains("wv"));
    }
}
