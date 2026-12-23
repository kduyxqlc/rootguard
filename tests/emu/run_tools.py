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
sh("rm -f /data/local/tmp/su-dong")
for p in ("POST_NOTIFICATIONS", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"): sh(f"pm grant {T} android.permission.{p}")
sh(f"appops set {T} MANAGE_EXTERNAL_STORAGE allow")
sh(f"am start -W -n {ACT}"); time.sleep(6)
ck("mở app Tools: phiên root đầu tiên", wait(lambda: find(r"^# 1$", 2), 40)); shot("tools-terminal")
print("shell:", ps(r"term_tools|bash|sh -i")[:5])
real_bash = bool(ps(r"term_tools/bashrc"))
ck("shell root dùng môi trường riêng của Tools", real_bash)
# nhiều phiên
ck("mở phiên thứ hai", tap(r"^＋$") and find(r"^# 2$", 20)); time.sleep(3)
# việc dài, rời app: dịch vụ giữ chạy, xong thì báo và tự tắt
sh("input tap 500 700"); time.sleep(1); key("sleep 28; false"); time.sleep(3)
ck("phiên đang chạy lệnh có dấu ●", find(r"^● # 2$", 8)); shot("tools-dang-chay")
sh("input keyevent 3"); time.sleep(4)
ck("rời app: giữ lệnh chạy bằng thông báo", fg() and ps(r"^\s*\d+ sleep 28"))
ck("việc xong: báo kèm lỗi", wait(lambda: re.search(r"(dừng với lỗi 1|ended with error 1)", sh("dumpsys notification --noredact")), 45))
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
ck("log nhân", tap(r"^(Log Android|Android log)$") and wait(lambda: any(re.match(r"\[ *\d+\.\d+", n[0]) for n in nodes()), 20)); shot("tools-log-nhan")
ck("trang Máy: có % CPU", tap(r"^(Máy|System)$") and wait(lambda: sum(bool(re.match(r"^\d+\.\d%$", n[0])) for n in nodes()) >= 5, 25)); shot("tools-may")
ck("trang Mạng", tap(r"^(Mạng|Network)$") and find(r"(chờ kết nối|Listening ports)", 15)); time.sleep(2); shot("tools-mang")
ck("trang Giữ thức", tap(r"^(Giữ thức|Awake)$") and find(r"(không cho máy ngủ|keeping the device awake)", 15)); shot("tools-giu-thuc")
ck("trang Tệp", tap(r"^(Tệp|Files)$") and find(r"^(Download|Tải xuống)", 15)); shot("tools-tep")
sh(f"am start -n {ACT} -a {PKG}.FILES --es rg_fm_path /system/etc/hosts"); time.sleep(3)
ck("lệnh fm mở tệp trong Tools", find(r"hosts", 10)); shot("tools-fm")
sh("input keyevent 4"); time.sleep(1)
ck("trang Cài đặt", tap(r"^(Cài đặt|Settings)$") and find(r"^(Luôn giữ phiên khi rời app|Always keep sessions)", 10)); shot("tools-cai-dat")
cr = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if T in l]
ck("không văng", not cr); print("\n".join(cr[:20]))
with open(OUT + "/logcat-tools.txt", "w") as f: f.write(adb("logcat", "-d"))
bad = [n for n, ok in res if not ok]
print(f"== Tools: {len(res) - len(bad)} đạt, {len(bad)} trượt ==")
sys.exit(1 if bad else 0)
