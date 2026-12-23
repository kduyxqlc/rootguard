package io.github.kduyxqlc.rootguard;

import com.termux.terminal.TerminalSession;

/** Một phiên terminal của Tools. */
final class Sess {
    final TerminalSession term;
    final int id;
    final long born = System.currentTimeMillis();
    String name;
    boolean root;       // shell có quyền root
    boolean busy;       // có lệnh đang chạy (không ở dấu nhắc)
    long busyAt;        // lệnh bắt đầu lúc nào
    int code = -1;      // mã thoát của lệnh gần nhất, -1 = chưa biết

    Sess(TerminalSession t, int id, String name) { term = t; this.id = id; this.name = name; }
}
