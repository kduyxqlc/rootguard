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
if [ -f "$MODPATH/bin/splash_base.bmp" ] || [ -f /data/adb/root_guard/splash/base.bmp ]; then ok "Ảnh nền logo khởi động"
else info "Logo khởi động hiện trạng thái (Red Magic 5G/5S): bật bằng lệnh rguard splash tao (beta)"; fi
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
bar 70

# ---------- 5. Chế độ mở cổng root ----------
ui_print "▌ Cách mở cổng root (Termux / adb shell)"
vol_key() { # 0 = âm lượng +, 1 = âm lượng -, 2 = hết giờ
  end=$(( $(date +%s) + 15 )); ev="$TMPDIR/rg_ev"
  while [ "$(date +%s)" -lt "$end" ]; do
    timeout 1 getevent -lqc 1 > "$ev" 2>/dev/null
    grep -q 'KEY_VOLUMEUP *DOWN' "$ev" 2>/dev/null && return 0
    grep -q 'KEY_VOLUMEDOWN *DOWN' "$ev" 2>/dev/null && return 1
  done
  return 2
}
mkdir -p /data/adb/root_guard 2>/dev/null
CURM=$(sed -n 's/^mode=//p' "$KD/sugate" 2>/dev/null)
if [ -f "$KD/sugate" ]; then
  case "$CURM" in pin+totp|totp) ok "Đang dùng: Bảo mật cao (PIN + mã dùng một lần) - giữ nguyên";;
    *) ok "Đang dùng: Đơn giản (PIN) - giữ nguyên";; esac
  info "Đổi chế độ: chạm thẻ Root Guard > WebUI > Cài đặt"
else
  ui_print "    Âm lượng +  =  ĐƠN GIẢN (khuyên dùng)"
  ui_print "                   chỉ cần PIN, nhập trên WebUI"
  ui_print "    Âm lượng -  =  BẢO MẬT CAO"
  ui_print "                   PIN + mã 6 số từ app Aegis,"
  ui_print "                   an toàn cả khi bị quay màn hình"
  ui_print "    (không bấm gì trong 15 giây = Đơn giản)"
  vol_key; k=$?
  if [ $k = 1 ]; then echo strong > /data/adb/root_guard/mode_pref; ok "Đã chọn: BẢO MẬT CAO"
  else echo simple > /data/adb/root_guard/mode_pref; ok "Đã chọn: ĐƠN GIẢN"; fi
  info "Đặt PIN sau khi khởi động lại: chạm thẻ Root Guard > Cài đặt"
fi

bar 85

# thông báo: chỉ báo lại từ đầu khi nâng cấp từ bản trước v2.13 (bản cũ gửi mà ROM bỏ mất)
ovc=$(sed -n 's/^versionCode=//p' /data/adb/modules/root_guard/module.prop 2>/dev/null)
[ -n "$ovc" ] && [ "$ovc" -lt 27 ] 2>/dev/null && rm -f /data/adb/root_guard/notified 2>/dev/null

# ---------- 6. Mốc ban đầu ----------
ui_print "▌ Ghi mốc và duyệt module hiện có"
if [ -f /data/adb/root_guard/baseline/parts ]; then
  # Cập nhật: giữ mốc cũ để không vô tình "tẩy trắng" thay đổi lạ (chống ghi mốc nhầm)
  ok "Giữ mốc cũ. Sau khi khởi động: rguard check, rồi rguard baseline nếu mọi thay đổi là của bạn"
else
  RG_MOD="$MODPATH" sh "$MODPATH/bin/rg" baseline 2>&1 < /dev/null | while read -r l; do ui_print "    $l"; done
  ok "Đã ghi mốc phân vùng, KPM, script ẩn"
fi
bar 100

# ---------- Tóm tắt ----------
TIPS="Trước khi cập nhật APatch hoặc cài KPM: Control > maint, xong thì seal.
Máy treo khi khởi động: giữ nguồn tới khi màn hình sáng, THẢ RA, rồi mới bấm-thả giảm âm lượng nhiều lần (không giữ cùng nút nguồn - đó là fastboot).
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
