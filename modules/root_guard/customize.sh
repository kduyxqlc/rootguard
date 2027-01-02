#!/system/bin/sh
# Root Guard - màn hình cài đặt
VER=$(grep_prop version "$MODPATH/module.prop" 2>/dev/null); VER=${VER:-?}
OK=0; WARN=0
# ngôn ngữ: lựa chọn đã lưu (rguard lang), không có thì theo máy (vi* -> tiếng Việt, còn lại -> English)
RG_LANG=$(cat /data/adb/root_guard/lang 2>/dev/null)
case "$RG_LANG" in vi|en) ;; *) l_=$(getprop persist.sys.locale); [ -n "$l_" ] || l_=$(getprop ro.product.locale)
  case "$l_" in vi*) RG_LANG=vi;; *) RG_LANG=en;; esac;; esac
export RG_LANG
M() { if [ "$RG_LANG" = en ]; then printf '%s' "$2"; else printf '%s' "$1"; fi; }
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
ui_print "$(M "   khiên bảo vệ cho máy root (SukiSU Nova, APatch)" "   shield for rooted devices (SukiSU Nova, APatch)")"
ui_print " "

# ---------- 1. Môi trường ----------
ui_print "$(M "▌ Kiểm tra môi trường" "▌ Checking the environment")"
if [ -n "$APATCH" ]; then ok "APatch ${APATCH_VER:-?}"
elif [ -n "$KSU" ]; then
  if [ -d /data/adb/kpm ] || grep -q ' sukisu_kpm_bridge$' /proc/kallsyms 2>/dev/null; then warn "$(M "SukiSU ${KSU_VER:-?}: hỗ trợ thử nghiệm, cần RootGuardK 0.24.0 trở lên" "SukiSU ${KSU_VER:-?}: experimental support, needs RootGuardK 0.24.0 or newer")"
  else warn "$(M "KernelSU: chạy được phần module, nhưng nhân này không nạp được KPM RootGuardK" "KernelSU: the module part works, but this kernel cannot load the RootGuardK KPM")"; fi
else warn "$(M "Không phải SukiSU hay APatch: lớp bảo vệ trong nhân sẽ không có" "Not SukiSU or APatch: the in-kernel protection layer will be missing")"; fi
case "$ARCH" in arm64) ok "$(M "Kiến trúc arm64" "Architecture arm64")";; *) warn "$(M "Kiến trúc $ARCH: công cụ đi kèm chỉ dựng cho arm64" "Architecture $ARCH: bundled tools are built for arm64 only")";; esac
ok "$(M "Nhân $(uname -r | cut -d- -f1), Android $(getprop ro.build.version.release)" "Kernel $(uname -r | cut -d- -f1), Android $(getprop ro.build.version.release)")"
case "$(uname -r)" in 4.19.*) ;; *) [ -z "$APATCH" ] || warn "$(M "RootGuardK chưa được thử trên nhân này: Load thử trước, đừng Install ngay. Nhờ hỗ trợ: rguard device" "RootGuardK is untested on this kernel: Load it first, do not Install yet. Ask for support: rguard device")";; esac
bar 20

# ---------- 2. Quyền tệp ----------
ui_print "$(M "▌ Cài đặt tệp" "▌ Installing files")"
set_perm_recursive "$MODPATH" 0 0 0755 0644
for b in rg rgsplash rgsut rgpin; do [ -f "$MODPATH/bin/$b" ] && set_perm "$MODPATH/bin/$b" 0 0 0755; done
for s in service.sh action.sh uninstall.sh post-fs-data.sh emulated-soft-reboot.sh; do set_perm "$MODPATH/$s" 0 0 0755; done
ok "$(M "Lệnh rguard, rgpin, rgsut, rgsplash" "Commands rguard, rgpin, rgsut, rgsplash")"
# Bản phát hành công khai không kèm ảnh nền logo (ảnh riêng của từng máy): giữ ảnh của bản đang cài khi cập nhật
OB=/data/adb/modules/root_guard/bin/splash_base.bmp
if [ ! -f "$MODPATH/bin/splash_base.bmp" ] && [ -f "$OB" ] && [ ! -L "$OB" ] && cp "$OB" "$MODPATH/bin/splash_base.bmp" 2>/dev/null; then
  set_perm "$MODPATH/bin/splash_base.bmp" 0 0 0644; info "$(M "Giữ ảnh nền logo của bản đang cài" "Kept the boot logo background of the installed version")"
fi
if [ -f "$MODPATH/bin/splash_base.bmp" ] || [ -f /data/adb/root_guard/splash/base.bmp ]; then ok "$(M "Ảnh nền logo khởi động" "Boot logo background")"
else info "$(M "Logo khởi động hiện trạng thái (Red Magic 5G/5S): bật bằng lệnh rguard splash tao (beta)" "Status boot logo (Red Magic 5G/5S): enable with rguard splash tao (beta)")"; fi
bar 40

