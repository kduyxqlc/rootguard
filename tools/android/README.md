# Bộ công cụ dòng lệnh cho app Root Guard

Dựng từ mã nguồn upstream bằng Android NDK (bionic, arm64, API 26), không cần Termux/apt.
Thư viện phụ (zlib, ncurses, mbedtls) liên kết tĩnh; chỉ `libc/libm/libdl` của Android là động.

Công cụ: bash, nano, curl (TLS mbedtls), jq, less, htop, vim, git (+ https), busybox.
Phiên bản + sha256 nguồn ghim trong `versions.txt` (vim lấy bằng git, ghim mã commit).

## Dựng

```sh
ANDROID_HOME=/opt/android $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "ndk;26.3.11579264"
./build.sh              # tất cả, ~5 phút trên 2 nhân
./build.sh nano bash    # vài công cụ
cd ../../android && ./gradlew assembleRelease   # APK tự kèm out/ nếu có
```

Cần trên máy dựng: `tic` (ncurses-bin), make, gcc, git, curl, xz, bzip2.

Đầu ra `out/`:
* `jniLibs/arm64-v8a/lib<tên>.so` — nhị phân (Android chỉ cho chạy tệp trong
  nativeLibraryDir, nên phải đóng gói như thư viện).
* `assets/usr/…` — terminfo, nanorc, runtime vim tối thiểu, danh sách applet busybox;
  `assets/rgtools.list` là danh sách để app giải nén vào `files/usr`.

## Trong app

`Tools.java` tạo `files/bin/<tên>` → symlink tới `nativeLibraryDir/lib<tên>.so`,
giải nén assets mỗi lần cài/cập nhật, đặt `PATH=files/bin:/data/adb/ap/bin:/system/bin`,
`TERMINFO`, `VIMRUNTIME`, `GIT_EXEC_PATH`. Có bash thì terminal dùng bash (cả shell root qua su).

Busybox: chỉ tạo symlink cho applet **không có** trong `/system/bin`, `/vendor/bin`,
`/data/adb/ap/bin`…; không bao giờ cho `sh`, `su`, `mount`, `reboot`… Applet bị tắt lúc dựng:
mount, mkfs/fdisk, swapon, insmod, các dịch vụ mạng (httpd, telnetd…). Gọi applet khác:
`busybox <applet>`.

Gói thêm cho `rguard pkg` (tree, zstd, xz, sqlite, tmux): `./pkgs.sh` (nguồn ghim trong `packages.txt`) →
`out-pkgs/` (`<tên>-<bản>-aarch64.tar.gz`, `index.txt`, `SHA256SUMS.txt`); phát hành bằng tag `pkgs-v*`
(`packages.yml`). Xem [docs/packages.md](../../docs/packages.md).

CA cho curl/git: `/system/etc/security/cacerts` (Android 14+: thư mục CA của APEX conscrypt).
