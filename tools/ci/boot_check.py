#!/usr/bin/env python3
"""Soi tệp đính kèm trong bài mới (issue / bình luận): boot đã vá APatch có superkey dạng chữ thường, mà bài thì công khai.
Thấy thì gỡ link khỏi bài và nhắc chủ bài đổi superkey. Chỉ đọc, không chạy gì trong tệp; không in nội dung tệp ra nhật ký.
Chạy trong .github/workflows/boot-check.yml. Thử tại chỗ: python3 tools/ci/boot_check.py <tệp...> -> in SACH / DA_VA."""
import hashlib, io, json, os, re, sys, urllib.request, zipfile, zlib
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "tests", "kvm"))
import kcheck

MARK = re.compile(rb"KP1158|kpimg|root_superkey")
MAX = 320 << 20
LINK = re.compile(r"https://github\.com/(?:user-attachments/files/\d+|[\w.-]+/[\w.-]+/files/\d+)/([\w.%+-]{1,200})")
KINDS = (".img", ".gz", ".zip", ".lz4", ".bin")

def gunzip(b):
    d = zlib.decompressobj(31)
    return d.decompress(b, MAX)

def patched(b, depth=0):
    """tệp (hoặc nhân nén bên trong) còn dấu KernelPatch không"""
    if MARK.search(b): return True
    if depth > 2: return False
    if b[:8] == b"ANDROID!": return patched(kcheck.kernel_of(b), depth + 1)
    if b[:2] == b"\x1f\x8b": return patched(gunzip(b), depth + 1)
    if b[:4] == b"\x02\x21\x4c\x18": return patched(kcheck.lz4_legacy(b), depth + 1)
    if b[:4] == b"PK\x03\x04":
        with zipfile.ZipFile(io.BytesIO(b)) as z:
            for i in z.infolist()[:20]:
                if not i.is_dir() and i.file_size <= MAX and i.filename.lower().endswith(KINDS) and patched(z.read(i), depth + 1): return True
    return False

def image(b, depth=0):
    """nhân ARM64 đã giải nén bên trong tệp (None nếu không thấy)"""
    if b[56:60] == b"ARMd": return b
    if depth > 2: return None
    if b[:8] == b"ANDROID!": return image(kcheck.kernel_of(b), depth + 1)
    if b[:2] == b"\x1f\x8b": return image(gunzip(b), depth + 1)
    if b[:4] == b"\x02\x21\x4c\x18": return image(kcheck.lz4_legacy(b), depth + 1)
    if b[:4] == b"PK\x03\x04":
        with zipfile.ZipFile(io.BytesIO(b)) as z:
            for i in z.infolist()[:20]:
                if not i.is_dir() and i.file_size <= MAX and i.filename.lower().endswith(KINDS):
                    k = image(z.read(i), depth + 1)
                    if k: return k
    return None

def api(method, path, body):
    r = urllib.request.Request("https://api.github.com" + path, data=json.dumps(body).encode(), method=method, headers={
        "Authorization": "Bearer " + os.environ["GH_TOKEN"], "Accept": "application/vnd.github+json", "Content-Type": "application/json"})
    with urllib.request.urlopen(r, timeout=60): pass

NOTE = """Mình đã gỡ một tệp đính kèm khỏi bài này: đó là boot **đã vá APatch**, không phải nhân gốc.

Bài đăng là công khai nên vì an toàn, **hãy đổi superkey ngay** (vá lại boot trong APatch với khoá mới), rồi gửi lại bằng nút **Lấy nhân gốc** trong app (Cài đặt › RootGuardK) hoặc `rguard kernel xuat`. Tệp do nút này tạo ra đã gỡ sạch phần vá.

_An attachment was removed: it was an APatch-patched boot image. Please change your superkey now, then send the file made by **Get stock kernel** in the app. (automatic check)_"""

def main():
    with open(os.environ["GITHUB_EVENT_PATH"], encoding="utf-8") as f: ev = json.load(f)
    repo, n = os.environ["GITHUB_REPOSITORY"], int(ev["issue"]["number"])
    if not re.fullmatch(r"[\w.-]+/[\w.-]+", repo): sys.exit("repo?")
    cm = ev.get("comment"); body = (cm or ev["issue"]).get("body") or ""; bad = []
    seen = []
    for m in LINK.finditer(body):
        if m.group(0) not in seen and m.group(1).lower().endswith(KINDS): seen.append(m.group(0))
    for u in seen[:4]:
        try:
            with urllib.request.urlopen(u, timeout=120) as r: b = r.read(MAX + 1)
            if len(b) > MAX: continue
            if patched(b): bad.append(u); continue
            k = image(b); out = os.environ.get("RG_OUT")  # nhân sạch: để bước sau (không có token) phân tích
            if k and out:
                with open(os.path.join(out, "k%d.img" % seen.index(u)), "wb") as f: f.write(k)
                print("nhân sạch, SHA256", hashlib.sha256(k).hexdigest())
        except Exception as e: print("không soi được một tệp:", type(e).__name__)
    print("tệp soi: %d, phải gỡ: %d" % (len(seen[:4]), len(bad)))
    if not bad: return
    for u in bad: body = re.sub(r"\[[^\]\n]*\]\(" + re.escape(u) + r"\)|" + re.escape(u), "(đã gỡ tệp: boot đã vá)", body)
    api("PATCH", "/repos/%s/issues/%s" % (repo, "comments/%d" % int(cm["id"]) if cm else n), {"body": body})
    api("POST", "/repos/%s/issues/%d/comments" % (repo, n), {"body": NOTE})

if __name__ == "__main__":
    if len(sys.argv) > 1:
        for p in sys.argv[1:]:
            with open(p, "rb") as f: print("DA_VA" if patched(f.read()) else "SACH", os.path.basename(p))
    else: main()
