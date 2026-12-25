package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class HoiTest {
    private static byte[] tep(String p) throws Exception { return java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)); }
    private static KhoLoi kho() throws Exception { return new KhoLoi(new String(tep("src/main/assets/kho-loi.json"), "UTF-8"), tep("src/main/assets/nhan-cau-hoi.bin")); }

    /** điểm tính trong app phải trùng điểm lúc huấn luyện (Python), và chất lượng không được tụt */
    @Test public void questionModelMatchesTraining() throws Exception {
        KhoLoi k = kho();
        org.json.JSONArray a = new org.json.JSONArray(new String(tep("src/test/resources/mau-diem.json"), "UTF-8"));
        assertTrue(a.length() > 100);
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONArray r = a.getJSONArray(i);
            Hoi.Goi g = k.hoi.hoi(r.getString(0)).get(0);
            assertEquals(r.getString(0), r.getString(1), g.ma);
            assertEquals(r.getString(0), r.getDouble(2), g.diem, 0.002);
            assertTrue(k.loi.containsKey(g.ma));
        }
        assertEquals("TC-01", k.hoi.hoi("Ứng dụng liên tục DỪNG!!!").get(0).ma);
        k.hoi.hoi(""); k.hoi.hoi("🙂"); k.hoi.hoi(new String(new char[5000]).replace("\0", "ă "));
    }
    @Test public void knownErrorsAreFoundInLogs() throws Exception {
        KhoLoi k = kho();
        assertEquals("RG-0044", k.tim("E/AndroidRuntime: java.lang.UnsatisfiedLinkError: dlopen failed: library \"libabc.so\" not found", 3).get(0).ma);
        assertEquals(1, k.tim("java.lang.UnsatisfiedLinkError: dlopen failed: library \"libabc.so\" not found", 3).size());
        assertEquals("RG-0008", k.tim("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]", 3).get(0).ma);
        assertTrue(k.tim("mọi thứ bình thường\nkhông có gì", 3).isEmpty());
        assertTrue(k.tim(null, 3).isEmpty());
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 9000; i++) b.append("12-23 08:50:31.123  1234  1250 I ActivityManager: Start proc com.a.b for service x y z ").append(i).append('\n');
        long t = System.nanoTime(); k.tim(b.toString(), 6);
        assertTrue("tra log quá chậm", System.nanoTime() - t < 5_000_000_000L);
    }
}
