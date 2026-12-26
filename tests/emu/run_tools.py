#!/usr/bin/env python3
"""Bài thử các công cụ (ToolsActivity) khi có root, trên máy ảo (sau run_root.py: đã có app, module, su giả)."""
import os, re, sys, time
sys.argv = [sys.argv[0], sys.argv[1], "chi-ham"]
here = os.path.dirname(os.path.abspath(__file__))
exec(compile(open(here + "/run.py", encoding="utf-8").read().split("\nSDK = int(")[0], "run.py", "exec"))
exec(compile(re.search(r"(?s)def wait\(.*?\n(?=def key)", open(here + "/run_root.py", encoding="utf-8").read()).group(0), "run_root.py", "exec"))
ACT = f"{PKG}/.ToolsActivity"   # activity nội bộ: chỉ adb root mở thẳng được
def key(s):
    for i, w in enumerate(s.split(" ")):
        if i: sh("input keyevent 62")
        sh(f"input text '{w}'")
    sh("input keyevent 66"); time.sleep(1)
def fg(): return "KeepService" in sh(f"dumpsys activity services {PKG}")
adb("logcat", "-c")
sh("settings put global heads_up_notifications_enabled 0")   # thông báo nổi của Gboard từng che nút, bấm nhầm sang Cài đặt
sh("rm -f /data/local/tmp/su-dong"); sh(f"am force-stop {PKG}")
for p in ("POST_NOTIFICATIONS", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"): sh(f"pm grant {PKG} android.permission.{p}")
sh(f"appops set {PKG} MANAGE_EXTERNAL_STORAGE allow")
sh(f"am start -W -n {ACT} --es mo term"); time.sleep(6)
real_bash = wait(lambda: ps(r"root_guard/term/bashrc"), 15)   # máy ảo Android 8.1 không chạy được bash giả: app phải tự chuyển sang shell của máy
N = [int(m.group(1)) for n in nodes() for m in [re.match(r"^# (\d+)$", n[0])] if m] if wait(lambda: find(r"^# \d+$", 2), 40) else [0]; N = max(N)
ck("mở Terminal: phiên root đầu tiên, không mở đi mở lại", 1 <= N <= 3); shot("tools-terminal")
print("shell:", ps(r"term/bashrc|bash|sh -i")[:5])
if real_bash: ck("shell root dùng môi trường của module, không dùng thư mục app", True)
else: print("  [BỎ QUA] bash giả không chạy ở đây: thử shell dự phòng")
# nhiều phiên
ck("mở phiên thứ hai", tap(r"^＋$") and find(rf"^# {N+1}$", 20)); time.sleep(3)
# việc dài, rời app: dịch vụ giữ chạy, xong thì báo và tự tắt
sh("input tap 500 700"); time.sleep(1); key("sleep 28; false"); time.sleep(3)
ck("phiên đang chạy lệnh có dấu ●", find(rf"^● # {N+1}$", 8)); shot("tools-dang-chay")
sh("input keyevent 3"); time.sleep(4)
ck("rời app: giữ lệnh chạy bằng thông báo", fg() and ps(r"^\s*\d+ sleep 28"))
ck("việc xong: báo kèm lỗi", wait(lambda: re.search(r"(dừng với lỗi 1|ended with error 1)" if real_bash else r"đã chạy xong|finished", sh("dumpsys notification --noredact")), 45))
ck("hết việc: tự thôi chạy nền", wait(lambda: not fg(), 10))
# khoá mà không giết
sh(f"am start -W -n {ACT}"); time.sleep(3)
sh("input tap 500 700"); time.sleep(1); key("sleep 777"); time.sleep(2)
sh("input keyevent 3"); time.sleep(1); sh("touch /data/local/tmp/su-dong"); sh(f"am start -W -n {ACT}")
ck("cổng đóng: phiên root bị khoá", find(r"^(Phiên root đang khoá|Root session locked)$", 15)); shot("tools-khoa")
ck("cổng đóng: lệnh bên trong vẫn chạy", ps(r"sleep 777"))
ck("nút Mở bằng PIN: sang màn nhập PIN", tap(r"^(Mở bằng PIN|Open with PIN)$") and find(r"^(Nhập PIN|Enter PIN)$", 10)); shot("tools-xin-pin")
ck("màn nhập PIN có lựa chọn 4 giờ", find(r"^4 (giờ|h)$", 8))
ck("màn nhập PIN: nút nổi ẩn", not find(r"^(Mở bảng chức năng|Open functions)$", 1))
sh("input keyevent 4"); time.sleep(2)
ck("huỷ nhập PIN: quay về Terminal", find(r"^(Phiên root đang khoá|Root session locked)$", 10))
sh("rm -f /data/local/tmp/su-dong"); sh("input keyevent 3"); time.sleep(1); sh(f"am start -W -n {ACT}"); time.sleep(4)
ck("cổng mở lại: phiên hiện lại nguyên vẹn", not find(r"^(Phiên root đang khoá|Root session locked)$", 2) and ps(r"sleep 777")); shot("tools-mo-lai")
# log, máy, mạng, tệp: chuyển bằng nút nổi
def dong(): return [n[0] for n in nodes() if re.match(r"\d{2}:\d{2}:\d{2}\.\d{3} ", n[0])]
ck("trang Nhật ký máy có dòng", nut("Nhật ký máy") and wait(dong, 20)); shot("tools-log")
# một app khác để xem log, đối chiếu, đo giật (app hệ thống dùng chung uid 1000 thì không tính)
khac = next((p for p in ("com.android.contacts", "com.google.android.contacts", "com.android.deskclock", "com.google.android.deskclock", "com.android.calendar", "com.google.android.calendar", "com.android.documentsui", "com.google.android.documentsui")
             if "package:" in sh(f"pm path {p}") and int(sh(f"stat -c %u /data/data/{p}") if sh(f"stat -c %u /data/data/{p}").isdigit() else 0) >= 10000 and "No activities" not in sh(f"cmd package resolve-activity -c android.intent.category.LAUNCHER {p}")), None)
print("app khác:", khac)
def chon(p):   # bảng chọn app: gõ tên gói vào ô tìm rồi bấm đúng dòng
    return find(r"^(Tìm app|Find an app|Find app)$", 15) and not time.sleep(2) and tap(r"^(Tìm app|Find an app|Find app)$", 5) and not sh(f"input text {p}") and not time.sleep(2) and (not phim_ao() or not back()) and tap(rf"\n{re.escape(p)}$", 10)
if khac:
    sh(f"monkey -p {khac} -c android.intent.category.LAUNCHER 1"); time.sleep(4); sh(f"am force-stop {khac}"); sh(f"am start -W -n {ACT}"); time.sleep(2)
    ok = tap(r"^(Chọn app|Pick app)$", 5) and chon(khac); wait(dong, 20); d_ = dong(); shot("tools-log-mot-app")
    ck("log của một app đã tắt: vẫn thấy dòng của nó", ok and len(d_) >= 1); print("  ", d_[:3])
def hang(trai):   # kéo hàng nút của trang Log
    y = (lambda b: (b[1] + b[3]) // 2)(find(r"^(Giải thích lỗi|Explain errors|Tạm dừng|Pause|Chạy tiếp|Resume)$", 5)[2]); sh(f"input swipe {'900' if trai else '200'} {y} {'200' if trai else '900'} {y} 300"); time.sleep(1)
hang(True)
ck("tạm dừng, rời app rồi quay lại: log còn nguyên", tap(r"^(Tạm dừng|Pause)$", 8) and not sh("input keyevent 3") and not time.sleep(3) and "Starting" in sh(f"am start -W -n {ACT}") and wait(dong, 5) and find(r"^(Chạy tiếp|Tiếp tục|Resume)$", 5)); shot("tools-log-tam-dung")
for _ in range(4):   # kéo về đầu hàng: một lần có thể chưa tới
    if find(r"^(Log Android|Android log)$", 1): break
    hang(False)
ck("log nhân", tap(r"^(Log Android|Android log)$") and wait(lambda: any(re.match(r"\[ *\d+\.\d+", n[0]) for n in nodes()), 20)); shot("tools-log-nhan")
ck("Tiến trình nền: thẻ app làm nặng máy", nut("Tiến trình nền") and find(r"^App nào đang làm nặng máy\?$", 25) and find(r"^Không có app nào chạy nền nặng|đang chạy nền, (chiếm|hơi nặng)", 25)); shot("tools-nang")
# danh sách "từ lúc bật máy" nằm trong thẻ đứng yên ở đầu trang: chạm một app ở đó
cpu = sh("sh /data/adb/modules/root_guard/bin/rg cpu 2"); print("cpu theo uid:", cpu[:600], "| thô:", sh("head -n 4 /proc/uid_cputime/show_uid_stat"))
ck("rguard cpu: có số liệu thật", bool(re.search(r"^  \d+m([1-9]|\d\d)s  ", cpu, re.M)))
ck("Tiến trình nền: chạm app trong thẻ ra chi tiết", tap(r" · \d+ (giây|phút|giờ \d+ phút)\s+›$", 40) and find(r"^Đang dùng$", 10)); time.sleep(3); shot("tools-chi-tiet-app"); tap(r"^(ĐÓNG|Đóng)$", 5); time.sleep(1)
sh("input swipe 500 1500 500 500 300"); sh("input swipe 500 1500 500 500 300")
ck("trang Tiến trình nền: có % CPU", wait(lambda: sum(bool(re.match(r"^\d+\.\d%$", n[0])) for n in nodes()) >= 5, 25)); shot("tools-may")
ck("trang Mạng", tap(r"^(Mạng|Network)$") and find(r"(Đang nối ra ngoài|Connected out)", 15)); time.sleep(2); shot("tools-mang")
ck("trang Giữ thức", tap(r"^(Giữ thức|Awake)$") and find(r"(không cho máy ngủ|keeping the device awake)", 15)); shot("tools-giu-thuc")
ck("trang Tệp", nut("Tệp") and find(r"^(Download|Tải xuống)", 15)); shot("tools-tep")
sh(f"am start -n {PKG}/.EntryActivity -a {PKG}.FILES --es rg_fm_path /system/etc/hosts"); time.sleep(3)
ck("lệnh fm mở tệp ở trang Tệp", find(r"hosts", 10)); shot("tools-fm")
sh("input keyevent 4"); time.sleep(1)
# đối chiếu app với máy
if khac:
    ck("Kiểm tra app: chọn app", nut("Kiểm tra app") and chon(khac)); shot("tools-doi-chieu-chon")
    ck("Kiểm tra app: có kết luận", find(r"(Máy đáp ứng mọi yêu cầu|Không thiếu gì bắt buộc|lý do chắc chắn|meets every requirement|Nothing required|definite reason)", 30)); shot("tools-doi-chieu")
    tap(r"(?i)^(Đóng|Close)$", 5)
# trợ lý: hỏi (bàn phím máy ảo chỉ gõ được chữ không dấu, trợ lý vẫn phải hiểu)
def hoi(cau, tl, ten):
    ok = nut("Tra lỗi") and tap(r"(Gõ điều đang gặp|Describe the problem)", 8)
    for w in cau.split(" "): sh(f"input text '{w}'"); sh("input keyevent 62")
    ok = ok and tap(r"^(Tìm cách sửa|Find a fix)$", 8) and find(tl, 10); time.sleep(1); shot(ten)
    ck("Tra lỗi: " + cau, ok); tap(r"(?i)^(Đóng|Close)$", 8); time.sleep(1)
hoi("mo app len la bi vang", r"^App mở lên là văng$", "tools-hoi")
hoi("zalo khong bao tin nhan", r"^Zalo, Messenger báo trễ hoặc không báo$", "tools-hoi-zalo")
hoi("hom nay thoi tiet the nao", r"^Chưa biết$", "tools-hoi-ngoai")
ck("trang Nhật ký máy: giải thích lỗi", nut("Nhật ký máy") and tap(r"^(Giải thích lỗi|Explain errors)$", 8) and find(r"(Không thấy lỗi đã biết|Lỗi đã biết trong|No known error|Known errors in)", 20)); shot("tools-log-giai-thich"); tap(r"(?i)^(Đóng|Close)$", 5)
# đo giật: chọn app, dùng 30 giây, quay lại có kết quả
ok = khac and nut("Đo giật") and chon(khac) and tap(r"(?i)^(Bắt đầu|Start)$", 8)
t0 = time.time()
while ok and time.time() - t0 < 42: sh("input swipe 500 1300 500 500 150"); sh("input swipe 500 500 500 1300 150")
sh(f"am start -W -n {ACT}")
if khac: ck("đo giật: có kết quả và số liệu Root Guard", ok and find(r"(khung hình|frames)", 25) and not find(r"(Đo không được|Could not measure)", 1) and find(r"Root Guard \((mọi phần|all background)", 3)); shot("tools-giat"); tap(r"(?i)^(Đóng|Close)$", 5)
# soát máy lúc TẮT màn hình, chỉ dùng nhân nhỏ
RGS = "sh /data/adb/modules/root_guard/bin/rg"; LC = "/data/adb/root_guard/last_check.txt"
sh(f"rm -f {LC}; {RGS} watch on")
wait(lambda: sh("cat /data/adb/root_guard/watch.pid 2>/dev/null").strip(), 20); time.sleep(2)
g_ = [g for g in ("system-background", "background") if sh(f"ls /dev/cpuset/{g}/tasks 2>/dev/null").strip()]
ck("việc nền nằm ở nhóm nhân nhỏ", not g_ or sh(f"grep -cx \"$(cat /data/adb/root_guard/watch.pid)\" /dev/cpuset/{g_[0]}/tasks").strip() == "1"); print("   nhóm:", g_, sh("cat /data/adb/root_guard/watch.pid; ps -A | grep -c logcat").split())
sh(f"rm -f {LC}; input keyevent 223")
ck("tắt màn hình thì soát máy", wait(lambda: "Root Guard:" in sh(f"cat {LC} 2>/dev/null"), 90)); ck("chờ màn hình tắt: nhận ra ngay", int(sh(f"a=$(date +%s); {RGS} cho-toi 60; b=$(date +%s); echo $((b-a))").strip() or 99) < 15)
sh("input keyevent 224; wm dismiss-keyguard"); sh(f"{RGS} watch off")
# đóng gói: về Root Guard, thẻ Terminal và nút nổi ở Cài đặt, biểu tượng app đưa về đúng chỗ đang làm
sh(f"am start -W -n {ACT}"); time.sleep(2)
ck("về Root Guard", ve() and tap(r"^(Cài đặt|Settings)$")); shot("goc-cai-dat-cuoi")
ck("Cài đặt có thẻ Terminal", find(r"(?i)^(Luôn giữ phiên khi rời app|Always keep sessions)( BẬT| TẮT| ON| OFF)?$", 2) or tap(r"(?i)^(Luôn giữ phiên khi rời app|Always keep sessions)( BẬT| TẮT| ON| OFF)?$", 3, scroll=12)); shot("tools-cai-dat")
def dang_chon():
    """ô nào đang nhận phím"""
    print("   nhận phím:", re.findall(r'class="([^"]+)"[^>]*focused="true"', open(OUT + "/ui.xml").read())); return True


# giao diện terminal: chọn ở Cài đặt, thấy ngay ở Terminal; vuốt trôi, tìm, chạm hai lần không văng
for k in range(9): sh("input swipe 500 700 500 1500 100")   # về đầu trang Cài đặt
time.sleep(1)
ck("chọn giao diện kirb", tap(r"^(Giao diện|Theme): ", 3, scroll=12) and tap(r"(?s)^kirb", 5, scroll=4) and find(r"^(Giao diện|Theme): kirb$", 8)); shot("tools-chon-theme")
ck("chọn phông", tap(r"^(Phông|Font): JetBrains Mono", 5) and tap(r"^Inconsolata Condensed$", 5, scroll=3) and not shot("tools-chon-phong") and tap(r"^(Đóng|Close)$", 5) and find(r"^(Phông|Font): Inconsolata Condensed", 8))
tap(r"^(Trang chủ|Home)$"); nut("Terminal"); time.sleep(4)
if real_bash:   # có shell chạy được lệnh thì thử đủ: in dài, vuốt, tìm, chọn
    tap(r"^(Mở phiên mới|New session)$", 5); time.sleep(8); sh("input tap 500 500"); time.sleep(1)
    key("seq 1001 1300"); ck("in 300 dòng", find(r"(?s)1299\n1300\n", 20))
    for k in range(3): sh("input swipe 500 500 500 900 80"); time.sleep(0.3)
    ck("vuốt lên: hiện nút về cuối, đứng yên", find(r"^(Xuống cuối|To bottom)$", 5)); shot("tools-theme-kirb")
    ck("tìm trong terminal", tap(r"^(Tìm|Find)$", 5) and find(r"(Tìm trong terminal|Search the terminal)", 5) and not sh("input text 1077") and find(r"^1077$", 8) and dang_chon() and not sh("input keyevent 66") and find(r"(?s).*1077\n.*", 8)); shot("tools-tim")
    tap(r"^(Đóng tìm kiếm|Close search)$", 3)
sh("input tap 200 500; input tap 200 500"); time.sleep(1); shot("tools-chon-tu"); sh("input keyevent 4"); time.sleep(1)
ck("Terminal còn sống sau khi vuốt, tìm, chọn", sh("pidof " + PKG).strip() != "")
ve(); tap(r"^(Trang chủ|Home)$"); nut("Tệp"); sh("input keyevent 3"); time.sleep(1); sh(f"am start -n {PKG}/.EntryActivity -a android.intent.action.MAIN -c android.intent.category.LAUNCHER"); time.sleep(3)
ck("bấm biểu tượng app: về đúng trang đang làm", find(r"^(Lọc trong thư mục|Filter)", 8)); shot("tools-bieu-tuong")
cr = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if PKG in l]
ck("không văng", not cr); print("\n".join(cr[:20]))
with open(OUT + "/logcat-tools.txt", "w") as f: f.write(adb("logcat", "-d"))
bad = [n for n, ok in res if not ok]
print(f"== Công cụ: {len(res) - len(bad)} đạt, {len(bad)} trượt ==")
sys.exit(1 if bad else 0)