# ---------- 3. Chốt chặn chạy sớm ----------
ui_print "$(M "▌ Chốt chặn lúc khởi động" "▌ Boot-time hook")"
mkdir -p /data/adb/post-fs-data.d 2>/dev/null
HK=/data/adb/post-fs-data.d/root_guard.sh; HN="$TMPDIR/rg_hook.sh"
cat > "$HN" <<'H'
#!/system/bin/sh
# Root Guard: chốt chặn chạy sớm. Không tự xóa; gỡ module Root Guard sẽ dọn file này.
for RG in /data/adb/modules_update/root_guard/bin/rg /data/adb/modules/root_guard/bin/rg; do
  [ -f "$RG" ] && exec sh "$RG" boot-guard hook
done
exit 0
H
# giống hệt bản đang có thì không ghi lại: RootGuardK 0.21 giữ chỗ này khoá cả khi mở maint
if cmp -s "$HN" "$HK" 2>/dev/null || [ "$(cat "$HN")" = "$(cat "$HK" 2>/dev/null)" ] || cat "$HN" > "$HK" 2>/dev/null; then
  chmod 755 "$HK" 2>/dev/null; ok "$(M "Chốt chặn post-fs-data.d" "post-fs-data.d hook")"
else
  warn "$(M "Không ghi được post-fs-data.d (đang khoá?) - Control > maint het rồi cài lại" "Cannot write post-fs-data.d (locked?) - Control > maint het, then reinstall")"
fi
RB=/data/adb/ap/bin; KD=/data/adb/ap/kpm/RootGuardK; KG=$KD
[ -n "$KSU" ] && [ -z "$APATCH" ] && { RB=/data/adb/ksu/bin; KD=/data/adb/kpm/RootGuardK; KG=/data/adb/kpm; }
if [ -d "$RB" ]; then
  rm -f "$RB/rguard" 2>/dev/null
  if printf '#!/system/bin/sh\nexec sh /data/adb/modules/root_guard/bin/rg "$@"\n' > "$RB/rguard" 2>/dev/null; then
    chmod 755 "$RB/rguard"; ok "$(M "Lệnh tắt rguard" "Shortcut command rguard")"
  else warn "$(M "Chưa tạo được lệnh tắt rguard (sẽ thử lại khi khởi động)" "Could not create the rguard shortcut yet (will retry at boot)")"; fi
fi
bar 60

