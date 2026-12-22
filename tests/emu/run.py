#!/usr/bin/env python3
"""Bài thử giao diện trên máy ảo. Mỗi bước: bấm theo chữ trên màn hình (vi hoặc en), kiểm kết quả, chụp ảnh từ phía máy chủ
(app chặn chụp màn hình trong máy; ảnh lấy từ khung hình của máy ảo nên không cần nới lỏng app)."""
import glob, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

import uiautomator2 as u2

PKG = "io.github.kduyxqlc.rootguard"
OUT = sys.argv[1]
SHOTS = os.path.join(OUT, "shots")
os.makedirs(SHOTS, exist_ok=True)
res, n_shot, dev = [], 0, None


def adb(*a, t=60):
    try:
        return subprocess.run(["adb", *a], capture_output=True, text=True, errors="replace", timeout=t).stdout
    except subprocess.TimeoutExpired:
        return ""


def sh(c, t=60):
    return adb("shell", c, t=t).strip()


def shot(name):
    global n_shot
    n_shot += 1
    before = set(glob.glob(SHOTS + "/*"))
    adb("emu", "screenrecord", "screenshot", SHOTS)
    for _ in range(20):
        new = set(glob.glob(SHOTS + "/*")) - before
        if new:
            time.sleep(0.3)
            os.replace(new.pop(), f"{SHOTS}/{n_shot:02d}-{name}.png")
            return
        time.sleep(0.2)


def nodes():
    """đọc cây giao diện. uiautomator2 giữ một kết nối suốt bài: lệnh "uiautomator dump" nối rồi ngắt liên tục làm WebView
    mới (Android 15) thôi báo nội dung trang."""
    global dev
    for _ in range(4):
        try:
            if dev is None:
                dev = u2.connect()
            x = dev.dump_hierarchy()
            with open(OUT + "/ui.xml", "w") as f:
                f.write(x)
            r = []
            for e in ET.fromstring(x.encode()).iter("node"):
                b = [int(v) for v in re.findall(r"-?\d+", e.get("bounds", ""))]
                if len(b) == 4 and b[2] > b[0] and b[3] > b[1]:   # vị trí rỗng = chưa bày xong, không bấm được
                    r.append((e.get("text", ""), e.get("content-desc", ""), b, e.get("checked") == "true", e.get("class", "")))
            return r
        except Exception as ex:   # máy ảo chậm: nối lại
            print("   đọc màn hình lỗi:", type(ex).__name__, str(ex)[:160], flush=True)
            dev = None
            time.sleep(2)
    return []


def find(rx, t=20, cls=""):
    global dev
    end, nudged = time.time() + t, False
    while True:
        for n in nodes():
            if (re.search(rx, n[0]) or re.search(rx, n[1])) and cls in n[4]:
                return n
        if time.time() > end:
            return None
        if t >= 10 and re.match(r"[A-Z ]+$", rx) and not nudged and time.time() > end - t / 2:
            # WebView 124 (Android 15) đôi khi không báo nội dung sau khi tải lại dù trang vẫn hiện: nối lại công cụ đọc, cuộn nhẹ.
            # Chỉ khi tìm chữ trong trang (CHỮ HOA): cuộn lúc đang mở bảng là chạm ra ngoài, đóng mất bảng
            nudged = True
            dev = None
            sh("input swipe 500 1100 500 1000 200; input swipe 500 1000 500 1100 200")
        time.sleep(1)


def tap(rx, t=20, cls="", scroll=0):
    if t >= 20 and re.match(r"[A-Z ]+$", rx) and not find(rx, t):   # chữ trong trang web mà WebView chưa báo: tải lại một lần
        tap(r"^(Tải lại|Reload)$")
    for i in range(scroll + 1):
        n = find(rx, t if i == 0 else 3, cls)
        if n:
            b = n[2]
            sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
            time.sleep(1.5)
            return True
        sh("input swipe 500 1500 500 700 300")
        time.sleep(1)
    print("   không thấy:", rx, "| đang có:", [x[0] or x[1] for x in nodes() if x[0] or x[1]][:40])
    return False


def back():
    sh("input keyevent 4")
    time.sleep(1)


def ck(name, ok):
    res.append((name, bool(ok)))
    print(("  [ĐẠT] " if ok else "  [TRƯỢT] ") + name, flush=True)
    if not ok:
        if len([1 for _, k in res if not k]) <= 2:   # hai lần trượt đầu: lưu ai đang ở trước mặt
            with open(f"{OUT}/truot-{len(res)}.txt", "w") as f:
                f.write(name + "\n" + sh("dumpsys activity activities") + "\n=====\n" + sh("dumpsys window windows"))
        shot("TRUOT-" + re.sub(r"\W+", "-", name)[:40])
        print("   màn hình:", [x[0] or x[1] for x in nodes() if x[0] or x[1]][:40], flush=True)
    return ok


def crashes():
    """chỉ lần văng của chính app (máy ảo vừa khởi động hay có app khác văng)"""
    return [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if PKG in l]


SDK = int(sh("getprop ro.build.version.sdk") or 0)

# ---- app chính
adb("logcat", "-c")
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh(f"am start -W -n {PKG}/.MainActivity")
ck("app mở được, có thanh dưới", find(r"^(Trang chủ|Home)$", 40))
shot("trang-chu")
for ten, dau, tep in (("Kiểm tra", r"^Kiểm tra an toàn$", "kiem-tra"), ("Tệp", r"^Lọc trong thư mục$", "tep"),
                      ("Cài đặt", r"^Tường lửa$", "cai-dat"), ("Terminal", r"^Xoá màn$", "terminal")):
    ok = tap(f"^{ten}$") and find(dau, 8)
    if not ok:
        os.replace(OUT + "/ui.xml", f"{OUT}/cham-{tep}.xml")
        with open(f"{OUT}/cham-{tep}.txt", "w") as f:
            f.write(sh("dumpsys input") + "\n=====\n" + sh("dumpsys window windows") + "\n=====\n" + sh("dumpsys activity top"))
        ok = tap(f"^{ten}$") and find(dau, 8)
        print("   phải bấm lại lần hai:", ten, bool(ok))
    ck(f"mở trang {ten}", ok and not crashes())
    shot("trang-" + tep)

# ---- không văng
c = crashes()
ck("không lần văng nào", not c and "crash.txt" not in sh(f"ls /data/data/{PKG}/files"))
print("\n".join(c[:30]), sh(f"cat /data/data/{PKG}/files/crash.txt 2>/dev/null"))
with open(OUT + "/crash-buffer.txt", "w") as f:
    f.write(adb("logcat", "-d", "-b", "crash"))
with open(OUT + "/logcat.txt", "w") as f:
    f.write(adb("logcat", "-d", "-b", "main,system,events,crash"))
bad = [n for n, ok in res if not ok]
with open(OUT + "/ket-qua.md", "w") as f:
    f.write(f"### Máy ảo Android {sh('getprop ro.build.version.release')}: {len(res) - len(bad)} đạt, {len(bad)} trượt\n\n")
    f.writelines(f"* {'✅' if ok else '❌'} {n}\n" for n, ok in res)
print(f"== {len(res) - len(bad)} đạt, {len(bad)} trượt ==")
sys.exit(1 if bad else 0)
