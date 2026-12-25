#!/usr/bin/env python3
"""Soi boot.img GỐC (chưa vá root) của một máy, đoán trước RootGuardK gặp vấn đề gì trên nhân đó, chưa cần cài lên máy.
Dùng: python3 -I kcheck.py boot.img <kptools> [tệp Image xuất ra]
Đừng nhận boot đã vá APatch: bên trong có thể chứa superkey của người gửi."""
import re, struct, subprocess, sys, tempfile, zlib, os
from array import array

OPS = ["inode_create", "inode_link", "inode_unlink", "inode_symlink", "inode_mkdir", "inode_rmdir", "inode_mknod", "inode_rename",
       "inode_setattr", "file_ioctl", "sb_mount", "move_mount", "setprocattr", "ptrace_access_check"]
SEL = {"sb_mount": "mount"}
NEED = ["do_filp_open", "commit_creds", "dentry_path_raw", "filp_open", "filp_close", "fput", "kernel_read", "ktime_get_seconds",
        "security_secid_to_secctx", "find_task_by_vpid", "__rcu_read_lock"]
VENDOR = {  # cấu hình nhân của hãng có lớp chống sửa nhân / đổi quyền riêng
    "CONFIG_RKP=": "Samsung RKP: lớp ảo hoá chặn sửa mã nhân, KernelPatch có thể không chạy",
    "CONFIG_UH=": "Samsung uH (nền của RKP/KDP)", "CONFIG_KDP=": "Samsung KDP: khoá bảng quyền tiến trình", "CONFIG_RKP_KDP=": "Samsung KDP: khoá bảng quyền tiến trình",
    "CONFIG_SECURITY_DEFEX=": "Samsung DEFEX: diệt tiến trình lên root lạ", "CONFIG_PROCA=": "Samsung PROCA: xác thực tiến trình",
    "CONFIG_CFP=": "Samsung CFP: bảo vệ luồng chạy, móc hàm có thể sập", "CONFIG_HKIP": "Huawei HKIP: lớp ảo hoá bảo vệ nhân",
    "CONFIG_HUAWEI_HKIP": "Huawei HKIP: lớp ảo hoá bảo vệ nhân", "CONFIG_MTK_MKP": "MediaTek MKP: lớp ảo hoá bảo vệ nhân",
    "CONFIG_MSM_KERNEL_PROTECT=": "Qualcomm: hypervisor khoá mã nhân, móc hàm có thể sập", "CONFIG_BBG=": "Nhân đã có Baseband-guard (trùng việc, không hại)",
    "CONFIG_GCC_PLUGIN_RANDSTRUCT=": "Bố cục bộ nhớ bị xáo trộn: khoá tệp sẽ tự tắt", "CONFIG_RANDSTRUCT_PERFORMANCE=": "Bố cục bộ nhớ bị xáo trộn: khoá tệp sẽ tự tắt", "CONFIG_RANDSTRUCT_FULL=": "Bố cục bộ nhớ bị xáo trộn: khoá tệp sẽ tự tắt"}

def kernel_of(d):
    if d[:8] != b"ANDROID!":
        return d
    ks, = struct.unpack_from("<I", d, 8)
    ver, = struct.unpack_from("<I", d, 40)
    ps = 4096 if ver >= 3 else struct.unpack_from("<I", d, 36)[0]
    k = d[ps:ps + ks]
    if k[:16] == b"UNCOMPRESSED_IMG":   # vài máy Snapdragon 855 (Red Magic 3): nhân không nén, có 20 byte đầu kèm cỡ
        n, = struct.unpack_from("<I", k, 16)
        k = k[20:20 + n]
    return k