# ---------- 4. Lớp bảo vệ trong nhân ----------
ui_print "$(M "▌ RootGuardK (lớp trong nhân)" "▌ RootGuardK (in-kernel layer)")"
if [ -f "$KD/RootGuardK.kpm" ] || ls "$KG"/*oot?uardK*.kpm >/dev/null 2>&1; then
  [ -f "$KD/disable" ] && warn "$(M "Đã cài nhưng đang bị cất (rguard kpm restore)" "Installed but parked (rguard kpm restore)")" || ok "$(M "Đã cài, tự nạp mỗi lần khởi động" "Installed, auto-loads every boot")"
  if grep -q '^pin2=' "$KD/sugate" 2>/dev/null; then ok "$(M "Cổng root PIN: PBKDF2" "PIN root gate: PBKDF2")"
  elif grep -q '^pin=' "$KD/sugate" 2>/dev/null; then warn "$(M "Cổng root PIN kiểu cũ - nên chạy lại: rguard sugate setup" "Old-format PIN root gate - please re-run: rguard sugate setup")"
  else info "$(M "Cổng root PIN chưa bật (tuỳ chọn): rguard sugate setup" "PIN root gate not enabled (optional): rguard sugate setup")"; fi
else
  info "$(M "Chưa cài RootGuardK.kpm - module vẫn chạy, nhưng thiếu lớp chặn trong nhân" "RootGuardK.kpm not installed - the module still works, but without the in-kernel blocking layer")"
fi
bar 70

# ---------- 5. Chế độ mở cổng root ----------
ui_print "$(M "▌ Cách mở cổng root (Termux / adb shell)" "▌ How to open the root gate (Termux / adb shell)")"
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
if grep -qE '^(pin2?|totp)=' "$KD/sugate" 2>/dev/null; then
  case "$CURM" in pin+totp|totp) ok "$(M "Đang dùng: Bảo mật cao (PIN + mã dùng một lần) - giữ nguyên" "In use: High security (PIN + one-time code) - kept")";;
    *) ok "$(M "Đang dùng: Đơn giản (PIN) - giữ nguyên" "In use: Simple (PIN) - kept")";; esac
  info "$(M "Đổi chế độ: rguard sugate mode (trong Terminal của app)" "Change mode: rguard sugate mode (in the app Terminal)")"
else
  ui_print "$(M "    Âm lượng +  =  ĐƠN GIẢN (khuyên dùng)" "    Volume +  =  SIMPLE (recommended)")"
  ui_print "$(M "                   chỉ cần PIN, nhập trong app Root Guard" "                   PIN only, entered in the Root Guard app")"
  ui_print "$(M "    Âm lượng -  =  BẢO MẬT CAO" "    Volume -  =  HIGH SECURITY")"
  ui_print "$(M "                   PIN + mã 6 số từ app xác thực," "                   PIN + 6-digit authenticator code,")"
  ui_print "$(M "                   an toàn cả khi bị quay màn hình" "                   safe even if the screen is recorded")"
  ui_print "$(M "    (không bấm gì trong 15 giây = Đơn giản)" "    (no key within 15 seconds = Simple)")"
  vol_key; k=$?
  if [ $k = 1 ]; then echo strong > /data/adb/root_guard/mode_pref; ok "$(M "Đã chọn: BẢO MẬT CAO" "Chosen: HIGH SECURITY")"
  else echo simple > /data/adb/root_guard/mode_pref; ok "$(M "Đã chọn: ĐƠN GIẢN" "Chosen: SIMPLE")"; fi
  info "$(M "Đặt PIN sau khi khởi động lại: app Root Guard > Cài đặt > Thiết lập cổng root" "Set the PIN after reboot: Root Guard app > Settings > Set up root gate")"
fi

bar 85

# thông báo: chỉ báo lại từ đầu khi nâng cấp từ bản trước v2.13 (bản cũ gửi mà ROM bỏ mất)
ovc=$(sed -n 's/^versionCode=//p' /data/adb/modules/root_guard/module.prop 2>/dev/null)
case "$ovc" in *[!0-9]*) ovc=;; esac   # "số" lạ: mksh sẽ chạy lệnh giấu bên trong
[ -n "$ovc" ] && [ "$ovc" -lt 27 ] 2>/dev/null && rm -f /data/adb/root_guard/notified 2>/dev/null

# ---------- 6. Mốc ban đầu ----------
ui_print "$(M "▌ Ghi mốc và duyệt module hiện có" "▌ Recording baseline and approving existing modules")"
if [ -f /data/adb/root_guard/baseline/parts ]; then
  RG_MOD="$MODPATH" sh "$MODPATH/bin/rg" fp-chuyen < /dev/null > /dev/null 2>&1
  # Cập nhật: giữ mốc cũ để không vô tình "tẩy trắng" thay đổi lạ (chống ghi mốc nhầm)
  ok "$(M "Giữ mốc cũ. Sau khi khởi động: rguard check, rồi rguard baseline nếu mọi thay đổi là của bạn" "Keeping the old baseline. After boot: rguard check, then rguard baseline if every change was yours")"
else
  RG_MOD="$MODPATH" sh "$MODPATH/bin/rg" baseline 2>&1 < /dev/null | while read -r l; do ui_print "    $l"; done
  ok "$(M "Đã ghi mốc phân vùng, KPM, script ẩn" "Recorded baseline of partitions, KPM, hidden scripts")"
fi
bar 100

# ---------- Tóm tắt ----------
TIPS="$(M "Trước khi cập nhật app quản lý root hoặc cài KPM: mở bảo trì (maint), xong thì seal.
Máy treo khi khởi động: giữ nguồn tới khi màn hình sáng, THẢ RA, rồi mới bấm-thả giảm âm lượng nhiều lần (không giữ cùng nút nguồn - đó là fastboot).
Quét module lạ TRƯỚC khi cài: rguard scan <file.zip>.
Kiểm tra mọi app có root cùng lúc: rguard test su.
Quên PIN cổng root: Control > unlock > maint > rguard sugate off.
Xem RootGuardK đã chặn gì: rguard kpm log.
Bật mã dùng một lần (an toàn khi quay màn hình): rguard sugate totp." "Before updating the root manager or installing a KPM: open maintenance (maint), then seal when done.
Boot loop: hold power until the screen lights up, RELEASE it, then press-release volume down repeatedly (do not hold with power - that is fastboot).
Scan unknown modules BEFORE installing: rguard scan <file.zip>.
Test every app with root at once: rguard test su.
Forgot the root gate PIN: Control > unlock > maint > rguard sugate off.
See what RootGuardK blocked: rguard kpm log.
Enable one-time codes (safe against screen recording): rguard sugate totp.")"
n=$(echo "$TIPS" | wc -l); pick=$(( $(date +%s) % n + 1 ))
ui_print " "
ui_print "  ┌──────────────────────────────────┐"
ui_print "$(M "     Xong: $OK mục đạt, $WARN mục cần chú ý" "     Done: $OK items OK, $WARN items need attention")"
ui_print "  └──────────────────────────────────┘"
ui_print "$(M "  Tiếp theo:" "  Next:")"
ui_print "$(M "   1. Khởi động lại máy" "   1. Reboot the device")"
ui_print "$(M "   2. Mở app Root Guard (hoặc Termux: rguard check)" "   2. Open the Root Guard app (or Termux: rguard check)")"
ui_print "$(M "   3. Không có app: chạm thẻ Root Guard để mở trang cứu hộ" "   3. Without the app: tap the Root Guard card for the rescue page")"
ui_print " "
ui_print "$(M "  Mẹo: $(echo "$TIPS" | sed -n "${pick}p")" "  Tip: $(echo "$TIPS" | sed -n "${pick}p")")"
ui_print " "
ui_print "  github.com/kduyxqlc/rootguard"
ui_print " "
