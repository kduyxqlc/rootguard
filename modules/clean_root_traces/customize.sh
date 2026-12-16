#!/system/bin/sh
ui_print "- Clean Root Traces v2.0"
OLD=/data/adb/modules/clean_root_traces
merge() { # $1 file cũ, $2 file mới
  [ -f "$1" ] && cat "$1" "$2" | awk '!seen[$0]++' > "$2.new" && mv "$2.new" "$2"
}
merge "$OLD/targets.txt" "$MODPATH/targets.txt"
merge "$OLD/triggers.txt" "$MODPATH/triggers.txt"
merge "$OLD/detectors.txt" "$MODPATH/triggers.txt"
[ -f "$OLD/hma_path" ] && cp "$OLD/hma_path" "$MODPATH/hma_path"
ui_print "- App root cần xóa dấu vết: $OLD/targets.txt"
ui_print "- App kích hoạt thêm:       $OLD/triggers.txt (+ tự đọc HMA)"
ui_print "- Nhật ký:                  $OLD/watch.log"
set_perm_recursive "$MODPATH" 0 0 0755 0644
for s in action.sh service.sh watcher.sh uninstall.sh; do set_perm "$MODPATH/$s" 0 0 0755; done