def lz4_block(b):
    o = bytearray(); i = 0; n = len(b)
    while i < n:
        t = b[i]; i += 1; l = t >> 4
        if l == 15:
            while True:
                x = b[i]; i += 1; l += x
                if x != 255: break
        o += b[i:i + l]; i += l
        if i >= n: break
        d = b[i] | b[i + 1] << 8; i += 2; m = (t & 15) + 4
        if t & 15 == 15:
            while True:
                x = b[i]; i += 1; m += x
                if x != 255: break
        s = len(o) - d
        if d >= m: o += o[s:s + m]
        else: o += (o[s:] * (m // d + 1))[:m]
    return bytes(o)

def lz4_legacy(k):  # kiểu "lz4 -l" mà các hãng dùng cho Image
    o = []; i = 4
    while i + 4 <= len(k):
        n, = struct.unpack_from("<I", k, i); i += 4
        if n == 0x184c2102: continue
        if n == 0 or i + n > len(k): break
        o.append(lz4_block(k[i:i + n])); i += n
    return b"".join(o)

def main():
    d = open(sys.argv[1], "rb").read(); kpt = os.path.abspath(sys.argv[2])
    k = kernel_of(d)
    if k[:2] == b"\x1f\x8b": k = zlib.decompressobj(31).decompress(k)
    if k[:4] == b"\x02\x21\x4c\x18": k = lz4_legacy(k)
    if k[:4] == b"\x04\x22\x4d\x18": sys.exit("Nhân nén LZ4 kiểu khung: giải nén trước (lz4 -d) rồi đưa tệp Image vào.")
    if k[56:60] != b"ARMd": sys.exit("Không phải nhân ARM64 (hoặc nén kiểu lạ).")
    if any(w in k for w in (b"KP1158", b"kpimg")): sys.exit("DỪNG: boot này đã vá KernelPatch/APatch, có thể chứa superkey. Xoá tệp, xin lại bản gốc.")
    m = re.search(rb"Linux version (\d+)\.(\d+)\.(\d+)", k); v = tuple(map(int, m.groups())) if m else (0, 0, 0)
    print("Nhân:", ".".join(map(str, v)), "| cỡ", len(k) >> 20, "MB")
    with tempfile.TemporaryDirectory() as t:
        img = os.path.join(t, "Image"); open(img, "wb").write(k)
        if len(sys.argv) > 3: open(sys.argv[3], "wb").write(k)
        run = lambda f: subprocess.run([kpt, f, "-i", img], capture_output=True, text=True, errors="replace", cwd=t).stdout
        sym = {}
        for l in run("-d").splitlines():
            p = l.split()
            if len(p) == 3 and p[0].startswith("0x"): sym.setdefault(p[2], int(p[0], 16))
        cfg = [l for l in run("-f").splitlines() if l.startswith("CONFIG_")]
    if len(sym) < 5000: sys.exit("Không đọc được bảng tên hàm (kallsyms): KernelPatch cũng sẽ không vá được nhân này.")
    # đếm lệnh BL/B tới từng hàm: hàm không ai gọi = trình biên dịch đã nhúng nó, móc vào đó vô ích
    w = array("I"); w.frombytes(k[:len(k) & ~3]); hit = {}
    want = {sym["security_" + o] for o in OPS if "security_" + o in sym}
    for i, x in enumerate(w):
        if x & 0x7c000000 == 0x14000000:
            o = x & 0x3ffffff; o -= (o & 0x2000000) << 1; a = (i + o) * 4
            if a in want: hit[a] = hit.get(a, 0) + 1
    warn = bad = 0
    for o in OPS:
        se, sl = "security_" + o, "selinux_" + SEL.get(o, o)
        called = hit.get(sym.get(se), 0)
        alt = sl in sym or any(n.startswith((sl + ".", sl + "$")) and not n.endswith(".cfi_jt") for n in sym)
        if o == "move_mount" and v < (5, 2, 0): continue
        if alt: st = "ổn" + ("" if called else " (security_* bị nhúng, dùng selinux_*)")
        elif called: st = "tạm được: chỉ có security_*, có thể bị nhúng một phần"; warn += 1
        else: st = "KHÔNG MÓC ĐƯỢC"; bad += 1
        print("  %-20s %s" % (o, st))
    miss = [n for n in NEED if n not in sym]
    if miss: print("Thiếu hàm:", ", ".join(miss)); bad += len(miss)
    known = v < (6, 5, 0) or v[:2] in ((6, 6), (6, 12))
    if not known: print("Bố cục struct file của đời nhân này chưa được đo: khoá tệp sẽ tự tắt (đo bằng btf.py)"); warn += 1
    for c in cfg:
        for p, why in VENDOR.items():
            if c.startswith(p) and c.split("=")[-1] not in ("n", '""'): print("Lưu ý:", why, "(" + c + ")"); warn += 1
    for p, n in (("CONFIG_LTO_CLANG=y", "LTO"), ("CONFIG_LTO_CLANG_THIN=y", "ThinLTO"), ("CONFIG_LTO_CLANG_FULL=y", "LTO"), ("CONFIG_CFI_CLANG=y", "CFI"), ("CONFIG_SHADOW_CALL_STACK=y", "SCS")):
        if p in cfg: print("Cách dựng:", n)
    print("== KẾT LUẬN:", "có %d chỗ không chạy được" % bad if bad else "có %d điểm cần để ý" % warn if warn else "không thấy gì lạ", "| vẫn phải Load thử trên máy thật ==")
    sys.exit(2 if bad else 0)
if __name__ == "__main__":
    main()
