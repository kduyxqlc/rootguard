package io.github.kduyxqlc.rootguard;

import java.net.IDN;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Lá chắn của trình duyệt, thuần Java: danh sách máy chủ theo dõi / quảng cáo (tự soạn, đi kèm app, không tải thêm) và nhận ra
 * tên miền giả giống trang quen thuộc. Chỉ xét tên máy chủ; không gửi địa chỉ đang xem đi đâu.
 */
final class WebShield {
    private WebShield() {}

    /** tên miền (và mọi tên miền con) chỉ phục vụ quảng cáo, đo lường, theo dõi */
    private static final Set<String> TRACK = new HashSet<>(Arrays.asList((
            "doubleclick.net googlesyndication.com googleadservices.com googletagservices.com googletagmanager.com google-analytics.com "
            + "analytics.google.com adservice.google.com 2mdn.net app-measurement.com admob.com invitemedia.com "
            + "connect.facebook.net pixel.facebook.com an.facebook.com analytics.tiktok.com ads.tiktok.com analytics.twitter.com ads-twitter.com "
            + "ads.linkedin.com px.ads.linkedin.com snap.licdn.com ads.pinterest.com ct.pinterest.com tr.snapchat.com sc-static.net ads.reddit.com "
            + "bat.bing.com clarity.ms adnxs.com adnxs-simple.com ads.yahoo.com analytics.yahoo.com advertising.com adtechus.com "
            + "amazon-adsystem.com assoc-amazon.com criteo.com criteo.net taboola.com taboolasyndication.com outbrain.com outbrainimg.com mgid.com "
            + "revcontent.com zergnet.com adskeeper.com adsterra.com adsterratech.com popads.net popcash.net propellerads.com propellerclick.com "
            + "onclickads.net onclkds.com exoclick.com exosrv.com juicyads.com trafficjunky.net trafficstars.com clickadu.com hilltopads.net "
            + "rubiconproject.com pubmatic.com openx.net casalemedia.com indexww.com 3lift.com sharethrough.com smartadserver.com teads.tv "
            + "yieldmo.com sovrn.com lijit.com gumgum.com contextweb.com bidswitch.net adform.net adsrvr.org adroll.com mathtag.com turn.com "
            + "rlcdn.com bluekai.com bkrtx.com demdex.net everesttech.net omtrdc.net 2o7.net krxd.net agkn.com tapad.com id5-sync.com "
            + "liadm.com crwdcntrl.net exelator.com eyeota.net dotomi.com scorecardresearch.com quantserve.com quantcount.com "
            + "imrworldwide.com moatads.com doubleverify.com adsafeprotected.com serving-sys.com flashtalking.com innovid.com media.net "
            + "adcolony.com applovin.com applvn.com unityads.unity3d.com vungle.com chartboost.com inmobi.com ironsrc.com supersonicads.com "
            + "startappservice.com mopub.com fyber.com tapjoy.com adjust.com adjust.io appsflyer.com appsflyersdk.com branch.io kochava.com singular.net "
            + "hotjar.com hotjar.io mouseflow.com fullstory.com crazyegg.com luckyorange.com inspectlet.com smartlook.com sessioncam.com "
            + "mixpanel.com mxpnl.com amplitude.com segment.io segment.com heapanalytics.com heap.io chartbeat.com chartbeat.net parsely.com "
            + "statcounter.com histats.com mc.yandex.ru an.yandex.ru top-fwz1.mail.ru hm.baidu.com cnzz.com umeng.com optimizely.com "
            + "admicro.vn ants.vn eclick.vn adtima.vn adtimaserver.vn polyad.net adflex.vn adpia.vn accesstrade.vn novanet.vn "
            + "addthis.com addtoany.com sharethis.com disqusads.com ezoic.net ezojs.com adthrive.com mediavine.com buysellads.com carbonads.net "
            + "infolinks.com viglink.com skimresources.com coinhive.com coin-hive.com crypto-loot.com webminepool.com").split(" ")));

    static int listSize() { return TRACK.size(); }

    static boolean listed(String host) {
        for (String h = host; h != null && !h.isEmpty(); ) {
            if (TRACK.contains(h)) return true;
            int i = h.indexOf('.');
            h = i < 0 ? null : h.substring(i + 1);
        }
        return false;
    }

    /** chặn phần tải kèm từ bên thứ ba có trong danh sách. Trang chính và máy chủ cùng trang không bao giờ bị chặn. */
    static boolean blocks(String pageHost, String host) {
        if (host == null || pageHost == null || !listed(host)) return false;
        return !site(host).equals(site(pageHost));
    }

    private static final Set<String> SECOND = new HashSet<>(Arrays.asList("com", "net", "org", "gov", "edu", "co", "ac", "or", "ne", "go", "info", "biz", "name", "health", "pro"));

    /** tên miền đăng ký (gần đúng): "a.b.example.com.vn" -> "example.com.vn" */
    static String site(String host) {
        if (host == null) return "";
        if (host.startsWith("[") || host.matches("[0-9.]+")) return host;
        String[] p = host.split("\\.");
        int n = p.length;
        if (n <= 2) return host;
        int k = p[n - 1].length() == 2 && SECOND.contains(p[n - 2]) ? 3 : 2;
        StringBuilder b = new StringBuilder();
        for (int i = n - k; i < n; i++) b.append(b.length() > 0 ? "." : "").append(p[i]);
        return b.toString();
    }

