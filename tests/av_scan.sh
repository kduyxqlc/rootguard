#!/bin/bash
# Thử đường quét virus (rguard av) với mksh = shell của Android và dash. YARA/ClamAV/pm là đồ giả: chỉ thử phần
# của Root Guard (chọn app, chọn tệp, app chia nhỏ, chạy nền, dừng, tiến trình chết). Cần root: sudo tests/av_scan.sh
# Lý do có bài này: 12/2026 mọi lượt quét không soát tệp nào mà vẫn báo "0 nguy hiểm", chỉ hỏng trên mksh.
set -u
cd "$(dirname "$0")/.." || exit 1
[ "$(id -u)" = 0 ] || { echo "cần root"; exit 1; }
W=$(mktemp -d); trap 'rm -rf "${W:?}"' EXIT
bad=0
ck() { if eval "$2"; then echo "  [ĐẠT] $1"; else echo "  [TRƯỢT] $1"; bad=1; fi; }
mkdir -p "$W/bin" "$W/app/com.a.one" "$W/app/com.b.two" "$W/dl/thu muc"
cp -r modules/root_guard "$W/mod"
# RootGuardK giả: $W/kst = 0 (không có/cũ), 1 (đang mở bảo trì), 2 (đang khoá)
python3 - "$W/mod/bin/rg" "$W/kst" <<'PY'
import sys
p,k=sys.argv[1:]; s=open(p).read(); i=s.index('\nkpm_dump() {'); j=s.index('\n}\n',i)
open(p,'w').write(s[:i]+'''
kpm_dump() { case "$(cat %s 2>/dev/null)" in 1) echo "lock MO maint_left=9"; echo "lock2 rdev=1 av=1 disks=1 dm=1";; 2) echo "lock KHOA maint_left=0"; echo "lock2 rdev=1 av=1 disks=1 dm=1";; esac''' % k+s[j:])
PY
mk() { python3 - "$@" <<'PY'
import sys,zipfile
z=zipfile.ZipFile(sys.argv[1],'w')
for a in sys.argv[2:]:
    n,v=a.split('=',1); z.writestr(n,open(v[1:],'rb').read() if v[:1]=='@' else v)
z.close()
PY
}
mk "$W/app/com.a.one/base.apk" classes.dex=clean
mk "$W/app/com.b.two/base.apk" classes.dex=clean
mk "$W/app/com.b.two/split_config.arm64_v8a.apk" lib/arm64-v8a/libx.so=BADCODE
mk "$W/dl/thu muc/tep [1] | la.apk" classes.dex=BADCODE
mk "$W/dl/goi.xapk" "in/base.apk=@$W/dl/thu muc/tep [1] | la.apk"
echo 'SUSPECT' > "$W/dl/nghi.bin"; echo 'FAKEVIRUS' > "$W/dl/clam.txt"; echo hello > "$W/dl/sach.txt"
cat > "$W/bin/pm" <<EOS
#!/bin/sh
[ "\$1 \$2" = "list packages" ] && { echo "package:$W/app/com.a.one/base.apk=com.a.one"; echo "package:$W/app/com.b.two/base.apk=com.b.two"; }
EOS
printf '#!/bin/sh\nexit 0\n' | tee "$W/bin/cmd" > "$W/bin/am"
for sh in mksh dash; do
  echo "== $sh =="
  D=$W/data.$sh; mkdir -p "$D/av/clamav/db"; ln -sf "$(command -v $sh)" "$W/bin/sh"
  echo av-v1 > "$D/av/tag"; echo x > "$D/av/rules.yarc"; : | gzip > "$D/av/hashes.txt.gz"
  echo x > "$D/av/clamav/db/main.cvd"; echo x > "$D/av/clamav/db/daily.cvd"
  cat > "$D/av/yara" <<'EOS'
#!/bin/bash
f=${@: -1}; grep -q BADCODE "$f" && echo "RG_MAL_test $f"; grep -q com/metasploit/stage "$f" && echo "RG_MAL_msf $f"; grep -q SUSPECT "$f" && echo "cong_dong $f"; exit 0
EOS
  cat > "$D/av/clamav/clamscan" <<'EOS'
