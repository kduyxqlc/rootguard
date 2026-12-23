#!/usr/bin/env python3
"""Bài thử app Root Guard Tools trên máy ảo (sau run_root.py: đã có app Root Guard, module, su giả)."""
import os, re, sys, time
sys.argv = [sys.argv[0], sys.argv[1], "chi-ham"]
here = os.path.dirname(os.path.abspath(__file__))
exec(compile(open(here + "/run.py", encoding="utf-8").read().split("\nSDK = int(")[0], "run.py", "exec"))
exec(compile(re.search(r"(?s)def wait\(.*?\n(?=def key)", open(here + "/run_root.py", encoding="utf-8").read()).group(0), "run_root.py", "exec"))
T = "io.github.kduyxqlc.rgtools"
ACT = f"{T}/{PKG}.ToolsActivity"
def key(s):
    for i, w in enumerate(s.split(" ")):
        if i: sh("input keyevent 62")
        sh(f"input text '{w}'")
    sh("input keyevent 66"); time.sleep(1)
def fg(): return "KeepService" in sh(f"dumpsys activity services {T}")
adb("logcat", "-c")
sh("settings put global heads_up_notifications_enabled 0")   # thông báo nổi của Gboard từng che nút, bấm nhầm sang Cài đặt
sh("rm -f /data/local/tmp/su-dong")
for p in ("POST_NOTIFICATIONS", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"): sh(f"pm grant {T} android.permission.{p}")
sh(f"appops set {T} MANAGE_EXTERNAL_STORAGE allow")
sh(f"am start -W -n {ACT}"); time.sleep(6)
real_bash = wait(lambda: ps(r"term_tools/bashrc"), 15)   # máy ảo Android 8.1 không chạy được bash giả: app phải tự chuyển sang shell của máy
N = [int(m.group(1)) for n in nodes() for m in [re.match(r"^# (\d+)$", n[0])] if m] if wait(lambda: find(r"^# \d+$", 2), 40) else [0]; N = max(N)
ck("mở app Tools: phiên root đầu tiên, không mở đi mở lại", 1 <= N <= 3); shot("tools-terminal")
print("shell:", ps(r"term_tools|bash|sh -i")[:5])
if real_bash: ck("shell root dùng môi trường riêng của Tools", True)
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
ck("nút Mở bằng PIN gọi app Root Guard", tap(r"^(Mở bằng PIN|Open with PIN)$") and wait(lambda: PKG + "/" in " ".join(re.findall(r"mCurrentFocus=.*", sh("dumpsys window"))), 10)); shot("tools-xin-pin")
ck("màn nhập PIN có lựa chọn 4 giờ", find(r"^4 (giờ|h)$", 8))
sh("input keyevent 4"); time.sleep(2)
ck("huỷ nhập PIN: quay về Tools", wait(lambda: T in " ".join(re.findall(r"mCurrentFocus=.*", sh("dumpsys window"))), 10))
sh("rm -f /data/local/tmp/su-dong"); sh("input keyevent 3"); time.sleep(1); sh(f"am start -W -n {ACT}"); time.sleep(4)
ck("cổng mở lại: phiên hiện lại nguyên vẹn", not find(r"^(Phiên root đang khoá|Root session locked)$", 2) and ps(r"sleep 777")); shot("tools-mo-lai")
# log, máy, mạng, tệp (bàn phím đang hiện thì thanh dưới ẩn: đóng bàn phím trước)
if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 4"); time.sleep(2)
ck("trang Log có dòng", tap(r"^Log$") and wait(lambda: any(re.match(r"\d{2}:\d{2}:\d{2}\.\d{3} ", n[0]) for n in nodes()), 20)); shot("tools-log")
def dong(): return [n[0] for n in nodes() if re.match(r"\d{2}:\d{2}:\d{2}\.\d{3} ", n[0])]
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3); sh(f"am force-stop {PKG}"); sh(f"am start -W -n {ACT}"); time.sleep(2)
tap(r"^(Chọn app|Pick app)$", 5) and tap(rf"\n{re.escape(PKG)}$", 15); wait(dong, 20); d_ = dong(); shot("tools-log-mot-app")
ck("log của một app đã tắt: vẫn thấy dòng của nó", len(d_) >= 1); print("  ", d_[:3])
def hang(trai):   # kéo hàng nút của trang Log
    y = (lambda b: (b[1] + b[3]) // 2)(find(r"^(Giải thích lỗi|Explain errors|rootguard|Chạy tiếp|Resume)$", 5)[2]); sh(f"input swipe {'900' if trai else '200'} {y} {'200' if trai else '900'} {y} 300"); time.sleep(1)
hang(True)
ck("tạm dừng, rời app rồi quay lại: log còn nguyên", tap(r"^(Tạm dừng|Pause)$", 8) and not sh("input keyevent 3") and not time.sleep(3) and "Starting" in sh(f"am start -W -n {ACT}") and wait(dong, 5) and find(r"^(Chạy tiếp|Tiếp tục|Resume)$", 5)); shot("tools-log-tam-dung")
for _ in range(4):   # kéo về đầu hàng: một lần có thể chưa tới
    if find(r"^(Log Android|Android log)$", 1): break
    hang(False)
ck("log nhân", tap(r"^(Log Android|Android log)$") and wait(lambda: any(re.match(r"\[ *\d+\.\d+", n[0]) for n in nodes()), 20)); shot("tools-log-nhan")
ck("trang Máy: có % CPU", tap(r"^(Máy|System)$") and wait(lambda: sum(bool(re.match(r"^\d+\.\d%$", n[0])) for n in nodes()) >= 5, 25)); shot("tools-may")
ck("trang Mạng", tap(r"^(Mạng|Network)$") and find(r"(Đang nối ra ngoài|Connected out)", 15)); time.sleep(2); shot("tools-mang")
ck("trang Giữ thức", tap(r"^(Giữ thức|Awake)$") and find(r"(không cho máy ngủ|keeping the device awake)", 15)); shot("tools-giu-thuc")
ck("trang Tệp", tap(r"^(Tệp|Files)$") and find(r"^(Download|Tải xuống)", 15)); shot("tools-tep")
sh(f"am start -n {ACT} -a {PKG}.FILES --es rg_fm_path /system/etc/hosts"); time.sleep(3)
ck("lệnh fm mở tệp trong Tools", find(r"hosts", 10)); shot("tools-fm")
sh("input keyevent 4"); time.sleep(1)
ck("trang Cài đặt", tap(r"^(Cài đặt|Settings)$") and find(r"^(Luôn giữ phiên khi rời app|Always keep sessions)", 10)); shot("tools-cai-dat")
# đối chiếu app với máy
ck("đối chiếu: chọn app", tap(r"^(Máy|System)$") and tap(r"^(Vì sao app này không chạy\?|Why won.t this app work\?)$", 5, scroll=4) and wait(lambda: len(nodes()) > 6, 15)); time.sleep(2); shot("tools-doi-chieu-chon")
ck("đối chiếu: có kết luận", tap(r"\n(com|io|org|android)\.", 8) and find(r"(Máy đáp ứng mọi yêu cầu|Không thiếu gì bắt buộc|lý do chắc chắn|meets every requirement|Nothing required|definite reason)", 30)); shot("tools-doi-chieu")
# trợ lý: hỏi (bàn phím máy ảo chỉ gõ được chữ không dấu, trợ lý vẫn phải hiểu)
sh("input keyevent 4"); time.sleep(1)
def hoi(cau, tl, ten):
    ok = tap(r"^(Hỏi trợ lý|Ask the assistant)$", 8) and tap(r"(Gõ điều đang gặp|Describe the problem)", 8)
    for w in cau.split(" "): sh(f"input text '{w}'"); sh("input keyevent 62")
    ok = ok and tap(r"^(Hỏi|Ask)$", 8) and find(tl, 10); time.sleep(1); shot(ten)
    ck("trợ lý: " + cau, ok); tap(r"(?i)^(Đóng|Close)$", 8); time.sleep(1)
if not find(r"^(Hỏi trợ lý|Ask the assistant)$", 3): tap(r"(?i)^(Đóng|Close)$", 3); tap(r"^(Máy|System)$")
hoi("mo app len la bi vang", r"^App mở lên là văng$", "tools-hoi")
hoi("zalo khong bao tin nhan", r"^Zalo, Messenger báo trễ hoặc không báo$", "tools-hoi-zalo")
hoi("hom nay thoi tiet the nao", r"^Chưa biết$", "tools-hoi-ngoai")
ck("trang Log: giải thích lỗi", tap(r"^Log$") and tap(r"^(Giải thích lỗi|Explain errors)$", 8) and find(r"(Không thấy lỗi đã biết|Lỗi đã biết trong|No known error|Known errors in)", 20)); shot("tools-log-giai-thich"); tap(r"(?i)^(Đóng|Close)$", 5)
# đo giật: chọn app, dùng 30 giây, quay lại có kết quả
tap(r"^(Máy|System)$"); ok = tap(r"^(Vì sao app này giật\?|Why does this app stutter\?)$", 8) and find(rf"\n{re.escape(PKG)}$", 15) and not time.sleep(3) and tap(rf"\n{re.escape(PKG)}$", 5) and tap(r"(?i)^(Bắt đầu|Start)$", 8)
t0 = time.time()
while ok and time.time() - t0 < 42: sh("input swipe 500 1300 500 500 150"); sh("input swipe 500 500 500 1300 150")
sh(f"am start -W -n {ACT}")
ck("đo giật: có kết quả và số liệu Root Guard", ok and find(r"(khung hình|frames)", 25) and not find(r"(Đo không được|Could not measure)", 1) and find(r"Root Guard \((mọi phần|all background)", 3)); shot("tools-giat"); tap(r"(?i)^(Đóng|Close)$", 5)
# soát máy lúc TẮT màn hình, chỉ dùng nhân nhỏ
RGS = "sh /data/adb/modules/root_guard/bin/rg"; LC = "/data/adb/root_guard/last_check.txt"
sh(f"rm -f {LC}; {RGS} watch on")
wait(lambda: sh("cat /data/adb/root_guard/watch.pid 2>/dev/null").strip(), 20); time.sleep(2)
g_ = [g for g in ("system-background", "background") if sh(f"ls /dev/cpuset/{g}/tasks 2>/dev/null").strip()]
ck("việc nền nằm ở nhóm nhân nhỏ", not g_ or sh(f"grep -cx \"$(cat /data/adb/root_guard/watch.pid)\" /dev/cpuset/{g_[0]}/tasks").strip() == "1"); print("   nhóm:", g_, sh("cat /data/adb/root_guard/watch.pid; ps -A | grep -c logcat").split())
sh("input keyevent 223"); time.sleep(1); sh("input keyevent 224"); time.sleep(1); sh(f"rm -f {LC}; input keyevent 223")
ck("tắt màn hình thì soát máy", wait(lambda: "Root Guard:" in sh(f"cat {LC} 2>/dev/null"), 90)); ck("chờ màn hình tắt: nhận ra ngay", int(sh(f"a=$(date +%s); {RGS} cho-toi 60; b=$(date +%s); echo $((b-a))").strip() or 99) < 15)
sh("input keyevent 224; wm dismiss-keyguard"); sh(f"{RGS} watch off")
# giá của việc nghe log (chỉ in): toàn bộ log so với một tiến trình, khi máy ghi log dồn dập
def gia(cmd):
    sh("(" + cmd + " >/dev/null 2>&1 & echo $! > /data/local/tmp/lp)"); time.sleep(1); t = "cat /proc/$(cat /data/local/tmp/lp)/stat /proc/$(pidof logd)/stat"
    f = lambda: [sum(map(int, l.rsplit(")", 1)[1].split()[11:13])) for l in sh(t).splitlines()]
    a = f(); sh("i=0; while [ $i -lt 1500 ]; do log -t rgthu \"dong $i CameraX\"; i=$((i+1)); done"); b = f(); sh("kill $(cat /data/local/tmp/lp)"); return [y - x for x, y in zip(a, b)]
print("   CPU (nhịp 10 ms) [logcat, logd]: nghe hết", gia("logcat -T 1 -b main,system -e 'CameraService::connect|startInput|startRecording'"), "· chỉ camera", gia("logcat --pid=$(pidof cameraserver) -T 1 -b main -e CameraService::connect")); time.sleep(1)
# app Root Guard: đã có Tools thì thanh dưới không còn Terminal, Tệp
sh(f"am force-stop {PKG}"); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(5); shot("goc-khong-trung")
t_ = [n[0] for n in nodes()]
ck("app Root Guard bỏ Terminal và Tệp khi có Tools", ("Kiểm tra" in t_ or "Check" in t_) and not {"Terminal", "Tệp", "Files"} & set(t_))
cr = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if T in l]
ck("không văng", not cr); print("\n".join(cr[:20]))
with open(OUT + "/logcat-tools.txt", "w") as f: f.write(adb("logcat", "-d"))
bad = [n for n, ok in res if not ok]
print(f"== Tools: {len(res) - len(bad)} đạt, {len(bad)} trượt ==")
sys.exit(1 if bad else 0)
