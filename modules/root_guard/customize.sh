#!/system/bin/sh
ui_print "- Root Guard v2.5"
set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm "$MODPATH/bin/rg" 0 0 0755
set_perm "$MODPATH/bin/rgsplash" 0 0 0755
set_perm "$MODPATH/bin/rgsut" 0 0 0755
set_perm "$MODPATH/bin/rgpin" 0 0 0755
for s in service.sh action.sh uninstall.sh post-fs-data.sh; do set_perm "$MODPATH/$s" 0 0 0755; done
# Móc chạy sớm lúc khởi động, trước script của các module
mkdir -p /data/adb/post-fs-data.d
cat > /data/adb/post-fs-data.d/root_guard.sh <<'H'
#!/system/bin/sh
# Root Guard: chốt chặn chạy sớm. Không tự xóa; gỡ module Root Guard sẽ dọn file này.
for RG in /data/adb/modules_update/root_guard/bin/rg /data/adb/modules/root_guard/bin/rg; do
  [ -f "$RG" ] && exec sh "$RG" boot-guard hook
done
exit 0
H
chmod 755 /data/adb/post-fs-data.d/root_guard.sh
[ -d /data/adb/ap/bin ] && { rm -f /data/adb/ap/bin/rguard; printf '#!/system/bin/sh\nexec sh /data/adb/modules/root_guard/bin/rg "$@"\n' > /data/adb/ap/bin/rguard; chmod 755 /data/adb/ap/bin/rguard; }
ui_print "- Ghi mốc ban đầu và duyệt các module hiện có..."
RG_MOD="$MODPATH" sh "$MODPATH/bin/rg" baseline | while read -r l; do ui_print "  $l"; done
ui_print "- Xong. Bấm 'Hành động' để kiểm tra, hoặc trong Termux (dấu #): rguard help"
