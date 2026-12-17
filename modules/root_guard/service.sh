#!/system/bin/sh
MODDIR=${0%/*}
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 5; done
sleep 30
R=/data/adb/root_guard
sh "$MODDIR/bin/rg" boot-ok
sh "$MODDIR/bin/rg" check > "$R/last_check.txt" 2>&1
head=$(head -n1 "$R/last_check.txt")
pend=$(ls "$R/pending" 2>/dev/null | grep -v '\.' | tr '\n' ' ')
case "$head" in *" 0 nguy hiểm"*) high=0;; *) high=1;; esac
desc="Lần kiểm tra cuối: $(date '+%d/%m %H:%M') - ${head#== Root Guard: }"
desc=${desc% ==}
# ghi đè tại chỗ (không dùng sed -i: nó tạo file tạm mà RootGuardK khoá trong thư mục Root Guard)
newprop=$(sed "s|^description=.*|description=$desc|" "$MODDIR/module.prop") && printf '%s\n' "$newprop" > "$MODDIR/module.prop"
if [ "$high" = 1 ] || [ -n "$pend" ]; then
  msg=$(grep -E "^\[(NGUY HIỂM|CHÚ Ý)\]" "$R/last_check.txt" | head -n 4)
  cmd notification post -S bigtext -t "Root Guard cảnh báo" root_guard "$msg" >/dev/null 2>&1 \
  || su 2000 -c "cmd notification post -S bigtext -t 'Root Guard canh bao' root_guard 'Mo APatch > Root Guard > Hanh dong de xem'" >/dev/null 2>&1
fi
# giữ lựa chọn tắt nhắc cập nhật (bản cập nhật mới mang lại dòng updateJson)
[ -f "$R/update_off" ] && grep -q '^updateJson=' "$MODDIR/module.prop" && { np=$(grep -v '^updateJson=' "$MODDIR/module.prop") && printf '%s\n' "$np" > "$MODDIR/module.prop"; }
# lệnh tắt rguard (APatch có thể dọn thư mục bin khi khởi động)
if [ -d /data/adb/ap/bin ]; then
  rm -f /data/adb/ap/bin/rguard
  printf '#!/system/bin/sh\nexec sh /data/adb/modules/root_guard/bin/rg "$@"\n' > /data/adb/ap/bin/rguard
  chmod 755 /data/adb/ap/bin/rguard
fi
# độ sáng: chờ lúc tắt máy để giữ đúng mức sáng (chỉ chờ, không kiểm tra liên tục)
nohup sh "$MODDIR/bin/rg" bl watch >/dev/null 2>&1 &
