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
TEST = "https://rg-test.example/"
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


def web(url, act="WebActivity"):
    sh(f"am start -n {PKG}/.{act} --es url '{url}'")
    time.sleep(3)


def log():
    with open(OUT + "/web.log") as f:
        return f.read()


def seen(host):
    return any(l.split(" ")[0] == host for l in log().splitlines())


def page(rx, bao, tu, t=20):
    """trang ở đúng trạng thái: thấy chữ trên màn hình, HOẶC chính trang báo về máy chủ (/bao/...) sau mốc tu. WebView mới đôi khi
    không báo nội dung cho công cụ đọc dù trang vẫn hiện đúng."""
    end = time.time() + t
    while time.time() < end:
        if f"rg-test.example /bao/{bao}\n" in log()[tu:]:
            return True
        if find(rx, 0):
            return True
        time.sleep(1)
    return False


def clear_log():
    open(OUT + "/web.log", "w").close()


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
ck("nút Web mở trình duyệt", tap(r"^Web$") and find(r"^Menu$", 30))
print("WebView:", re.findall(r"versionName=(\S+)", sh("dumpsys package com.google.android.webview"))[:1])

# ---- chặn quảng cáo / theo dõi: máy chủ là trọng tài
clear_log()
web(TEST)
ck("trang https hiện nội dung", find(r"RG TRANG THU", 40))
ck("thanh địa chỉ hiện đúng tên miền của trang", find(r"^rg-test\.example$", 10))
ck("JavaScript chạy", page(r"JS DANG CHAY", "js-chay", 0))
time.sleep(3)
ck("phần của chính trang vẫn tải", "rg-test.example /anh.png" in log())
ck("hai máy chủ theo dõi KHÔNG nhận được yêu cầu nào", not seen("static.hotjar.com") and not seen("cdn.taboola.com"))
ck("số đã chặn hiện trên thanh địa chỉ", find(r"(Đã chặn 2 |^2 ads)", 10))
shot("trang-thu-da-chan")

# ---- bảng Trang này
ck("chạm ổ khoá mở bảng Trang này", tap(r"^(Trang này|This site)$") and find(r"(Kết nối được mã hoá|Connection is encrypted)", 10))
shot("bang-trang-nay")
clear_log()
ck("tắt chặn riêng trang này", tap(r"^(Chặn quảng cáo, theo dõi|Block ads and trackers)$", cls="Switch"))
time.sleep(4)
ck("tắt rồi thì yêu cầu đi qua (chứng tỏ lúc nãy bị chặn thật)", seen("static.hotjar.com") and seen("cdn.taboola.com"))
tap(r"^(Chặn quảng cáo, theo dõi|Block ads and trackers)$", cls="Switch")
time.sleep(2)
moc = len(log())
tap(r"^JavaScript$", cls="Switch")
back()
ck("tắt JavaScript riêng trang này", page(r"JS DANG TAT", "js-tat", moc) and "/bao/js-chay" not in log()[moc:])
tap(r"^(Trang này|This site)$")
moc = len(log())
tap(r"^JavaScript$", cls="Switch")
back()
ck("bật lại JavaScript", page(r"JS DANG CHAY", "js-chay", moc))

# ---- tên miền giả
clear_log()
ck("bấm liên kết giả thì hiện cảnh báo", tap(r"LIEN KET GIA") and find(r"(Coi chừng trang giả|may be a fake site)", 15))
shot("canh-bao-trang-gia")
ck("chưa gửi gì tới trang giả", not seen("githud.com"))
ck("Không vào thì ở lại trang cũ", tap(r"^(Không vào|Stay away)$") and find(r"RG TRANG THU", 10) and not seen("githud.com"))

# ---- tải tệp (máy ảo không có cổng root: phải nói rõ là chưa quét)
ck("bấm liên kết tải thì hỏi trước", tap(r"TAI MODULE THU") and find(r"mod-thu\.zip", 15))
shot("hoi-tai-tep")
ok = tap(r"^(Tải|Download)$")
if SDK <= 28:
    ck("Android 8-9: hỏi quyền Bộ nhớ rồi tải tiếp", tap(r"(?i)^(cho phép|allow)$", 15))
done = ok and find(r"(Xong|Done) ·", 90) and "mod-thu.zip" in sh("ls /sdcard/Download/RootGuard")
# hai ảnh máy ảo mà trình tải CỦA HỆ THỐNG không tới được máy chủ thử (không phải lỗi app): 8.1 không tin CA thử, 17 chặn địa chỉ nội bộ
hong = re.search(r"DownloadManager: .*(Trust anchor for certification path not found|failed to connect to rg-test\.example/10\.0\.2\.2)", adb("logcat", "-d"))
if not done and hong and (SDK == 27 or SDK >= 37):
    print("  [BỎ QUA] tải xong + quét tệp tải về: trình tải của máy ảo không tới được máy chủ thử -", hong.group(1))
    ck("tải chưa xong thì ghi Đang tải, không báo xong", find(r"(Đang tải|Downloading)", 5))
