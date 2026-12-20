#!/bin/bash
# Dựng bộ quét virus (rguard av): YARA cho Android aarch64 + luật đã biên dịch + (tuỳ chọn) danh sách mã băm mã độc APK.
# Cần: NDK (biến NDK), autotools, python3. Khoá abuse.ch (ABUSECH_AUTH_KEY) là tuỳ chọn: thiếu thì chỉ có luật YARA.
set -euo pipefail
YARA_VER=v4.5.2
HERE=$(cd "$(dirname "$0")" && pwd); OUT="$HERE/out"; W="$HERE/work"
rm -rf "$OUT" "$W"; mkdir -p "$OUT" "$W"
git clone -q --depth 1 -b "$YARA_VER" https://github.com/VirusTotal/yara.git "$W/yara-host"
git clone -q --depth 1 -b "$YARA_VER" https://github.com/VirusTotal/yara.git "$W/yara-and"
OPTS="--disable-shared --enable-static --without-crypto --disable-magic --disable-cuckoo --disable-dotnet"
( cd "$W/yara-host" && ./bootstrap.sh >/dev/null && ./configure $OPTS >/dev/null && make -j"$(nproc)" >/dev/null )
T="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
( cd "$W/yara-and" && ./bootstrap.sh >/dev/null && \
  CC="$T/aarch64-linux-android26-clang" AR="$T/llvm-ar" RANLIB="$T/llvm-ranlib" \
  ./configure --host=aarch64-linux-android $OPTS CFLAGS="-O2 -fPIE" LDFLAGS="-pie" >/dev/null && make -j"$(nproc)" >/dev/null )
"$T/llvm-strip" -o "$OUT/yara-aarch64" "$W/yara-and/yara"
# luật: của Root Guard + luật Android cộng đồng (Yara-Rules, GPL-2.0) còn biên dịch được với YARA lõi
git clone -q --depth 1 https://github.com/Yara-Rules/rules.git "$W/yr"
mkdir -p "$W/rules"; cp "$HERE"/rules/*.yar "$W/rules/"
n_ext=0
for f in "$W"/yr/deprecated/Android/*.yar; do
  # bỏ luật quá lỏng (android_meterpreter khớp chữ "eval"/"base64_decode" -> báo nhầm app thường)
  awk '/^rule android_meterpreter/{skip=1} skip&&/^}/{skip=0;next} !skip' "$f" > "$W/t.yar"
  if "$W/yara-host/yarac" "$W/t.yar" "$W/t.yarc" 2>/dev/null; then cp "$W/t.yar" "$W/rules/yr_$(basename "$f")"; n_ext=$((n_ext+1)); fi
done
"$W/yara-host/yarac" "$W"/rules/*.yar "$OUT/rules.yarc"
n_rules=$(grep -hcE '^\s*(private\s+)?rule\s' "$W"/rules/*.yar | awk '{s+=$1} END{print s}')
# danh sách mã băm APK độc (MalwareBazaar, abuse.ch - dữ liệu CC0) nếu có khoá
n_hash=0
if [ -n "${ABUSECH_AUTH_KEY:-}" ]; then
  # abuse.ch (2025+): khoá nằm trong đường dẫn; địa chỉ cũ /export/csv/full/ trả 410. Thử bản đầy đủ rồi tới bản 48 giờ.
  got=
  for u in "https://mb-api.abuse.ch/v2/files/exports/$ABUSECH_AUTH_KEY/full_csv.zip" \
           "https://mb-api.abuse.ch/v2/files/exports/$ABUSECH_AUTH_KEY/full.csv.zip" \
           "https://mb-api.abuse.ch/v2/files/exports/$ABUSECH_AUTH_KEY/full.zip" \
           "https://mb-api.abuse.ch/v2/files/exports/$ABUSECH_AUTH_KEY/full.csv" \
           "https://mb-api.abuse.ch/v2/files/exports/$ABUSECH_AUTH_KEY/recent.csv"; do
    rm -f "$W/dl"
    c=$(curl -sSL --max-time 1500 --retry 2 -o "$W/dl" -w '%{http_code} %{size_download}' "$u" 2>/dev/null || echo "000 0")
    echo "mã băm: $(basename "$u") -> HTTP ${c%% *}, ${c##* } byte"   # chỉ in tên tệp, không in khoá
    [ "${c%% *}" = 200 ] && [ -s "$W/dl" ] || continue
    if [ "$(head -c 2 "$W/dl")" = PK ]; then ( cd "$W" && unzip -q -o dl ) && got=1; else mv "$W/dl" "$W/mb.csv"; got=1; fi
    [ -n "$got" ] && { echo "mã băm: tải được ($(basename "$u"))"; break; }
  done
  if [ -n "$got" ]; then
    python3 - "$W" "$OUT/hashes.txt" <<'PY'
import csv, glob, sys, re
w, out = sys.argv[1], sys.argv[2]; hs = set()
for f in glob.glob(w + '/*.csv'):
    for row in csv.reader((l for l in open(f, encoding='utf-8', errors='ignore') if not l.startswith('#')), skipinitialspace=True):
        if len(row) > 6 and row[6].strip().lower() == 'apk' and re.fullmatch(r'[0-9a-f]{64}', row[1].strip()): hs.add(row[1].strip())
open(out, 'w').write(''.join(h + '\n' for h in sorted(hs)))
print(len(hs))
PY
    n_hash=$(wc -l < "$OUT/hashes.txt")
  else echo "::warning::không tải được danh sách mã băm (khoá sai hoặc abuse.ch đổi địa chỉ) - chỉ phát hành luật YARA"; fi
fi
[ -f "$OUT/hashes.txt" ] || : > "$OUT/hashes.txt"
# danh sách gốc trong kho (tools/av/seed, MalwareBazaar CC0, chỉ mã băm APK) - luôn gộp vào
for sd in "$HERE"/seed/*.txt.gz; do [ -s "$sd" ] || continue
  { gzip -dc "$sd" | grep -E '^[0-9a-f]{64}$'; cat "$OUT/hashes.txt"; } | sort -u > "$OUT/h.all" && mv "$OUT/h.all" "$OUT/hashes.txt"; done
# cộng dồn với danh sách của release av-v* hiện có (bản 48 giờ chạy hằng ngày -> danh sách lớn dần)
if [ -n "${PREV_HASHES:-}" ] && [ -s "$PREV_HASHES" ]; then
  { gzip -dc "$PREV_HASHES" 2>/dev/null | grep -E '^[0-9a-f]{64}$'; cat "$OUT/hashes.txt"; } | sort -u > "$OUT/h.all" && mv "$OUT/h.all" "$OUT/hashes.txt"
fi
n_hash=$(grep -c . "$OUT/hashes.txt" || true)
gzip -9n "$OUT/hashes.txt"
cat > "$OUT/LICENSES.txt" <<L
yara $YARA_VER - BSD-3-Clause (VirusTotal)
luật rg_*.yar - GPL-3.0 (Root Guard); luật yr_*.yar - GPL-2.0 (Yara-Rules, github.com/Yara-Rules/rules)
hashes.txt.gz - MalwareBazaar (abuse.ch), CC0
L
printf 'yara=%s\nrules=%s\nrules_ext=%s\nhashes=%s\nbuilt=%s\n' "$YARA_VER" "$n_rules" "$n_ext" "$n_hash" "$(date -u +%Y-%m-%d)" > "$OUT/index.txt"
( cd "$OUT" && sha256sum yara-aarch64 rules.yarc hashes.txt.gz LICENSES.txt index.txt > SHA256SUMS.txt )
cat "$OUT/index.txt"
