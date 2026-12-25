package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class ChipTest {
    static final String MAU = "S\tBootloader: KHOÁ\nS\tXác minh lúc bật máy: xanh (nguyên bản)\nS\tCờ vbmeta: 2 (đã tắt xác minh)\nS\tBoot đang dùng: đã vá (APatch)\n"
            + "V\t3\tMáy báo bootloader KHOÁ nhưng đang chạy boot đã vá: bootloader của máy này hiện không chặn boot tuỳ biến. Khi đang khoá, fastboot thường từ chối ghi, nên hỏng là rất khó cứu.\n"
            + "P\tabl\t1024\t4\tx\tPhần mềm bật máy: ghi sai là máy chết hẳn, thường phải mang ra tiệm\nP\tboot\t98304\t3\t-\tNhân Linux, nơi APatch nằm: ghi sai là không khởi động được\n"
            + "P\tmodem\t184320\t3\tm\tPhần mềm sóng, âm thanh, Bluetooth: sai bản là mất sóng tới khi nạp lại\nP\tmodemst1\t2048\t4\tx\tIMEI, cân chỉnh sóng và cảm biến riêng của máy này: mất là không ROM nào trả lại được\n"
            + "P\tsplash\t33424\t1\t-\tẢnh khởi động / bộ đệm: ghi sai thường chỉ hỏng hình\nP\tsuper\t8912896\t3\tm\tHệ điều hành: sai là treo ở logo, phải nạp lại cả ROM\n"
            + "P\tvbmeta\t64\t2\ta\tChữ ký xác minh khởi động: sai cờ là không khởi động được\nP\tuserdata\t231735296\t3\tm\tDữ liệu của bạn và khoá mã hoá: ghi vào là mất sạch\n";

    @Test public void tenChip() {
        assertTrue(Chip.ten("SM8250", null).startsWith("Snapdragon 865"));
        assertTrue(Chip.ten(null, "", "kona").startsWith("Snapdragon 865"));
        assertTrue(Chip.ten("SM8850-AC").contains("8 Elite Gen 5"));
        assertTrue(Chip.ten("MT6893Z/CZA").startsWith("Dimensity 1200"));
        assertNull(Chip.ten("unknown", null));
    }
    @Test public void cumNhan() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 8; i++) s.append("processor\t: ").append(i).append("\nCPU implementer\t: 0x41\nCPU part\t: 0x").append(i < 4 ? "d05" : "d0d").append("\n\n");
        List<Chip.Cum> l = Chip.cum(s.toString(), new long[]{1804800, 1804800, 1804800, 1804800, 2419200, 2419200, 2419200, 2841600});
        assertEquals(3, l.size());
        assertEquals("Cortex-A77", l.get(0).ten); assertEquals(1, l.get(0).n); assertEquals(2841600, l.get(0).max);
        assertEquals(4, l.get(2).n); assertEquals("Cortex-A55", l.get(2).ten);
        assertEquals(1, Chip.cum("rác\nx: y", new long[]{0, 0}).size());
    }
    @Test public void doMonVaRam() {
        assertEquals("0–10%", Chip.mon("0x01")); assertEquals("20–30%", Chip.mon("0x03 0x01")); assertEquals("> 100%", Chip.mon("0x0b"));
        assertNull(Chip.mon("0x00")); assertNull(Chip.mon("x")); assertNull(Chip.mon(null));
        assertEquals("LPDDR5", Chip.ram("00000008")); assertNull(Chip.ram("")); assertNull(Chip.ram(null));
    }
    @Test public void bangPhanVung() {
        Chip.Bang b = Chip.bang(MAU + "P\t../boot\t1\t1\t-\tx\nP\ta;id\t1\t1\t-\tx\nP\tboot\t-1\t1\t-\tx\nP\tboot\t1\t9\t-\tx\nlinh tinh\n");
        assertEquals(3, b.ketLuan); assertEquals(4, b.trang.size()); assertEquals("tên lạ, số lạ bị bỏ", 8, b.l.size());
        assertTrue(b.l.get(0).co('x')); assertTrue(b.l.get(2).co('m')); assertEquals("8.5 GB", Chip.co(b.l.get(5).kb)); assertEquals("96 MB", Chip.co(98304));
        assertEquals(0, Chip.bang("Không có lệnh: rguard part").ketLuan);
    }
    @Test public void boDongMay() { assertEquals("[ĐẠT] a\n\nb", PvPane.chu("@S\n@P 1 2 x\n[ĐẠT] a\n\nb\nPART_DONE boot\n@E 0\n")); }
}
