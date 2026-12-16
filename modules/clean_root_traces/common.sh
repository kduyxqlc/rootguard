#!/system/bin/sh
MEDIA_ROOT=${MEDIA_ROOT:-/data/media}
DATA_ROOT=${DATA_ROOT:-/data/data}
STATE="$MODDIR/state"

read_list() {
  [ -f "$1" ] || return 0
  while IFS= read -r pkg || [ -n "$pkg" ]; do
    pkg=$(echo "$pkg" | tr -d ' \r\t')
    case "$pkg" in ''|\#*) continue ;; esac
    case "$pkg" in *[!A-Za-z0-9._]*|.*|*..*) continue ;; esac
    echo "$pkg"
  done < "$1"
}

# Tìm file cấu hình HMA trên máy (chứa "scope" và "useWhitelist")
find_hma_config() {
  [ -n "$HMA_CONFIG" ] && { echo "$HMA_CONFIG"; return; }
  [ -f "$MODDIR/hma_path" ] && { head -n1 "$MODDIR/hma_path"; return; }
  for f in /data/misc/*/config.json /data/system/*/config.json; do
    [ -f "$f" ] || continue
    grep -q '"useWhitelist"' "$f" 2>/dev/null && grep -q '"scope"' "$f" 2>/dev/null && { echo "$f"; return; }
  done
}

# Các app đã bật trong HMA = khóa của mục "scope"
hma_scope_apps() {
  f=$(find_hma_config)
  [ -n "$f" ] && [ -f "$f" ] || return 0
  tr -d ' \n\r\t' < "$f" | grep -o '"[A-Za-z0-9._]*":{"useWhitelist"' | cut -d'"' -f2
}

# Tạo state/triggers: triggers.txt + HMA, chỉ giữ app đang cài, bỏ chính các app root
build_triggers() {
  mkdir -p "$STATE"
  { read_list "$MODDIR/triggers.txt"; hma_scope_apps; } | sort -u > "$STATE/all_triggers"
  read_list "$MODDIR/targets.txt" | sort -u > "$STATE/targets"
  : > "$STATE/triggers"
  while IFS= read -r p; do
    grep -qxF "$p" "$STATE/targets" && continue
    [ -d "$DATA_ROOT/$p" ] && echo "$p" >> "$STATE/triggers"
  done < "$STATE/all_triggers"
  cat "$STATE/triggers" "$STATE/targets" | sort -u > "$STATE/watch"
  echo "HMA: $(find_hma_config || true)"
  echo "App kích hoạt đang cài: $(wc -l < "$STATE/triggers")"
}

PROC_ROOT=${PROC_ROOT:-/proc}
# awk: dùng của hệ thống, nếu không có thì của APatch/Magisk
if command -v awk >/dev/null 2>&1; then AWK=awk
else for b in /data/adb/ap/bin/busybox /data/adb/ksu/bin/busybox /data/adb/magisk/busybox; do
  [ -x "$b" ] && { AWK="$b awk"; break; }; done; fi
# Gói đang ở MÀN HÌNH TRƯỚC (oom_score_adj = 0), chỉ xét các gói trong state/watch.
# Một lần gọi ps + awk, sau đó chỉ đọc oom_score_adj của vài tiến trình khớp.
foreground_pkgs() {
  ps -A -o PID,NAME 2>/dev/null \
  | $AWK 'NR==FNR{w[$1]=1;next} $1~/^[0-9]+$/{n=$2; sub(/:.*/,"",n); if(n in w) print $1, n}' "$STATE/watch" - \
  | while read -r pid pkg; do
      [ "$(cat "$PROC_ROOT/$pid/oom_score_adj" 2>/dev/null)" = 0 ] && echo "$pkg"
    done | sort -u
}

# Xóa dấu vết của một gói
clean_pkg() {
  for user in "$MEDIA_ROOT"/*; do
    for sub in data obb; do
      dir="$user/Android/$sub/$1"
      [ -d "$dir" ] && rm -rf "$dir" && echo "$(date '+%H:%M:%S') đã xóa $dir"
    done
  done
}

clean_all() {
  for pkg in $(read_list "$MODDIR/targets.txt"); do clean_pkg "$pkg"; done
}

# ---------- NoMount whiteout (v2.0) ----------
UID_FROM=10000
UID_TO=99999

find_nm() {
  for nm in /data/adb/modules/nomount/bin/nm /data/adb/ap/bin/nm /data/adb/ksu/bin/nm; do
    [ -x "$nm" ] && "$nm" version >/dev/null 2>&1 && { echo "$nm"; return 0; }
  done
  return 1
}

# UID lấy từ /data/system/packages.list (đọc được ngay cả khi máy chưa mở khoá lần đầu);
# /data/data/<gói> nằm trong vùng mã hoá theo người dùng, chưa mở khoá thì không stat được.
pkg_uid() {
  u=$(grep -m1 "^$1 " /data/system/packages.list 2>/dev/null | cut -d' ' -f2)
  [ -n "$u" ] || u=$(stat -c %u "$DATA_ROOT/$1" 2>/dev/null)
  echo "$u"
}

# Ẩn Android/data|obb/<gói> với mọi app (UID 10000-99999) trừ chính gói đó.
# $1 = add | del
whiteout_rules() {
  nm=$(find_nm) || { echo "Không thấy NoMount"; return 1; }
  fail=0
  for pkg in $(read_list "$MODDIR/targets.txt"); do
    uid=$(pkg_uid "$pkg")
    case "$uid" in ''|*[!0-9]*) echo "Bỏ qua $pkg (chưa cài)"; continue ;; esac
    for sub in data obb; do
      p="$MEDIA_ROOT/0/Android/$sub/$pkg"
      "$nm" rule del --uid-range "$UID_FROM-$UID_TO" --uid-excluded "$uid-$uid" "$p" >/dev/null 2>&1
      [ "$1" = del ] && continue
      if "$nm" rule add --whiteout --uid-range "$UID_FROM-$UID_TO" --uid-excluded "$uid-$uid" "$p" 2>&1; then
        echo "ẩn $p (trừ UID $uid)"
      else
        echo "LỖI khi ẩn $p"; fail=1
      fi
    done
  done
  return $fail
}