    // ---------- tên miền giả ----------
    /** trang hay bị giả: {nhãn, tên miền thật}. Không nêu ngân hàng / dịch vụ công (xem hướng dẫn trong docs/app.md) */
    private static final String[][] KNOWN = {
            {"google", "google.com"}, {"youtube", "youtube.com"}, {"facebook", "facebook.com"}, {"messenger", "messenger.com"},
            {"instagram", "instagram.com"}, {"whatsapp", "whatsapp.com"}, {"telegram", "telegram.org"}, {"twitter", "twitter.com"},
            {"microsoft", "microsoft.com"}, {"github", "github.com"}, {"githubusercontent", "githubusercontent.com"},
            {"discord", "discord.com"}, {"netflix", "netflix.com"}, {"tiktok", "tiktok.com"}, {"icloud", "icloud.com"},
            {"mozilla", "mozilla.org"}, {"wikipedia", "wikipedia.org"}, {"xdaforums", "xdaforums.com"},
    };
    private static final String BAIT = "(login|log-in|signin|sign-in|verify|secure|security|support|account|update|xacminh|xac-minh|dangnhap|dang-nhap)";

    /** tên miền thật mà host này đang bắt chước; "" = trộn chữ khác hệ để đánh lừa; null = không thấy gì lạ */
    static String lookalike(String host) {
        if (host == null || host.startsWith("[") || host.matches("[0-9.]+")) return null;
        String site = site(host);
        for (String[] k : KNOWN) if (site.equals(k[1])) return null;
        String label = site.indexOf('.') < 0 ? site : site.substring(0, site.indexOf('.'));
        boolean puny = label.startsWith("xn--");
        String uni = label;
        if (puny) {
            try { uni = IDN.toUnicode(label).toLowerCase(Locale.ROOT); } catch (RuntimeException e) { return ""; }
        }
        String plain = fold(uni), sk = skeleton(plain);
        for (String[] k : KNOWN) {
            String b = k[0];
            if (label.equals(b)) return null;                       // google.com.vn, github.io…
            if (sk.equals(b) || plain.equals(b)) return k[1];          // g00gle, gıthub, góogle
            if (b.length() >= 6 && oneEdit(plain, b)) return k[1];   // githud, gooogle, faceboook
            if (plain.matches("(" + b + "-?" + BAIT + "|" + BAIT + "-?" + b + ")")) return k[1];
            // github.com.trang-khac.xyz: tên thật chỉ là phần đứng trước
            if (("." + host + ".").contains("." + k[1] + ".")) return k[1];
        }
        return puny && mixed(uni) ? "" : null;
    }

    /** bỏ dấu, quy chữ Kirin / Hy Lạp nhìn giống Latin về Latin */
    static String fold(String s) {
        String from = "аеорсухіјѕԁһӏԛԝκνορτυαɡıɩοіβеп", to = "aeopcyxijsdhlqwkvoptuagiioiben";
        String d = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replace('đ', 'd');
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            int k = from.indexOf(d.charAt(i));
            b.append(k >= 0 && k < to.length() ? to.charAt(k) : d.charAt(i));
        }
        return b.toString();
    }

    private static String skeleton(String s) {
        return s.replace("rn", "m").replace("vv", "w").replace('0', 'o').replace('1', 'l').replace('3', 'e').replace('5', 's').replace("-", "");
    }

    /** chữ Latin đứng chung với chữ Kirin / Hy Lạp trong một nhãn */
    private static boolean mixed(String s) {
        boolean lat = false, other = false;
        for (int i = 0; i < s.length(); i++) {
            Character.UnicodeScript u = Character.UnicodeScript.of(s.charAt(i));
            if (u == Character.UnicodeScript.LATIN) lat = true;
            else if (u == Character.UnicodeScript.CYRILLIC || u == Character.UnicodeScript.GREEK) other = true;
        }
        return lat && other;
    }

    /** khác nhau đúng một lần thêm / bớt / đổi / hoán vị hai chữ liền nhau */
    static boolean oneEdit(String a, String b) {
        int la = a.length(), lb = b.length();
        if (a.equals(b) || Math.abs(la - lb) > 1) return false;
        int i = 0;
        while (i < la && i < lb && a.charAt(i) == b.charAt(i)) i++;
        if (la == lb) {
            if (a.substring(i + 1).equals(b.substring(i + 1))) return true;
            return i + 1 < la && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i) && a.substring(i + 2).equals(b.substring(i + 2));
        }
        return la > lb ? a.substring(i + 1).equals(b.substring(i)) : a.substring(i).equals(b.substring(i + 1));
    }

    /** UA máy tính: cùng phiên bản Chromium với WebView đang dùng */
    static String desktopUa(String ua) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Chrome/([0-9.]{1,30})").matcher(ua == null ? "" : ua);
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + (m.find() ? m.group(1) : "120.0.0.0") + " Safari/537.36";
    }
}