#!/bin/bash
while [ $# -gt 0 ]; do [ "$1" = -f ] && l=$2; shift; done; rc=0
[ -n "${SLOW:-}" ] && sleep "$SLOW"
while IFS= read -r p; do if grep -q 'FAKEVIRUS\|EICAR' "$p"; then echo "$p: Eicar-Test-Signature FOUND"; rc=1; else echo "$p: OK"; fi; done < "$l"
echo; echo "----------- SCAN SUMMARY -----------"; echo "Known viruses: $([ -e KVFILE ] && echo 5 || echo 3600000)"; echo "Infected files: 0"
exit $rc
EOS
  sed -i "s|KVFILE|$W/rut|" "$D/av/clamav/clamscan"
  chmod +x "$W"/bin/* "$D/av/yara" "$D/av/clamav/clamscan"
  rg() { env PATH="$W/bin:$PATH" RG_DATA="$D" RG_MOD="$W/mod" RG_LANG=vi RG_TEST_DIR="$W/dl" "$sh" "$W/mod/bin/rg" "$@" 2>&1; }
  rg lang vi >/dev/null
  o=$(rg av scan); ck "quét mọi app: thấy mã độc trong split" 'grep -q "NGUY HIỂM.*com.b.two \[split_config.arm64_v8a.apk\]" <<<"$o" && grep -q "^AV_SCAN 3 1 0" <<<"$o"'
  o=$(rg av scan com.a.one); ck "chọn 1 app" 'grep -q "^AV_SCAN 1 0 0" <<<"$o"'
  o=$(rg av scan com.a.one com.b.two); ck "chọn nhiều app" 'grep -q "^AV_SCAN 3 1 0" <<<"$o"'
  o=$(rg av scan com.khong.co); ck "app không có: báo rõ, không nói đã sạch" 'grep -q "Không thấy app hoặc tệp: com.khong.co" <<<"$o" && grep -q "Không có gì để quét" <<<"$o"'
  o=$(rg av scan "$W/dl/thu muc/tep [1] | la.apk"); ck "tên tệp có dấu cách, [ ], |" 'grep -q "^AV_SCAN 1 1 0" <<<"$o"'
  o=$(rg av scan "$W/dl/clam.txt" "$W/dl/sach.txt"); ck "chọn nhiều tệp, ClamAV bắt được" 'grep -q "clam.txt: ClamAV:Eicar" <<<"$o" && grep -q "^AV_SCAN 2 1 0" <<<"$o"'
  o=$(cd "$W/dl" && rg av scan goi.xapk); ck "đường dẫn tương đối + APK nằm trong .xapk" 'grep -q "^AV_SCAN 1 1 0" <<<"$o"'
  o=$(rg av scan "$W/dl"); ck "chọn thư mục" 'grep -q "^AV_SCAN 5 3 1" <<<"$o"'
  o=$(rg av last); ck "xem lại kết quả" 'grep -q "Đã quét 5 tệp: 3 nguy hiểm, 1 nghi vấn" <<<"$o" && ! grep -q "^AV_" <<<"$o"'
  o=$(rg av test); ck "rguard av test" 'grep -q "ĐẠT.*YARA" <<<"$o" && grep -q "ĐẠT.*EICAR" <<<"$o" && ! ls "$W"/dl/rg_test_* 2>/dev/null | grep -q .'
  # bộ quét bị tráo: mạng giả phục vụ từ $W/net
  # (rguard chỉ nhận yara là tệp ELF: bọc bài giả bằng một chương trình C nhỏ)
  mkdir -p "$W/net"; cp "$D/av/yara" "$W/yara.sh"
  printf '#include <unistd.h>\nint main(int c, char **v) { v[0] = "%s"; return execv(v[0], v); }\n' "$W/yara.sh" > "$W/y.c"; cc -o "$W/net/yara-aarch64" "$W/y.c"; cp "$W/net/yara-aarch64" "$D/av/yara"; cp "$D/av/rules.yarc" "$D/av/hashes.txt.gz" "$W/net/"; echo built=2026-12-20 > "$W/net/index.txt"; cp "$W/net/index.txt" "$D/av/"
  cp "$D/av/clamav/clamscan" "$W/net/clamscan-aarch64"; ( cd "$W/net" && sha256sum yara-aarch64 rules.yarc hashes.txt.gz index.txt > SHA256SUMS.txt && sha256sum clamscan-aarch64 > SHA256SUMS-clamav.txt )
  echo '{"browser_download_url": "https://github.com/kduyxqlc/rootguard/releases/download/av-v1/rules.yarc"}' > "$W/net/releases"
  cat > "$W/curl" <<'EOS'
#!/bin/bash
while [ $# -gt 0 ]; do case "$1" in -o) o=$2; shift;; http*) u=$1;; esac; shift; done
b=${u##*/}; b=${b%%\?*}; [ -f "NET/$b" ] && cp "NET/$b" "$o"
EOS
  sed -i "s|NET|$W/net|g" "$W/curl"; chmod +x "$W/curl"; export RG_UPDATE_CURL="$W/curl"
  o=$(rg av scan com.b.two); ck "bộ quét đúng bản chính thức: quét luôn" 'grep -q "^AV_SCAN 2 1 0" <<<"$o" && ! grep -q "khác bản\|Chưa đối chiếu" <<<"$o"'
  printf '#!/bin/sh\nexit 0\n' > "$D/av/yara"; o=$(rg av scan com.b.two); ck "YARA bị tráo thành luôn sạch: tải lại, vẫn bắt được" 'grep -q "có thể đã bị sửa" <<<"$o" && grep -q "^AV_SCAN 2 1 0" <<<"$o" && cmp -s "$D/av/yara" "$W/net/yara-aarch64"'
  printf '#!/bin/sh\nexit 0\n' > "$D/av/clamav/clamscan"; echo x > "$D/av/clamav/db/bo-qua.ign2"; o=$(rg av scan "$W/dl/clam.txt")
  ck "ClamAV bị tráo + danh sách bỏ qua lạ: khôi phục, vẫn bắt được" 'grep -q "^AV_SCAN 1 1 0" <<<"$o" && [ ! -e "$D/av/clamav/db/bo-qua.ign2" ] && [ -x "$D/av/clamav/clamscan" ]'
  printf '#!/bin/sh\nexit 0\n' > "$D/av/yara"; mv "$W/net/yara-aarch64" "$W/net/x"; o=$(rg av scan com.b.two); ck "tráo mà không tải lại được: dừng, không báo sạch" '! grep -q "^AV_SCAN" <<<"$o" && grep -q "Dừng" <<<"$o"'
  mv "$W/net/x" "$W/net/yara-aarch64"; unset RG_UPDATE_CURL; cp "$W/net/yara-aarch64" "$D/av/yara"; chmod +x "$D/av/yara"
  o=$(rg av scan com.b.two); ck "không có mạng: vẫn quét, nói rõ chưa đối chiếu" 'grep -q "Chưa đối chiếu" <<<"$o" && grep -q "^AV_SCAN 2 1 0" <<<"$o"'
  # ---- bộ gốc khoá trong nhân (RootGuardK 0.19) ----
  sums() { ( cd "$W/net" && sha256sum yara-aarch64 rules.yarc hashes.txt.gz index.txt > SHA256SUMS.txt ); }
  h() { ( cd "$D/av/base" && cat yara rules.yarc hashes.txt.gz index.txt | sha256sum ); }
  ck "không có RootGuardK 0.19: không đặt bộ gốc" '[ ! -e "$D/av/base" ]'
  echo 2 > "$W/kst"; export RG_UPDATE_CURL="$W/curl"
  o=$(rg av scan com.b.two "$W/dl/clam.txt"); ck "có khoá: tự đặt bộ gốc + ClamAV vào chỗ khoá, quét đúng" 'grep -q "Đã khoá bộ quét gốc" <<<"$o" && grep -q "^AV_SCAN 3 2 0" <<<"$o" && [ -x "$D/av/base/yara" ] && [ -x "$D/av/base-cv/clamscan" ] && [ ! -e "$D/av/clamav/clamscan" ] && ! ls -A "$D/av" | grep -q "^\.b\."'
  b0=$(h); unset RG_UPDATE_CURL
  echo x > "$D/av/clamav/db/main.cld"; : > "$W/rut"; o=$(rg av scan "$W/dl/clam.txt"); rm -f "$W/rut"; ck "main.cld giả bị xoá cả khi mất mạng; kho mẫu bị rút ruột thì nói ra" '[ ! -e "$D/av/clamav/db/main.cld" ] && grep -q "chỉ nạp được 5 mẫu" <<<"$o"'
  printf '#!/bin/sh\nexit 0\n' > "$D/av/yara"; echo x > "$D/av/clamav/db/bo-qua.ign2"; printf '#!/bin/sh\nexit 0\n' > "$D/av/clamav/clamscan"; chmod +x "$D/av/clamav/clamscan"
  o=$(rg av scan com.b.two "$W/dl/clam.txt"); ck "mất mạng + bản mới và ClamAV ngoài bị tráo: bộ gốc vẫn bắt được" 'grep -q "bộ gốc đã khoá" <<<"$o" && grep -q "^AV_SCAN 3 2 0" <<<"$o"'
  rm -rf "$D/av/yara" "$D/av/rules.yarc" "$D/av/tag" "$D/av/index.txt"; mkdir "$D/av/hashes.txt.gz.d"; o=$(rg av scan com.b.two); ck "xoá sạch bản mới: lấy lại từ bộ gốc" 'grep -q "^AV_SCAN 2 1 0" <<<"$o" && [ -x "$D/av/yara" ]'; rmdir "$D/av/hashes.txt.gz.d"
  export RG_UPDATE_CURL="$W/curl"; echo y > "$W/net/rules.yarc"; echo built=2026-12-23 > "$W/net/index.txt"; sums
  o=$(rg av scan com.b.two); ck "luật mới hằng ngày: tải bản mới, bộ gốc giữ nguyên, không báo hai lần" 'grep -q "^AV_SCAN 2 1 0" <<<"$o" && [ "$(h)" = "$b0" ] && [ "$(cat "$D/av/rules.yarc")" = y ] && [ "$(grep -c "NGUY HIỂM" <<<"$o")" = 1 ] && ! grep -q "Bộ quét gốc (đã khoá) khác" <<<"$o"'
  printf '#!/bin/sh\nexit 0\n' > "$D/av/yara"; mv "$W/net/yara-aarch64" "$W/net/x"; o=$(rg av scan com.b.two); ck "tráo mà không tải lại được: quét bằng bộ gốc" 'grep -q "quét bằng bộ gốc đã khoá" <<<"$o" && grep -q "^AV_SCAN 2 1 0" <<<"$o"'; mv "$W/net/x" "$W/net/yara-aarch64"
  o=$(rg av); ck "trạng thái nói rõ bộ gốc đang khoá" 'grep -q "Bộ gốc: KHOÁ" <<<"$o"'
  echo 1 > "$W/kst"; o=$(rg av update); ck "mở bảo trì + cập nhật: bộ gốc lên bản mới" '[ "$(cat "$D/av/base/rules.yarc")" = y ] && [ "$(h)" != "$b0" ]'
  echo 2 > "$W/kst"; rm -rf "$D/av/base"; mkdir "$W/gia.$sh"; cp "$D/av/rules.yarc" "$D/av/hashes.txt.gz" "$D/av/index.txt" "$W/gia.$sh/"; printf '#!/bin/sh\nexit 0\n' > "$W/gia.$sh/yara"; chmod +x "$W/gia.$sh/yara"; ln -s "$W/gia.$sh" "$D/av/base"
  o=$(rg av scan com.b.two); ck "bộ gốc giả (liên kết) đặt sẵn: báo, vẫn bắt được bằng bản đã đối chiếu" 'grep -q "khác bản chính thức hiện tại" <<<"$o" && grep -q "^AV_SCAN 2 1 0" <<<"$o"'
  rm -f "$D/av/base"; mv "$W/gia.$sh" "$D/av/base"; o=$(rg av scan com.b.two); ck "bộ gốc giả (thư mục thật) đặt sẵn: báo, vẫn bắt được" 'grep -q "khác bản chính thức hiện tại" <<<"$o" && grep -q "^AV_SCAN 2 1 0" <<<"$o"'
  o=$(rg av clamav remove); ck "xoá ClamAV khi đang khoá: nói rõ phần còn lại" 'grep -q "còn trong chỗ khoá" <<<"$o" && [ ! -e "$D/av/clamav" ]'
  echo 0 > "$W/kst"; unset RG_UPDATE_CURL; rm -rf "$D/av/base" "$D/av/base-cv"; mkdir -p "$D/av/clamav/db"; echo x > "$D/av/clamav/db/main.cvd"; echo x > "$D/av/clamav/db/daily.cvd"; cp "$W/net/clamscan-aarch64" "$D/av/clamav/clamscan"; chmod +x "$D/av/clamav/clamscan"
  # terminal bị đóng giữa chừng: lượt quét nền vẫn xong
  ( export SLOW=4; rg av scan com.b.two >/dev/null ) & f=$!; sleep 2; pkill -HUP -P $f 2>/dev/null; kill -HUP $f 2>/dev/null; sleep 6
  ck "đóng terminal giữa chừng vẫn quét xong" 'grep -q "^AV_SCAN 2 1 0" "$D/av/scan.log"'
  # dừng
  ( export SLOW=30; rg av scan com.b.two > "$W/o" ) & f=$!; sleep 3; o=$(rg av stop); wait $f
  ck "rguard av stop" 'grep -q "Đã dừng" <<<"$o" && grep -q "Đã dừng" "$W/o" && [ ! -e "$D/av/scan.pid" ] && ! ls -A "$D/av" | grep -q "^\.\(t\|cv\|tl\)\."'
  # tiến trình nền bị giết: không treo mãi
  ( export SLOW=30; rg av scan com.b.two > "$W/o" ) & f=$!; sleep 3; kill -KILL -- "-$(cat "$D/av/scan.pid")"; wait $f
  ck "tiến trình nền chết: báo, không treo" 'grep -q "dừng giữa chừng" "$W/o"'
  # số pid cũ thuộc tiến trình khác (sau khởi động lại): vẫn quét được
  echo $$ > "$D/av/scan.pid"; o=$(rg av scan com.a.one); ck "pid cũ của tiến trình khác không chặn quét" 'grep -q "^AV_SCAN 1 0 0" <<<"$o"'
done
[ $bad = 0 ] && echo "ĐẠT HẾT" || echo "CÓ LỖI"; exit $bad
