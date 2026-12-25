#!/usr/bin/env python3
"""Bài thử phần cần root: app + module thật trên máy ảo, "su" giả (tests/emu/su.c). Không có APatch nên không thử KPM."""
import os, re, sys, time
sys.argv = [sys.argv[0], sys.argv[1], "chi-ham"]
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "run.py"), encoding="utf-8").read()
exec(compile(src.split("\nSDK = int(")[0], "run.py", "exec"))   # dùng lại các hàm bấm / đọc màn hình

RG = "/data/adb/modules/root_guard/bin/rg"
def rg(c, t=120): return sh(f"sh {RG} {c}", t)
def wait(f, t=20):
    end = time.time() + t
    while time.time() < end:
        r = f()
        if r: return r
        time.sleep(1)
    return None
def ps(rx): return [l for l in sh("ps -A -o PID,ARGS").splitlines() if re.search(rx, l) and "ps -A" not in l]
def key(s):
    for w in s.split(" "): sh(f"input text '{w}'"); sh("input keyevent 62")
    sh("input keyevent 66"); time.sleep(1)

adb("logcat", "-c")
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
print(sh("su -c id"), "|", rg("app sync")[:300])
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(6)
shot("goc-trang-chu")
rg("app sync"); sh(f"am force-stop {PKG}"); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(5); shot("goc-trang-chu-2")
d = f"/data/data/{PKG}/files"
got = "rg=v" in sh(f"cat {d}/rg.*/gate.txt")
ck("app nhận trạng thái từ module", got)
if not got:
    print(sh(f"ls -lZ {d}; id; ls -lZ /data/data | grep {PKG}")[:1500])
    sh("sed 's/^app_sync() .*/app_sync() { app_sync_; }/' " + RG + " > /data/local/tmp/rgx")
    print(sh("cd /data/local/tmp; RG_MOD=/data/adb/modules/root_guard sh -x rgx app sync 2>&1 | grep -v \"grep \\|sed \" | tail -n 60")[-6000:])
