#!/bin/bash
# Chạy app trên máy Android ảo (GitHub Actions, có KVM) và thử như người dùng: bấm, đọc màn hình, chụp ảnh.
# Dùng: run.sh <app.apk> <api> <thư mục kết quả>. Cần ANDROID_HOME.
set -eu
apk=$(readlink -f "$1"); api=$2; mkdir -p "$3"; out=$(readlink -f "$3"); here=$(dirname "$(readlink -f "$0")")
SM=$(ls "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager | tail -n 1); AM=${SM%sdkmanager}avdmanager
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
kind=google_apis; [ "$api" != 27 ] || kind=default   # Android 8.1: Google chỉ có bản google_apis 32-bit
img="system-images;android-$api;$kind;x86_64"
{ yes || true; } | "$SM" --install platform-tools emulator "$img" > "$out/sdk.log" 2>&1 || { tail -n 20 "$out/sdk.log"; exit 1; }
export ANDROID_AVD_HOME="${RUNNER_TEMP:-/tmp}/avd"; mkdir -p "$ANDROID_AVD_HOME"
# Android 11: uiautomator cắt phần dưới màn hình trên mẫu có khoét lỗ (thanh nút thành vị trí rỗng) -> dùng mẫu không khoét
dev=pixel_5; [ "${api%%.*}" -gt 30 ] || dev=pixel_2
echo no | "$AM" create avd -f -n rg -k "$img" -d "$dev" >> "$out/sdk.log" 2>&1

# CA riêng chỉ sống trong lượt thử này; đưa vào kho hệ thống của máy ảo (app không tin CA người dùng)
w=$(mktemp -d)
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=RG Test CA" -keyout "$w/ca.key" -out "$w/ca.pem" 2>/dev/null
openssl req -newkey rsa:2048 -nodes -subj "/CN=rg-test.example" -keyout "$w/s.key" -out "$w/s.csr" 2>/dev/null
printf 'subjectAltName=DNS:rg-test.example,DNS:static.hotjar.com,DNS:cdn.taboola.com,DNS:githud.com\nextendedKeyUsage=serverAuth\n' > "$w/ext"
openssl x509 -req -in "$w/s.csr" -CA "$w/ca.pem" -CAkey "$w/ca.key" -CAcreateserial -days 30 -extfile "$w/ext" -out "$w/s.pem" 2>/dev/null
cp "$w/ca.pem" "$w/$(openssl x509 -subject_hash_old -noout -in "$w/ca.pem").0"
: > "$out/web.log"
python3 "$here/server.py" 8443 "$w/s.pem" "$w/s.key" "$out/web.log" & srv=$!

emulator -avd rg -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 -cores 2 -change-locale vi-VN > "$out/emulator.log" 2>&1 & emu=$!
trap 'kill $srv 2>/dev/null; kill $emu 2>/dev/null' EXIT
timeout 300 adb wait-for-device
timeout 420 sh -c 'until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" = 1 ]; do sleep 3; done' || { tail -n 30 "$out/emulator.log"; exit 1; }
timeout 60 sh -c 'until adb root >/dev/null 2>&1; do sleep 3; done'; sleep 3; adb wait-for-device
adb logcat -G 16M || true
# bật quyền root xong, dịch vụ hệ thống có thể chưa nhận lệnh ngay: thử lại tới khi được
again() { for _ in $(seq 1 40); do adb shell "$@" >/dev/null 2>&1 && return 0; sleep 3; done; echo "máy ảo không nhận lệnh: $*"; return 1; }
again settings put global hide_error_dialogs 1
for s in window_animation_scale transition_animation_scale animator_duration_scale; do again settings put global $s 0; done
# Google Play Services hay tự khởi động lại lúc máy mới lên; Android giết theo mọi tiến trình đang mượn phông của nó, có trình duyệt
# (am_kill "depends on provider ...FontsProvider in dying proc"). Tắt hẳn: hết nhiễu, và kiểm luôn máy không có dịch vụ Google.
gms_off() {
  # ảnh AOSP (Android 8.1) không có Play Services: không có gì để tắt
  adb shell pm list packages 2>/dev/null | tr -d '\r' | grep -qx package:android || return 1
  adb shell pm list packages 2>/dev/null | tr -d '\r' | grep -qx package:com.google.android.gms || return 0
  adb shell 'pm disable-user --user 0 com.google.android.gms; am force-stop com.google.android.gms' >/dev/null 2>&1
  adb shell pm list packages -d 2>/dev/null | grep -q '^package:com.google.android.gms' && [ -z "$(adb shell 'pidof com.google.android.gms com.google.android.gms.persistent' | tr -d '\r\n')" ]
}
n=0; until gms_off && sleep 5 && gms_off; do n=$((n+1)); [ $n -lt 20 ] || { echo "không tắt được Google Play Services"; exit 1; }; sleep 4; done
again settings put global heads_up_notifications_enabled 0   # hệ thống nhắc bật lại Play Services, che nút của app
adb shell svc power stayon true || true
# vừa khởi động xong, máy ảo còn đổi sang tiếng Việt và dựng lại màn hình chính: chờ yên rồi mới thử
timeout 120 sh -c 'until adb shell input keyevent 82 >/dev/null 2>&1; do sleep 3; done' || true
sleep 40; adb shell input keyevent 3 || true

adb push "$w"/*.0 /data/local/tmp/ > /dev/null
adb push "$here/guest.sh" /data/local/tmp/guest.sh > /dev/null
adb shell sh /data/local/tmp/guest.sh
adb install -r "$apk"
gms_off || { sleep 10; gms_off; } || { echo "Google Play Services tự bật lại"; exit 1; }
# phần cần root: chỉ khi có gói module (RG_MODULE)
goc() {
  [ -n "${RG_MODULE:-}" ] || return 0
  # phải dựng bằng bộ thư viện của Android: bản glibc gọi lệnh nhân mà Android cấm app gọi (bị giết bằng SIGSYS)
  cc=$(ls -d "${ANDROID_NDK_LATEST_HOME:-/khong}"/toolchains/llvm/prebuilt/*/bin/x86_64-linux-android26-clang "${ANDROID_HOME:-/khong}"/ndk/*/toolchains/llvm/prebuilt/*/bin/x86_64-linux-android26-clang 2>/dev/null | head -n 1)
  "${cc:?không thấy NDK}" -static -O1 -o "$w/su" "$here/su.c" || return 1; adb push "$w/su" /data/local/tmp/su > /dev/null; adb push "$RG_MODULE" /data/local/tmp/module.zip > /dev/null; adb push "${RG_BUSYBOX:-$(command -v busybox)}" /data/local/tmp/busybox > /dev/null; adb push "$here/guest_root.sh" /data/local/tmp/ > /dev/null
  adb shell sh /data/local/tmp/guest_root.sh || return 1
  adb shell am force-stop io.github.kduyxqlc.rootguard; python3 "$here/run_root.py" "$out"
}
[ -z "${RG_ONLY_ROOT:-}" ] || { goc; exit; }
python3 "$here/run.py" "$out" && { goc; exit; }
# trình đồ hoạ của máy ảo tự văng (không có trên máy thật): chạy lại đúng một lần. Văng kiểu khác vẫn là trượt.
grep -q 'QemuPipeStream' "$out/crash-buffer.txt" || exit 1
echo "== máy ảo văng ở QemuPipeStream: chạy lại một lần =="
mv "$out/shots" "$out/shots-lan1"; mv "$out/crash-buffer.txt" "$out/crash-lan1.txt"; : > "$out/web.log"
adb shell "pm clear io.github.kduyxqlc.rootguard; rm -rf /sdcard/Download/RootGuard" > /dev/null
python3 "$here/run.py" "$out"
