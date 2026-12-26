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
                if e.get("package") == "com.android.systemui" and e.get("content-desc") in ("Trang chủ", "Quay lại", "Home", "Back"):   # thanh nút của máy cũng có "Trang chủ", "Quay lại"
                    continue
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


def phim_ao():
    return "mInputShown=true" in sh("dumpsys input_method")


def nut(ten, t=20):
    """mở một mục của nút nổi: chạm nút, bánh xe đứng yên, bấm đúng tên. Mục nằm khuất thì xoay bằng phím mũi tên tới khi thấy"""
    if phim_ao():   # nút nổi ẩn khi có bàn phím
        back()
    rx = r"^(Mở bảng chức năng|Open functions)$"
    if not find(rx, 3):   # nút né đi khi trang cuộn xuống: cuộn ngược lên một chút thì hiện
        sh("input swipe 400 700 400 1100 200")
        time.sleep(1)
    if not tap(rx, t):
        return False
    for lan in range(30):   # lên hết dải rồi xuống hết dải (phím đầu có thể chỉ để máy thoát chế độ chạm)
        for n in nodes():
            # mục của bánh xe có chữ và lời mô tả giống nhau; chữ cùng tên trên trang thì không có mô tả
            if n[0] == ten and n[1] == ten and n[2][0] >= 0 and n[2][1] >= 0:
                b = n[2]
                sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
                time.sleep(2)
                return True
        sh("input keyevent " + ("19" if lan < 14 else "20"))
        time.sleep(0.4)
    print("   nút nổi không có mục:", ten, "|", [x[0] or x[1] for x in nodes() if x[0] or x[1]][:40])
    back()
    return False


def ve():
    """từ màn công cụ về Root Guard (mũi tên ở góc trên)"""
    if phim_ao():
        back()
    return tap(r"^(Quay lại|Back)$", 10) and bool(find(r"^(Trang chủ|Home)$", 15))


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
sh("settings put global heads_up_notifications_enabled 0")   # thông báo nổi của Gboard, Điện thoại từng che nút
sh(f"am start -W -n {PKG}/.MainActivity")
ck("app mở được, có thanh dưới", find(r"^(Trang chủ|Home)$", 40))
shot("trang-chu")
for ten, dau, tep in (("Kiểm tra", r"^Kiểm tra an toàn$", "kiem-tra"), ("Cài đặt", r"^CỔNG ROOT VÀ ROOTGUARDK$", "cai-dat"), ("Trang chủ", r"^Thành phần$", "trang-chu-2")):
    ok = tap(f"^{ten}$") and find(dau, 8)
    if not ok:
        os.replace(OUT + "/ui.xml", f"{OUT}/cham-{tep}.xml")
        with open(f"{OUT}/cham-{tep}.txt", "w") as f:
            f.write(sh("dumpsys input") + "\n=====\n" + sh("dumpsys window windows") + "\n=====\n" + sh("dumpsys activity top"))
        ok = tap(f"^{ten}$") and find(dau, 8)
        print("   phải bấm lại lần hai:", ten, bool(ok))
    ck(f"mở trang {ten}", ok and not crashes())
    shot("trang-" + tep)
ck("thanh dưới chỉ có ba mục", not {"Terminal", "Tệp", "Files"} & {n[0] for n in nodes()})

# ---- nút nổi: từng mục mở đúng chỗ. Chưa có root nên các phần cần root chỉ hiện lời nhắc
ck("chạm nút nổi: bánh xe đứng yên", tap(r"^(Mở bảng chức năng|Open functions)$") and find(r"^(Đóng bảng chức năng|Close functions)$", 5))
shot("nut-mo")
back()
ck("nút Quay lại đóng bánh xe, không rời trang", find(r"^(Mở bảng chức năng|Open functions)$", 5) and find(r"^Trang chủ$", 3))
for ten, dau, tep, trong in (("Terminal", r"^Xoá màn$", "terminal", True), ("Tệp", r"^Lọc trong thư mục$", "tep", True), ("Nhật ký máy", r"^Lọc theo chữ trong log$", "nhat-ky", True),
                             ("Tiến trình nền", r"^Phần này cần quyền root", "nen", True), ("Thông tin máy", r"^Số nhân$", "may", True), ("Phân vùng", r"^Phần này cần quyền root", "pv", True), ("Kiểm tra APK", r"^Lọc trong thư mục$", "apk", True), ("Kiểm tra app", r"^Tìm app$", "chon-app", False),
                             ("Đo giật", r"^Tìm app$", "do-giat", False), ("Tra lỗi", r"^Gõ điều đang gặp", "sua-loi", False), ("Quản lý app", r"^Quản lý ứng dụng$", "quan-ly-app", False),
                             ("Tường lửa", r"^Tường lửa theo app$", "tuong-lua", False), ("Gói lệnh", r"^Gói lệnh cho terminal root$", "goi", False)):
    ok = nut(ten) and find(dau, 15)
    if ok and phim_ao():   # Terminal mở là hiện bàn phím, đầu trang thu lại nhường chỗ
        back()
    if trong:
        ok = ok and find(f"^{ten}$" if ten != "Kiểm tra APK" else r"^Tệp$", 5)   # tên trang ở đầu màn
    ck(f"nút nổi: {ten}", ok and not crashes())
    shot("nut-" + tep)
    if not trong:   # hộp thoại: đóng để tới mục sau
        if phim_ao():
            back()
        back()
ck("mũi tên góc trên: về Root Guard", ve())
# mục mở ngay tại Root Guard, không sang màn công cụ
ck("nút nổi ở Trang chủ: Quản lý app mở tại chỗ", nut("Quản lý app") and find(r"^Quản lý ứng dụng$", 15))
if phim_ao():
    back()
back()
ck("đóng hộp thoại: vẫn ở Root Guard", find(r"^Trang chủ$", 5))
# tệp app khác gửi tới / lệnh fm đi qua EntryActivity
sh(f"am start -n {PKG}/.EntryActivity -a {PKG}.FILES --es rg_fm_path /system/etc")
ck("lệnh fm mở trang Tệp", find(r"^Lọc trong thư mục$", 10) and find(r"^etc$", 10))
shot("fm")
ck("từ trang Tệp về Root Guard", ve())
# tắt nút nổi: công cụ hiện thành nút trong Cài đặt
tap(r"^Cài đặt$")
ck("tắt nút nổi", tap(r"(?i)^Hiện nút nổi( BẬT| TẮT)?$", 5, scroll=12) and not find(r"^(Mở bảng chức năng|Open functions)$", 2))
tap(r"^Trang chủ$"); tap(r"^Cài đặt$")
for _ in range(12):   # về đầu trang
    if find(r"^Công cụ$", 1):
        break
    sh("input swipe 500 700 500 1500 200")
ck("tắt nút nổi: Cài đặt có thẻ Công cụ", find(r"^Công cụ$", 3) and tap(r"^Tệp$", 5) and find(r"^Lọc trong thư mục$", 10))
shot("tat-nut-noi")
ck("tắt nút nổi: vẫn chuyển được giữa các công cụ", tap(r"^Công cụ$", 5) and tap(r"^Nhật ký máy$", 5) and find(r"^Lọc theo chữ trong log$", 10))
ve()
tap(r"^Cài đặt$")
ck("bật lại nút nổi", tap(r"(?i)^Hiện nút nổi( BẬT| TẮT)?$", 5, scroll=12) and find(r"^(Mở bảng chức năng|Open functions)$", 5))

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
