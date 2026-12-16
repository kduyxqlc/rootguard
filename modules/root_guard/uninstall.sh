#!/system/bin/sh
rm -f /data/adb/post-fs-data.d/root_guard.sh /data/adb/ap/bin/rguard
# bật lại các module mà Root Guard đã tắt
for f in /data/adb/root_guard/pending/*.disabled_by_rg; do
  [ -f "$f" ] || continue; id=$(basename "$f" .disabled_by_rg); rm -f "/data/adb/modules/$id/disable"
done
rm -rf /data/adb/root_guard
