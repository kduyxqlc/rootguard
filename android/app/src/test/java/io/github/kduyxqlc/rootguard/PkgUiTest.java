package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** pkgs.txt do rguard pkg ghi: bỏ dòng sai dạng và tên có thể chèn lệnh (JVM thuần). */
public class PkgUiTest {
    @Test public void parse() {
        List<PkgUi.Pkg> p = PkgUi.parse("tree\t2.2.1\t\tDirectory tree\n"
                + "tmux\t3.5a\t3.4\tTerminal multiplexer\n"
                + "zstd\t1.5.6\t1.5.6\tZstandard\n"
                + "x;rm -rf /\t1\t\tbad\n"
                + "short\t1\n"
                + "old\t-\t1.0\t-\n");
        assertEquals(4, p.size());
        assertFalse(p.get(0).isInstalled());
        assertTrue(p.get(1).hasUpdate());
        assertTrue(p.get(2).isInstalled());
        assertFalse(p.get(2).hasUpdate());
        assertEquals("old", p.get(3).name);
        assertFalse(p.get(3).hasUpdate());
        assertEquals(0, PkgUi.parse(null).size());
    }

    @Test public void bangMoiCoCo() {
        List<PkgUi.Pkg> p = PkgUi.parse("E\tmất mạng\nK\ttree\t2.2.1\t\tCây thư mục\t120\nK\tcu\t-\t1.0\t-\t0\nK\ttmux\t3.5a\t3.4\tNhiều phiên\tx[$(id)]\n");
        assertEquals(3, p.size());
        assertEquals(120, p.get(0).kb);
        assertTrue(p.get(0).canGet());
        assertFalse(p.get(1).canGet());   // không còn trong kho: chỉ gỡ được
        assertTrue(p.get(2).canGet());
        assertEquals(0, p.get(2).kb);     // cỡ sai dạng: bỏ, không tin
    }

    @Test public void lenh() {
        String c = PkgUi.cmd(java.util.Arrays.asList("tree", "x;id", "7zip"));
        assertEquals("rguard pkg install tree 7zip", c);
        assertTrue(Job.fits(c));
    }

    @Test public void loiDeHieu() {
        assertEquals("Lỗi tải a-1-aarch64.tar.gz.\nBỏ qua b: cần a mà gói đó chưa cài được.\nChưa cài được: a b. Các gói khác đã xong.", PkgUi.loi(java.util.Arrays.asList("Đang hỏi GitHub...", "  tải a (2 KB)...",
                "  [!!] Lỗi tải a-1-aarch64.tar.gz.", "PKG_BAD a", "  [--] Bỏ qua b: cần a mà gói đó chưa cài được.", "PKG_OK c", "  [OK] Đã cài c 1 - lệnh: c", "Chưa cài được: a b. Các gói khác đã xong.", "PKG_ERROR install")));
    }
}
