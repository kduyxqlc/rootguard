#!/system/bin/sh
MODDIR=${0%/*}
. "$MODDIR/common.sh"
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 3; done
sleep 5
LOG="$MODDIR/last_boot.log"
# chờ người dùng mở khoá lần đầu (bộ nhớ trong mới giải mã), tối đa ~10 phút; packages.list vẫn đọc được trước đó
n=0; while [ "$(getprop sys.user.0.ce_available)" != true ] && [ $n -lt 200 ]; do sleep 3; n=$((n+1)); done
if whiteout_rules add > "$LOG" 2>&1; then
  echo "Chế độ: NoMount whiteout (không chạy nền)" >> "$LOG"
else
  echo "Chế độ: dự phòng, xóa thư mục khi app kích hoạt mở" >> "$LOG"
  clean_all >> "$LOG" 2>&1
  rm -f "$MODDIR/watch.pid"
  setsid sh "$MODDIR/watcher.sh" >/dev/null 2>&1 < /dev/null &
fi
