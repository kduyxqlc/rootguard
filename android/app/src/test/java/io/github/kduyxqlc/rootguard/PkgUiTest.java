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
}
