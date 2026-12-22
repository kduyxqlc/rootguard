#!/bin/bash
# Thử RootGuardK trên một đời nhân: ci.sh <đời nhân> <RootGuardK.kpm>. Cần: qemu-system-arm, gcc-aarch64-linux-gnu, checkpolicy, cpio, unzip.
set -euo pipefail
v=$1 kpm=$(readlink -f "$2"); cd "$(dirname "$0")"; w=${W:-/tmp/kvm-$v}; mkdir -p "$w"
get() { [ -s "$3" ] || curl -fsSL --retry 3 -o "$3" "$1"; echo "$2  $3" | sha256sum -c --quiet; }
KP=https://github.com/bmax121/KernelPatch/releases/download/0.14.0
get $KP/kptools-linux 4964fe04a3e97da486417c408af7c7a2a789e7ce873d8dde9a6b9ce3ff3b64e2 "$w/kptools"; chmod 755 "$w/kptools"
get $KP/kpimg-android 97dfaf5d8f56b22b3ba72d571e48676aa6c3cd10e0d9bd240b6c5d34c86a129b "$w/kpimg"
IFS='|' read -r _ url sum <<<"$(grep "^$v|" kernels.txt)"
get "$url" "$sum" "$w/gki.zip"; unzip -oq "$w/gki.zip" "boot-$v.img" -d "$w"
python3 -I kcheck.py "$w/boot-$v.img" "$w/kptools" "$w/Image"
bash policy.sh > "$w/policy.conf"; checkpolicy -M -c 30 -U allow -o "$w/sepolicy" "$w/policy.conf" >/dev/null
for cpu in ${CPUS:-cortex-a76 max}; do   # max: có PAC, BTI, MTE như chip mới
  echo "### nhân $v, chip $cpu ###"
  CPU=$cpu T=${T:-600} bash run.sh "$w/Image" "$w/kptools" "$w/kpimg" "$kpm" "$w/sepolicy" 2>&1 | tr -d '\r' | tee "$w/log-$cpu.txt" | grep -aE '^\[|^==|^nhan|QEMU' || true
  grep -qa ' đạt, 0 trượt ==' "$w/log-$cpu.txt" || { echo "::error::RootGuardK trượt trên nhân $v ($cpu)"; tail -n 60 "$w/log-$cpu.txt"; exit 1; }
done
