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
exit $rc
EOS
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
