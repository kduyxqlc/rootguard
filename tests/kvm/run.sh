#!/bin/bash
# Chạy RootGuardK trên một nhân ARM64 thật trong QEMU. Dùng: run.sh <Image> <kptools> <kpimg> <RootGuardK.kpm> <sepolicy> [thư mục .ko] ; in nhật ký ra stdout
set -eu
img=$1 kpt=$(readlink -f "$2") kpi=$3 kpm=$4 pol=$5 ko=${6:-}; here=$(dirname "$(readlink -f "$0")")
w=$(mktemp -d); trap 'rm -rf "${w:?}"' EXIT; mkdir "$w/r"
aarch64-linux-gnu-gcc -static -O1 -Wall -Wno-unused-result -o "$w/r/init" "$here/init.c"; cp "$kpm" "$w/r/rk.kpm"; cp "$pol" "$w/r/sepolicy"
[ -z "$ko" ] || cp "$ko"/*.ko "$w/r/"
aarch64-linux-gnu-gcc -static -O1 -o "$w/r/rgsut" "$here/../../tools/rgsut/rgsut.c" 2>/dev/null || true   # công cụ thật mà rguard dùng để thử trên máy
# hệ tệp ext4 nhỏ đóng vai phân vùng cảm biến (persist)
mkdir "$w/ps"; echo so-hieu-chuan > "$w/ps/sensors"; mke2fs -q -t ext4 -O ^has_journal,^metadata_csum -d "$w/ps" "$w/r/persist.img" 3m 2>/dev/null || rm -f "$w/r/persist.img"
( cd "$w/r" && find . | cpio -o -H newc --quiet | gzip -1 ) > "$w/i.gz"
if [ "${KP:-1}" = 1 ]; then "$kpt" -p -i "$img" -k "$kpi" -s khoathu123 -o "$w/Image" > "$w/kp.log" 2>&1 || { tail -n 20 "$w/kp.log"; exit 1; }; else cp "$img" "$w/Image"; fi
timeout "${T:-400}" qemu-system-aarch64 -M "virt,gic-version=3${MACH:-}" -cpu "${CPU:-cortex-a76}" -smp 4 -m "${MEM:-1536}" -nographic -nic none ${QX:-} -no-reboot -kernel "$w/Image" -initrd "$w/i.gz" \
  -append "console=ttyAMA0 security=selinux selinux=1 enforcing=0 rdinit=/init loglevel=${LL:-4} panic=1 loop.max_part=7 ${EXTRA:-}" < /dev/null || echo "== QEMU mã $? =="
