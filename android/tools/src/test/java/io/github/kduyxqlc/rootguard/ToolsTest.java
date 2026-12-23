package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;
import org.junit.Test;

public class ToolsTest {
    static String st(int pid, String n, long u, long s, long rss) {
        return pid + " (" + n + ") S 1 1 1 0 -1 4194560 1 0 0 0 " + u + " " + s + " 0 0 10 -10 5 0 100 5000 " + rss + " 184 0";
    }
    @Test public void cpuPerProcessNeedsTwoSamples() {
        String a = "cpu  100 0 100 800 0 0 0 0 0 0\nMemTotal: 8000 kB\nMemAvailable: 3000 kB\n@ps\n  PID   UID NAME\n   10 10123 com.a.b\n   11     0 kworker/u16:1\n@st\n"
                + st(10, "a) b (c", 10, 10, 50) + "\n" + st(11, "kworker", 5, 5, 0) + "\n@th\ncpu-0-0 45200\nvbat 99000\nskin 38\n";
        SysInfo.Sample s1 = SysInfo.parse(a, null);
        assertEquals(-1, s1.cpu, 0);
        assertEquals(45.2, s1.hot, 0.01);
        assertEquals(200, s1.procs.get(10).rss);
        SysInfo.Sample s2 = SysInfo.parse(a.replace("cpu  100 0 100 800", "cpu  200 0 200 1600").replace("10 10 0 0 10", "60 10 0 0 10"), s1);
        assertEquals(20, s2.cpu, 0.01);
        assertEquals(5, s2.procs.get(10).cpu, 0.01);
        assertEquals(10, SysInfo.top(s2, false, "", 5).get(0).pid);
        assertEquals(1, SysInfo.top(s2, false, "kwork", 5).size());
    }
    @Test public void readsConnections() {
        String o = "@tcp\n  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode\n"
                + "   0: 0100007F:1F90 00000000:0000 0A 00000000:00000000 00:00000000 00000000  2000        0 1 1\n"
                + "@tcp6\n   1: 0000000000000000FFFF00000A00A8C0:9C40 0000000000000000FFFF00004E17D9AC:01BB 01 00000000:00000000 00:00000000 00000000 10282        0 2 1\n"
                + "   2: 00000000000000000000000000000000:0035 00000000000000000000000000000000:0000 0A 00000000:00000000 00:00000000 00000000 0        0 2 1\n";
        java.util.List<SysInfo.Conn> c = SysInfo.conns(o);
        assertEquals(3, c.size());
        assertEquals("127.0.0.1", c.get(0).local); assertEquals(8080, c.get(0).lport); assertEquals("LISTEN", c.get(0).state);
        assertEquals("172.217.23.78", c.get(1).remote); assertEquals(443, c.get(1).rport); assertEquals(10282, c.get(1).uid);
        assertEquals("::", c.get(2).local);
        assertTrue(SysInfo.lan("192.168.0.10")); assertTrue(SysInfo.lan("::1")); assertFalse(SysInfo.lan("172.217.23.78")); assertFalse(SysInfo.lan("2404:6800:4005::1"));
    }
    @Test public void logLines() {
        LogLine l = LogLine.cat("12-23 06:28:01.123  1234  1250 E ActivityManager: ANR in com.x");
        assertEquals('E', l.level); assertEquals(1234, l.pid);
        assertEquals(-1, LogLine.cat("--------- beginning of main").pid);
        assertEquals('E', LogLine.kernel("<3>[ 1.0] boom").level);
        assertEquals('W', LogLine.kernel("<4>[ 1.0] hmm").level);
        assertEquals("[ 1.0] hmm", LogLine.kernel("<4>[ 1.0] hmm").raw);
        assertTrue(LogLine.mustHide("KP superkey: abc")); assertTrue(LogLine.mustHide("open /dev/.rgk_su_31323334"));
    }
    @Test public void hidesPrivateDataWhenSharing() {
        String c = LogLine.clean("login token=abc123 user me.x@gmail.com imei: 356938035643809 Authorization: Bearer zzTOPzz end");
        for (String x : new String[]{"abc123", "gmail", "zzTOPzz", "356938035643809"}) assertFalse(c, c.contains(x));
        assertEquals("pid 1234 uid 10282", LogLine.clean("pid 1234 uid 10282"));
    }
    @Test public void promptTitles() {
        final int[] got = {-1};
        assertTrue(TermClient.hasPrompt("root:~# "));
        assertTrue(TermClient.hasPrompt("root:/data# ls"));
        assertFalse(TermClient.hasPrompt(""));
        assertEquals("3m 5s", KeepService.span(185000));
    }
}