else:
    ck("tải xong, tệp nằm đúng chỗ", done)
    ck("cổng đóng: ghi Chưa quét, không báo sạch", find(r"(Chưa quét: cổng root|Not scanned: the root gate)", 30) and not find(r"(không thấy gì đáng ngờ|nothing suspicious)", 0))
shot("bang-tai-ve")
tap(r"^(Đóng|Close)$")

# ---- menu, tìm trong trang, danh sách thẻ
ck("menu mở được", tap(r"^Menu$") and find(r"^(Chế độ riêng tư|Private mode)$", 10))
shot("menu")
ck("tìm trong trang", tap(r"^(Tìm chữ|Find)$") and find(r"(Tìm trong trang|Find in page)", 10))
sh("input text TRANG")
time.sleep(2)
shot("tim-trong-trang")
ck("đếm được kết quả tìm", find(r"^1/\d+$", 10))
tap(r"^(Đóng|Close)$")
ck("danh sách thẻ", tap(r"^(Các thẻ|Tabs)$") and find(r"rg-test\.example", 10))
shot("danh-sach-the")
back()

n = find(r"^(Dừng tải|Stop loading)$", 0)
ck("bấm liên kết tải xong thẻ vẫn ở trang cũ, không kẹt đang tải", n is None and find(r"^(Tải lại|Reload)$", 5))

# ---- trình duyệt bị giết đột ngột: mở lại đúng thẻ
moc = len(log())
sh(f"kill -9 $(pidof {PKG}:web)")
time.sleep(3)
sh(f"am start -n {PKG}/.WebActivity")
ck("trình duyệt bị giết: mở lại đúng trang đang xem", page(r"RG TRANG THU", "js-chay", moc, 30))
shot("mo-lai-the")
n_the = len(re.findall("https:", sh(f"cat /data/data/{PKG}/shared_prefs/rg_web_tabs.xml")))
ck("đủ các thẻ của lần trước", n_the >= 2)

# ---- chế độ riêng tư: dữ liệu tách riêng và bị xoá thật
if SDK < 28:
    ck("Android 8: nút Chế độ riêng tư bị khoá và nói lý do", tap(r"^Menu$") and find(r"(Cần Android 9|Android 9)", 10))
    back()
else:
    DIR = f"/data/data/{PKG}/app_webview_priv"
    ck("bật chế độ riêng tư", tap(r"^Menu$") and tap(r"^(Chế độ riêng tư|Private mode)$", cls="Switch") and find(r"(bị xoá khi đóng|erased when it closes)", 40))
    shot("rieng-tu")
    ck("trang chào ghi đúng tên, không phải about:blank", find(r"^(Trang chào|Start page)$", 5) and not find(r"about:blank", 0))
    moc = len(log())
    web(TEST, "PrivateWebActivity")
    ck("cookie của cửa sổ thường không lọt sang", page(r"LAN VAO 1\.", "lan-1", moc, 30))
    moc = len(log())
    tap(r"^(Tải lại|Reload)$")
    ck("riêng tư không ghi lại thẻ", len(re.findall("https:", sh(f"cat /data/data/{PKG}/shared_prefs/rg_web_tabs.xml"))) == n_the)
    ck("trong cửa sổ riêng tư cookie vẫn dùng được", page(r"LAN VAO 2\.", "lan-2", moc))
    ck("dữ liệu nằm ở thư mục riêng", sh(f"ls -d {DIR}") == DIR)
    ck("tắt chế độ riêng tư", tap(r"^Menu$") and tap(r"^(Chế độ riêng tư|Private mode)$", cls="Switch"))
    for _ in range(8):      # máy ảo chậm: đợi tới 8 giây, vẫn còn là lỗi
        time.sleep(1)
        if sh(f"ls -d {DIR}* 2>/dev/null") == "" and sh(f"pidof {PKG}:webp") == "": break
    ck("thư mục dữ liệu riêng tư đã bị xoá", sh(f"ls -d {DIR}* 2>/dev/null") == "" and sh(f"ls /data/data/{PKG}/cache | grep -i priv") == "" and sh(f"ls /data/data/{PKG}/shared_prefs | grep priv") == "")
    ck("tiến trình riêng tư đã tắt", sh(f"pidof {PKG}:webp") == "")
    ck("về cửa sổ thường", find(r"RG TRANG THU|Google", 20))
    shot("ve-cua-so-thuong")
    tap(r"^Menu$"), tap(r"^(Chế độ riêng tư|Private mode)$", cls="Switch")
    moc = len(log())
    web(TEST, "PrivateWebActivity")
    ck("mở riêng tư lần hai: không nhớ gì từ lần trước", page(r"LAN VAO 1\.", "lan-1", moc, 30))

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
