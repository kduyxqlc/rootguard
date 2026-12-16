#!/bin/sh
# Dựng file nhị phân và gói zip module. Cần: python3, Pillow, ziglang (pip install ziglang), zip.
# KPM dựng riêng: cd kpm/rootguardk && make KP_DIR=...
set -e
cd "$(dirname "$0")"; ROOT=$PWD; OUT=$ROOT/out; mkdir -p "$OUT"
CC="python3 -m ziglang cc -target aarch64-linux-musl -O2 -static -s"
(cd tools/rgsplash && python3 gen.py && $CC -o "$ROOT/modules/root_guard/bin/rgsplash" rgsplash.c)
$CC -o modules/root_guard/bin/rgsut tools/rgsut/rgsut.c
$CC -o modules/root_guard/bin/rgpin tools/rgpin/rgpin.c
for m in root_guard clean_root_traces; do
  v=$(sed -n 's/^version=//p' modules/$m/module.prop)
  (cd modules/$m && rm -f "$OUT/${m}_$v.zip" && zip -qr9 "$OUT/${m}_$v.zip" .)
done
echo "Xong: $OUT"
echo "Ảnh nền splash (splash_base.bmp) và animation khởi động phải tự dựng từ file GỐC của máy bạn - xem README."