lib = sh(f"pm path {PKG}").strip().replace("package:", "").rsplit("/", 1)[0] + "/lib/x86_64"
real_bash = "chay" in sh(f"{lib}/libbashthat.so -c 'echo chay'")
ck("mở Terminal: vào shell root", nut("Terminal") and wait(lambda: ps(r"libbash|bash.*bashrc|/system/bin/sh -i$"), 40))
time.sleep(6); shot("goc-terminal")
real_bash = real_bash and bool(ps(r"term/bashrc"))   # Android 8.1: bash giả chạy được một lệnh nhưng sập khi mở phiên, app chuyển sang sh của máy
print("shell:", ps(r"bash|rg term|sh -i")[:6])
# 1. việc bấm ở trang phải hiện trong Terminal
ck("trang Cài đặt", ve() and tap(r"^Cài đặt$")); shot("goc-cai-dat")
n = [x[0] for x in nodes() if x[0]]; print("chữ:", n[:60])
tap(r"^(Test toàn bộ|Test everything|Test all)$", 5, scroll=12); time.sleep(2); shot("goc-chay-tat-ca")
print("việc:", ps("rg job")[:5], "| cmd:", sh("cat /data/adb/root_guard/job/cmd"))
nut("Terminal"); ok = wait(lambda: ps(r"job xem") or find(r"đang xem: rguard selftest", 0), 25)   # việc xong sớm thì chỉ còn chữ trên màn hình
ck("việc chạy ở trang: Terminal hiện cùng lúc", ok); time.sleep(4); shot("goc-terminal-xem")
print("sau:", ps("rg job|bash")[:8]); print("logcat:", adb("logcat", "-d", "-t", "60", "-s", "AndroidRuntime:E")[-1500:])
print("đầu ra việc:", sh("head -n 30 /data/adb/root_guard/job/out; echo …; tail -n 5 /data/adb/root_guard/job/out")[:3000])
sh("sh " + RG + " job stop"); time.sleep(6); shot("goc-terminal-dung")
# 2. lệnh gõ trong Terminal phải hiện ở trang
print("đang nhận phím:", re.findall(r"mCurrentFocus=.*|mFocusedApp=.*", sh("dumpsys window"))[:2], sh("dumpsys activity top | grep -m3 -E '\\.F\\.\\.\\.|TerminalView'"))
sh("input tap 500 500"); time.sleep(2); key("rguard check"); time.sleep(2); shot("goc-go-lenh")
print("gõ:", ps("rg job")[:5])
ve(); tap(r"^Kiểm tra$"); ck("lệnh gõ ở Terminal: trang hiện thẻ việc", find(r"^Đang kiểm tra máy|mục nguy hiểm$|mục cần chú ý$|An toàn$|^Mất \d+ giây", 15)); shot("goc-trang-theo-terminal")
time.sleep(20); shot("goc-cuoi")
sh("sh " + RG + " job stop"); time.sleep(3)
# 3. cổng đóng lúc mở Terminal, mở ở nơi khác, rồi bấm việc ngắn ở trang và chỉ ghé Terminal khi việc đã xong
sh("touch /data/local/tmp/su-dong"); sh(f"am force-stop {PKG}"); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(4)
nut("Terminal"); time.sleep(6); shot("goc-khong-root"); print("shell khi đóng:", ps(r"bash|sh -i")[:4])
ve(); tap(r"^Kiểm tra$"); sh("rm -f /data/local/tmp/su-dong"); time.sleep(1)
nut("Terminal"); ck("cổng mở ở nơi khác: Terminal tự vào shell root", wait(lambda: ps(r"bash.*term/bashrc"), 25))
time.sleep(5)
ve(); tap(r"^Kiểm tra$"); tap(r"^Kiểm tra máy$", 5, scroll=4); wait(lambda: ps(r"rg job _run"), 10); wait(lambda: not ps(r"rg job _run"), 60); time.sleep(2)
nut("Terminal"); time.sleep(6); shot("goc-viec-da-chay")
B = "/data/adb/ap/bin/busybox"
print("awk:", sh(f"command -v awk; ls -l {B}; printf 'a b\\n[OK] c\\n' | {B} awk '{{print $2}}'; printf '[OK] a\\n' | {B} awk 'function lv(l){{ if(index(l,\"[OK]\")==1) return 0; return -1 }} {{v=lv($0); if(v>=0){{cur=v; n[cur]++; e[cur,n[cur]]=$0}}}} END{{for(k=0;k<=3;k++) for(i=1;i<=n[k];i++) print e[k,i]}}'; {B} awk 'BEGIN{{print index(\"[OK] a\",\"[OK]\")}}'"))
kq = sh(f"sh {RG} check 2>&1"); print(kq[:3000]); ck("rguard check có danh sách kết quả, không lệnh nào sập", kq.count("[") >= 5 and "Segmentation" not in kq and "not found" not in kq)
# 4. chưa từng mở Terminal, việc ngắn đã xong mới mở
sh(f"am force-stop {PKG}"); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(4)
tap(r"^Kiểm tra$"); tap(r"^Kiểm tra máy$", 5, scroll=4); wait(lambda: ps(r"rg job _run"), 10); wait(lambda: not ps(r"rg job _run"), 60); time.sleep(2)
nut("Terminal"); time.sleep(10); shot("goc-viec-xong-moi-mo")
if not real_bash:   # bash của Ubuntu dùng lệnh CPU mà máy ảo cũ không có: không phải lỗi của app
    skip = [r for r in res if "erminal" in r[0]]; res[:] = [r for r in res if r not in skip]
    print("[BỎ QUA] phần Terminal: bash giả không chạy trên máy ảo này:", len(skip))
bad = [n for n, ok in res if not ok]
with open(OUT + "/logcat-root.txt", "w") as f: f.write(adb("logcat", "-d"))
print(f"== phần root: {len(res) - len(bad)} đạt, {len(bad)} trượt ==")
sys.exit(1 if bad else 0)
