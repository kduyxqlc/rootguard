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
sh("sh " + RG + " job stop"); ck("job stop: việc dừng hẳn", wait(lambda: not ps(r"rg job _run"), 15)); time.sleep(6); shot("goc-terminal-dung")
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
# 5. phân vùng: lệnh thật trên toybox của máy. Chỉ ghi lại đúng bản sao vừa lấy ra, vào một phân vùng nhỏ không ai dùng
pv = rg("part list may 2>&1"); print(pv[:2500])
P = [l.split("\t") for l in pv.splitlines() if l.startswith("P\t")]
co_bn = sh("[ -d /dev/block/by-name ] || [ -d /dev/block/bootdevice/by-name ] && echo co").strip() == "co"
if co_bn:
    ck("rguard part: có danh sách, có kết luận, không lệnh nào lỗi", len(P) >= 1 and all(len(x) == 6 for x in P) and "\nV\t" in "\n" + pv and not re.search(r"not found|Unknown|Segmentation|cannot|No such|bad ", pv))
    ck("rguard part: cỡ đúng như máy báo", all(int(x[2]) == int(sh(f"blockdev --getsize64 $(readlink -f /dev/block/by-name/{x[1]})").strip() or 0) // 1024 for x in P[:6] if "s" not in x[4]))
    nho = sorted((x for x in P if "m" not in x[4] and "r" not in x[4] and 4 <= int(x[2]) <= 65536), key=lambda x: int(x[2]))
    print("ghi thử vào:", nho[:1])
    if nho:
        t = nho[0][1]; dv = f"/dev/block/by-name/{t}"; h0 = sh(f"sha256sum {dv}")[:64]
        o = rg(f"part save {t} 2>&1"); f = sh(f"awk '$1==\"{t}\"{{print $3}}' /data/adb/root_guard/part/index").strip().splitlines()
        o2 = rg(f"part check {t} /data/adb/root_guard/part/{f[-1] if f else 'x'} 2>&1"); m = re.search(r"PART_READY (\S+) ([0-9a-f]{64})", o2)
        for _ in range(4):   # việc kiểm tra bấm ở bước 4 có thể còn chạy: rguard từ chối bằng "@B <việc>" (đúng ý, không chạy hai việc một lúc)
            wait(lambda: not ps(r"rg job _run"), 90); o3 = rg(f"job part write {t} {m.group(2)} 2>&1") if m else ""
            if not o3.startswith("@B"): break
            # việc cũ không chịu xong: ghi lại nó kẹt ở đâu (cây tiến trình, chờ gì trong nhân)
            print("KẸT:", sh(r"""J=$(cat /data/adb/root_guard/job/pid); tail -n 2 /data/adb/root_guard/job/out
ps -A -o PID,PPID,STAT,ETIME,WCHAN,ARGS > /data/local/tmp/ps.txt
con() { grep -E "^ *[0-9]+ +$1 " /data/local/tmp/ps.txt | while read -r p r; do echo "$p $r" | cut -c1-260; con "$p"; done; }
con "$J"
for p in $J $(con "$J" | cut -d' ' -f1); do for f in /proc/$p/fd/0 /proc/$p/fd/3 /proc/$p/fd/4 /proc/$p/fd/1[0-9]; do l=$(readlink $f); case "$l" in pipe:*) echo "$f $l: $(ls -l /proc/[0-9]*/fd/* 2>/dev/null | grep -F "$l" | grep -oE '/proc/[0-9]+/fd/[0-9]+' | tr '\n' ' ')";; esac; done; done
cat /proc/locks | head -n 20""")[:7000])
            time.sleep(5)
        print(o, o2, o3)
        ck("phân vùng: sao lưu, kiểm, ghi lại, đọc lại khớp", "PART_DONE" in o3 and sh(f"sha256sum {dv}")[:64] == h0)
ck("trang Phân vùng mở được", nut("Phân vùng") and find(r"^(Rất nguy hiểm · \d+|Không thấy danh sách phân vùng.*)$" if not co_bn else r"^Thấp · \d+$", 30)); shot("goc-phan-vung")
ck("trang Thông tin máy: có phần bootloader", nut("Thông tin máy") and find(r"^(Bootloader: |Bootloader và khởi động)", 30) and find(r"^Cờ vbmeta", 30)); shot("goc-thong-tin")
# 5b. trang Mô-đun: danh sách thật, tắt / bật bằng công tắc, thấy ai tắt
sh("mkdir -p /data/adb/modules/thu.mod; printf 'id=thu.mod\\nname=Thử mô-đun\\nversion=1.0\\ndescription=chỉ để thử\\n' > /data/adb/modules/thu.mod/module.prop"); print(rg("module list 2>&1"))
rg("app sync"); sh(f"am force-stop {PKG}"); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(5); tap(r"^Kiểm tra$")
mo = tap(r"^Quản lý mô-đun$", 5, scroll=6) and find(r"^Thử mô-đun$", 20); time.sleep(3); shot("goc-mo-dun")
ck("trang Mô-đun: có danh sách, tắt được", mo and tap(r"^Thử mô-đun$", 5, cls="Switch") and wait(lambda: "co" in sh("[ -e /data/adb/modules/thu.mod/disable ] && echo co"), 20) and find(r"^Bạn tắt trong app này", 20)); shot("goc-mo-dun-tat")
ck("trang Mô-đun: bật lại được", tap(r"^Thử mô-đun$", 5, cls="Switch") and wait(lambda: "co" not in sh("[ -e /data/adb/modules/thu.mod/disable ] && echo co"), 20)); shot("goc-mo-dun-bat")
back(); sh("rm -rf /data/adb/modules/thu.mod")
# 6. gói lệnh: chọn hết rồi cài một lượt ngay trong hộp, không bị đưa đi đâu (tải thật từ kho pkgs-v*; máy ảo không vào được GitHub thì bỏ qua)
nut("Gói lệnh"); co_kho = find(r"^0 / \d+ gói đã cài", 45); shot("goc-goi-lenh")
if co_kho:
    ck("gói lệnh: chọn tất cả rồi cài", tap(r"^Chọn tất cả$", 5) and tap(r"^Cài \d+ gói", 5)); time.sleep(2); shot("goc-goi-dang-cai")
    xong = wait(lambda: re.search(r"^(\d+) / \1 gói đã cài", "\n".join(n[0] for n in nodes() if n[0]), re.M), 240); shot("goc-goi-xong")
    ck("gói lệnh: cài đủ mọi gói, hộp vẫn mở", xong and not crashes() and len(sh("ls /data/adb/root_guard/pkgs/.db").split()) >= 5)
else: print("[BỎ QUA] gói lệnh: không hỏi được kho:", rg("pkg may 2>&1")[-300:])
back()
if not real_bash:   # bash của Ubuntu dùng lệnh CPU mà máy ảo cũ không có: không phải lỗi của app
    skip = [r for r in res if "erminal" in r[0]]; res[:] = [r for r in res if r not in skip]
    print("[BỎ QUA] phần Terminal: bash giả không chạy trên máy ảo này:", len(skip))
bad = [n for n, ok in res if not ok]
with open(OUT + "/logcat-root.txt", "w") as f: f.write(adb("logcat", "-d"))
print(f"== phần root: {len(res) - len(bad)} đạt, {len(bad)} trượt ==")
sys.exit(1 if bad else 0)
