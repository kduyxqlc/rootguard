#!/system/bin/sh
# Không dọn định kỳ. Mỗi giây chỉ xem app nào đang ở màn hình trước:
#  1) app kích hoạt (ngân hàng, VNeID, Duck, app trong HMA) vừa lên màn hình -> xóa hết
#  2) app root (targets.txt) vừa rời màn hình -> xóa thư mục của chính nó
MODDIR=${0%/*}
. "$MODDIR/common.sh"
LOG="$MODDIR/watch.log"
PIDF="$MODDIR/watch.pid"
INTERVAL=${INTERVAL:-1}
if [ -f "$PIDF" ] && kill -0 "$(cat "$PIDF")" 2>/dev/null; then exit 0; fi
echo $$ > "$PIDF"
build_triggers > "$LOG" 2>&1
echo "$(date '+%H:%M:%S') bắt đầu theo dõi" >> "$LOG"
prev_trig=""; prev_root=""
while true; do
  if [ -f "$MODDIR/disable" ] || [ -f "$MODDIR/disable_watch" ]; then sleep 5; continue; fi
  fg=$(foreground_pkgs)
  trig=$(echo "$fg" | grep -xF -f "$STATE/triggers" | head -n1)
  if [ -n "$trig" ] && [ "$trig" != "$prev_trig" ]; then
    echo "$(date '+%H:%M:%S') mở $trig -> dọn" >> "$LOG"
    clean_all >> "$LOG" 2>&1
  fi
  prev_trig=$trig
  root=$(echo "$fg" | grep -xF -f "$STATE/targets")
  for p in $prev_root; do
    echo "$root" | grep -qxF "$p" || { echo "$(date '+%H:%M:%S') rời $p -> dọn" >> "$LOG"; clean_pkg "$p" >> "$LOG" 2>&1; }
  done
  prev_root=$root
  [ "$(wc -l < "$LOG")" -gt 300 ] && tail -n 100 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"
  sleep "$INTERVAL"
done
