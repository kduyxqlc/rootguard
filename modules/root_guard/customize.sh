#!/system/bin/sh
# Root Guard - màn hình cài đặt
VER=$(grep_prop version "$MODPATH/module.prop" 2>/dev/null); VER=${VER:-v2.5}
OK=0; WARN=0
ok()   { ui_print "  [ OK ] $1"; OK=$((OK + 1)); }
warn() { ui_print "  [ !! ] $1"; WARN=$((WARN + 1)); }
info() { ui_print "  [ -- ] $1"; }
bar()  { # $1 = phần trăm
  n=$(($1 / 5)); s=""; i=0
  while [ $i -lt 20 ]; do [ $i -lt $n ] && s="${s}█" || s="${s}░"; i=$((i + 1)); done
  ui_print "  $s $1%"
}

ui_print " "
ui_print "       ▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄"
ui_print "       █▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀█"
ui_print "       █       ▄███▄       █"
ui_print "       █       █████       █"
ui_print "       █        ███        █"
ui_print "       ▀▄    o──┘│└──o    ▄▀"
ui_print "        ▀▄       o       ▄▀"
ui_print "          ▀▄           ▄▀"
ui_print "            ▀▄▄     ▄▄▀"
ui_print "               ▀▀▀▀▀"
ui_print " "
ui_print "     R O O T   G U A R D  $VER"
ui_print "   khiên bảo vệ cho máy root APatch"
ui_print " "

# ---------- 1. Môi trường ----------
ui_print "▌ Kiểm tra môi trường"
if [ -n "$APATCH" ]; then ok "APatch ${APATCH_VER:-?}"
elif [ -n "$KSU" ]; then warn "KernelSU: chạy được phần module, nhưng KPM RootGuardK chỉ dành cho APatch"
else warn "Không phải APatch: lớp bảo vệ trong nhân sẽ không có"; fi
case "$ARCH" in arm64) ok "Kiến trúc arm64";; *) warn "Kiến trúc $ARCH: công cụ đi kèm chỉ dựng cho arm64";; esac
ok "Nhân $(uname -r | cut -d- -f1), Android $(getprop ro.build.version.release)"
bar 20

# ---------- 2. Quyền tệp ----------
ui_print "▌ Cài đặt tệp"
set_perm_recursive "$MODPATH" 0 0 0755 0644
for b in rg rgsplash rgsut rgpin; do [ -f "$MODPATH/bin/$b" ] && set_perm "$MODPATH/bin/$b" 0 0 0755; done
for s in service.sh action.sh uninstall.sh post-fs-data.sh; do set_perm "$MODPATH/$s" 0 0 0755; done
ok "Lệnh rguard, rgpin, rgsut, rgsplash"
[ -f "$MODPATH/bin/splash_base.bmp" ] && ok "Ảnh nền logo khởi động" \
  || info "Không có splash_base.bmp: tính năng logo khởi động tạm tắt (xem README)"
bar 40

# ---------- 3. Chốt chặn chạy sớm ----------
ui_print "▌ Chốt chặn lúc khởi động"
mkdir -p /data/adb/post-fs-data.d 2>/dev/null
if ( cat > /data/adb/post-fs-data.d/root_guard.sh <<'H'
#!/system/bin/sh
# Root Guard: chốt chặn chạy sớm. Không tự xóa; gỡ module Root Guard sẽ dọn file này.
for RG in /data/adb/modules_update/root_guard/bin/rg /data/adb/modules/root_guard/bin/rg; do
  [ -f "$RG" ] && exec sh "$RG" boot-guard hook
done
exit 0
H
) 2>/dev/null; then
  chmod 755 /data/adb/post-fs-data.d/root_guard.sh; ok "Chốt chặn post-fs-data.d"
else
  warn "Không ghi được post-fs-data.d (đang khoá?) - mở bảo trì: Control > maint rồi cài lại"
fi
if [ -d /data/adb/ap/bin ]; then
  rm -f /data/adb/ap/bin/rguard 2>/dev/null
  if printf '#!/system/bin/sh\nexec sh /data/adb/modules/root_guard/bin/rg "$@"\n' > /data/adb/ap/bin/rguard 2>/dev/null; then
    chmod 755 /data/adb/ap/bin/rguard; ok "Lệnh tắt rguard"
  else warn "Chưa tạo được lệnh tắt rguard (sẽ thử lại khi khởi động)"; fi
fi
bar 60

# ---------- 4. Lớp bảo vệ trong nhân ----------
ui_print "▌ RootGuardK (lớp trong nhân)"
KD=/data/adb/ap/kpm/RootGuardK
if [ -f "$KD/RootGuardK.kpm" ] || ls "$KD"/*.kpm >/dev/null 2>&1; then
  [ -f "$KD/disable" ] && warn "Đã cài nhưng đang bị cất (rguard kpm restore)" || ok "Đã cài, tự nạp mỗi lần khởi động"
  if grep -q '^pin2=' "$KD/sugate" 2>/dev/null; then ok "Cổng root PIN: PBKDF2"
  elif grep -q '^pin=' "$KD/sugate" 2>/dev/null; then warn "Cổng root PIN kiểu cũ - nên chạy lại: rguard sugate setup"
  else info "Cổng root PIN chưa bật (tuỳ chọn): rguard sugate setup"; fi
else
  info "Chưa cài RootGuardK.kpm - module vẫn chạy, nhưng thiếu lớp chặn trong nhân"
fi
NM=""; for n in /data/adb/modules/nomount /data/adb/ap/kpm/NoMount /data/adb/ap/kpm/nomount; do [ -e "$n" ] && NM=1; done
[ -n "$NM" ] && ok "Có NoMount (Clean Root Traces dùng được)" || info "Không thấy NoMount (chỉ cần cho Clean Root Traces)"
bar 80

# ---------- 5. Mốc ban đầu ----------
ui_print "▌ Ghi mốc và duyệt module hiện có"
RG_MOD="$MODPATH" sh "$MODPATH/bin/rg" baseline 2>&1 | while read -r l; do ui_print "    $l"; done
ok "Đã ghi mốc phân vùng, KPM, script ẩn"
bar 100

# ---------- Tóm tắt ----------
TIPS="Trước khi cập nhật APatch hoặc cài KPM: Control > maint, xong thì seal.
Máy khởi động lỗi liên tục: bấm giảm âm lượng 3 lần khi logo vừa hiện.
Quét module lạ TRƯỚC khi cài: rguard scan <file.zip>.
Kiểm tra mọi app có root cùng lúc: rguard test su.
Quên PIN cổng root: Control > unlock > maint > rguard sugate off.
Xem RootGuardK đã chặn gì: rguard kpm log.
Bật mã dùng một lần (an toàn khi quay màn hình): rguard sugate totp."
n=$(echo "$TIPS" | wc -l); pick=$(( $(date +%s) % n + 1 ))
ui_print " "
ui_print "  ┌──────────────────────────────────┐"
ui_print "     Xong: $OK mục đạt, $WARN mục cần chú ý"
ui_print "  └──────────────────────────────────┘"
ui_print "  Tiếp theo:"
ui_print "   1. Khởi động lại máy"
ui_print "   2. Termux: rguard check"
ui_print "   3. Chạm vào thẻ Root Guard: mở WebUI (cổng root)"
ui_print " "
ui_print "  Mẹo: $(echo "$TIPS" | sed -n "${pick}p")"
ui_print " "
ui_print "  github.com/kduyxqlc/rootguard"
ui_print " "
