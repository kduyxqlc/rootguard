#!/system/bin/sh
rm -f /data/adb/post-fs-data.d/root_guard.sh /data/adb/ap/bin/rguard /data/adb/ksu/bin/rguard
# bật lại các module mà Root Guard đã tắt
for f in /data/adb/root_guard/pending/*.disabled_by_rg; do
  [ -f "$f" ] || continue; id=$(basename "$f" .disabled_by_rg); rm -f "/data/adb/modules/$id/disable"
done
# guard.log có cờ chỉ-ghi-thêm: gỡ cờ trước (chạy lúc khởi động, trước khi RootGuardK khoá)
for b in /data/adb/ap/bin/busybox ""; do $b chattr -a /data/adb/root_guard/guard.log /data/adb/root_guard/guard.log.1 2>/dev/null && break; done
# gỡ tường lửa theo app (chuỗi RG_FW)
for ipt in /system/bin/iptables /system/bin/ip6tables; do
  [ -x "$ipt" ] || continue
  i=0; while $ipt -w -D OUTPUT -j RG_FW 2>/dev/null && [ $i -lt 20 ]; do i=$((i+1)); done
  $ipt -w -F RG_FW 2>/dev/null; $ipt -w -X RG_FW 2>/dev/null
done
rm -rf /data/adb/root_guard
