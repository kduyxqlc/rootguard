#!/system/bin/sh
MODDIR=${0%/*}
# mốc thời gian khởi động (rguard selftest in ra): $R/boot_timing
sh "$MODDIR/bin/rg" bt-mark svc_start
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 5; done
sh "$MODDIR/bin/rg" bt-mark svc_ready
# mọi việc từ đây (soát máy, chờ sự kiện) chỉ dùng nhân nhỏ, nhường ổ đĩa: không tranh với app bạn đang mở. Xem nhe() trong bin/rg
for c in /dev/cpuset/system-background/tasks /dev/cpuset/background/tasks; do [ -w "$c" ] && ( echo $$ > "$c" ) 2>/dev/null && break; done
ionice -c 3 -p $$ >/dev/null 2>&1
# tường lửa theo app: nạp danh sách chặn một lần (không chạy nền)
sh "$MODDIR/bin/rg" fw restore >/dev/null 2>&1
R=/data/adb/root_guard
sleep 30
sh "$MODDIR/bin/rg" boot-ok
sh "$MODDIR/bin/rg" alerts move
# app có trạng thái cổng ngay, không đợi lượt soát
sh "$MODDIR/bin/rg" app sync >/dev/null 2>&1
# báo ngay app mới được cấp root: chỉ chờ sự kiện (inotifyd + dmesg -w), tắt: rguard suwatch off
[ -f "$R/suwatch_off" ] || nohup sh "$MODDIR/bin/rg" suwatch run >/dev/null 2>&1 &
# báo ngay khi app bật camera/micro: chờ dòng log (không hỏi vòng); chế độ off -> không chạy
[ "$(cat "$R/cammic_mode" 2>/dev/null || echo off)" = off ] || nohup sh "$MODDIR/bin/rg" privacy run >/dev/null 2>&1 &
# tự quét app mới cài (chỉ khi đã tải bộ quét; chờ sự kiện)
{ [ -x "$R/av/yara" ] || [ -d "$R/av/base" ]; } && [ ! -f "$R/av/watch_off" ] && nohup sh "$MODDIR/bin/rg" av watch run >/dev/null 2>&1 &
# kiểm tra lại khi tắt màn hình (nếu người dùng bật: rguard watch on)
[ -f "$R/watch_on" ] && nohup sh "$MODDIR/bin/rg" watch run >/dev/null 2>&1 &
# giữ lựa chọn tắt nhắc cập nhật (bản cập nhật mới mang lại dòng updateJson)
[ -f "$R/update_off" ] && grep -q '^updateJson=' "$MODDIR/module.prop" && { np=$(grep -v '^updateJson=' "$MODDIR/module.prop") && printf '%s\n' "$np" > "$MODDIR/module.prop"; }
# lệnh tắt rguard (APatch có thể dọn thư mục bin khi khởi động)
RB=/data/adb/ap/bin; [ "$KSU" = true ] && [ "$APATCH" != true ] && RB=/data/adb/ksu/bin
if [ -d "$RB" ]; then
  rm -f "$RB/rguard"
  printf '#!/system/bin/sh\nexec sh /data/adb/modules/root_guard/bin/rg "$@"\n' > "$RB/rguard"
  chmod 755 "$RB/rguard"
fi
# độ sáng: chờ lúc tắt máy để giữ đúng mức sáng (tắt mặc định: phải nghe nhật ký; bật: rguard bl on)
[ -f "$R/bl_on" ] && nohup sh "$MODDIR/bin/rg" bl watch >/dev/null 2>&1 &
# soát máy: chờ tới khi bạn tắt màn hình, lâu nhất 10 phút (giữ máy thức để không ngủ giữa chừng)
if [ ! -f "$R/boot_check_off" ]; then echo "rg_boot 780000000000" > /sys/power/wake_lock 2>/dev/null; sh "$MODDIR/bin/rg" cho-toi 600; fi
sh "$MODDIR/bin/rg" bt-mark svc_check_start
# tắt được nếu máy yếu/giật lúc khởi động: rguard passive off boot (app: Cài đặt › Rà soát tự động)
[ -f "$R/boot_check_off" ] || sh "$MODDIR/bin/rg" check > "$R/last_check.txt" 2>&1
sh "$MODDIR/bin/rg" bt-mark svc_check_end
echo rg_boot > /sys/power/wake_unlock 2>/dev/null
head=$(head -n1 "$R/last_check.txt")
pend=$(ls "$R/pending" 2>/dev/null | grep -vE '\.(report|disabled_by_rg)$' | tr '\n' ' ')
# dòng đầu: "== Root Guard: <số nguy hiểm> ..., <số chú ý> ... ==" (vi hoặc en)
case "$head" in *"Root Guard: 0 "*) high=0;; *) high=1;; esac
if [ "$(sh "$MODDIR/bin/rg" lang get)" = en ]; then dl="Last check"; else dl="Lần kiểm tra cuối"; fi
desc="$dl: $(date '+%d/%m %H:%M') - ${head#== Root Guard: }"
desc=${desc% ==}
# ghi đè tại chỗ (không dùng sed -i: nó tạo file tạm mà RootGuardK khoá trong thư mục Root Guard)
newprop=$(sed "s|^description=.*|description=$desc|" "$MODDIR/module.prop") && printf '%s\n' "$newprop" > "$MODDIR/module.prop"
# thông báo mọi cảnh báo MỚI so với lần báo trước (kể cả mức CHÚ Ý)
sh "$MODDIR/bin/rg" notify
# gửi trạng thái cho app Root Guard một lần (app cài lại/xoá dữ liệu thì có trạng thái sau lần khởi động này)
sh "$MODDIR/bin/rg" app sync >/dev/null 2>&1
sh "$MODDIR/bin/rg" bt-mark svc_done
