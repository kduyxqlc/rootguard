#!/system/bin/sh
MODDIR=${0%/*}
. "$MODDIR/common.sh"
echo "== Clean Root Traces v2.0 =="
if nm=$(find_nm); then
  echo "-- Áp lại luật ẩn NoMount:"
  whiteout_rules add
  echo "-- Luật đang có:"
  "$nm" rule list 2>/dev/null | grep whiteout
else
  echo "Không thấy NoMount, dùng cách xóa:"
  out=$(clean_all); [ -n "$out" ] && echo "$out" || echo "Không có gì để xóa."
fi
# Phiên root bị bỏ quên (tab Termux đóng mà chưa exit) làm lộ /dev/pts của root
n=0
for pid in $(ps -A -o PID,USER,TTY,NAME 2>/dev/null | $AWK '$2=="root" && $3 ~ /^pts\// && ($4=="sh" || $4=="bash" || $4=="su") {print $1}'); do
  [ "$pid" = "$$" ] || [ "$pid" = "$PPID" ] && continue
  kill "$pid" 2>/dev/null && n=$((n + 1))
done
echo "-- Đã đóng $n phiên root bị bỏ quên (nếu bạn đang mở su trong Termux, phiên đó cũng bị đóng)."
