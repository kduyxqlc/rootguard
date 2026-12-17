<p align="center"><img src="assets/banner.png" alt="Root Guard" width="100%"></p>

# Root Guard

Bộ công cụ bảo vệ máy Android root bằng **APatch**, gồm **RootGuardK** (KPM chạy trong nhân) và module **Root Guard**
(quét, kiểm tra, WebUI). Tác giả [kduyxqlc](https://github.com/kduyxqlc). Thử trên **Red Magic 5G (NX659J)**, Android 11,
kernel 4.19, APatch 11307 / KernelPatch 0.14.0. *English summary at the bottom.*

> ⚠️ Dự án cá nhân, chưa được kiểm định độc lập. Luôn **Load (nạp thử) KPM trước khi Install**, và nhớ
> [lối thoát khi máy treo](#lối-thoát-khi-máy-không-khởi-động-được).

## Làm được gì

* 🔐 **Cổng root có mật khẩu**: Termux và `adb shell` chỉ có root sau khi mở bằng PIN, hoặc PIN + mã Aegis (chống quay
  màn hình). Cổng tự đóng sau thời hạn và khi khởi động lại. Các app đã được cấp root khác không bị ảnh hưởng.
* 🧠 **Bảo vệ bộ nhớ app** (Aegis, ngân hàng, VNeID…): chặn đọc/ghi bộ nhớ từ bên ngoài, **kể cả từ app có root**.
* 🧱 **Khoá hệ thống ngoài giờ bảo trì**: phân vùng boot/vbmeta/dtbo/recovery, thư mục KPM, `apd`, kptools; chặn nạp
  module nhân lạ và chặn giả danh APatch.
* 🔍 **Quét module và script trước khi cài/chạy**, cách ly module mới hoặc bị đổi mã, kiểm tra hệ thống sau mỗi lần
  khởi động.
* 🚨 **Cảnh báo sớm**: báo khi có app mới được bật Trợ năng, đọc thông báo hoặc vẽ lên app khác; máy tính mới được phép
  gỡ lỗi USB; chứng chỉ CA lạ; module Zygisk mới; chữ ký Aegis bị đổi. *Chỉ phát hiện, chưa chặn.*
* 🧪 **Tự kiểm chứng**: `rguard test kpm | su | sugate | protect | canhbao` diễn tập tấn công vô hại.

Những tính năng 🔐 🧠 🧱 cần KPM. Root Guard không giả mạo gì cả: Duck Detector vẫn thấy bootloader mở khoá, nhưng
không còn dấu vân tay thời gian (mục "Native Root" đo được 1,06, dưới ngưỡng 1,1).

## KHÔNG làm được gì

Nói thẳng để bạn tự phòng. Chi tiết trong [THREAT_MODEL.md](THREAT_MODEL.md).

* **Người hoặc app biết superkey**: có toàn quyền, vượt mọi lớp. → Chỉ nhập superkey vào app APatch.
* **Người cầm máy**: bootloader đã mở khoá (`fastboot boot`), chế độ nạp cấp thấp của chip (Qualcomm EDL, MediaTek
  BROM, Samsung Download…), recovery. Các cách này chạy trước nhân Linux nên Root Guard không thấy. → Dữ liệu chỉ còn
  nhờ **mã hoá của Android + mật khẩu màn hình khoá mạnh**.
* **ADB khi Gỡ lỗi USB đang bật** và máy tính đó đã được cho phép: Root Guard chỉ chặn root. Cài app, chụp màn hình,
  đọc `/sdcard` thì vẫn làm được. → Tắt Gỡ lỗi USB khi không dùng.
* **Trojan dùng Trợ năng, lớp phủ, quyền đọc thông báo**, và **APK giả**: không cần root, nên Root Guard chỉ cảnh báo.
* **Module Zygisk độc** chạy *bên trong* app, nên vượt cả lớp bảo vệ bộ nhớ. **Module có WebUI** chạy được lệnh root
  khi bạn mở giao diện. → Chỉ cài từ nguồn chính thức.
* **Script đã được cấp root** vẫn đọc, xoá hay gửi file đi được. KPM chỉ giữ các vùng trọng yếu.
* **BadUSB, lỗi nhân/driver, mã độc chạy trước khi KPM nạp.**
* **Máy không có KPM** (Magisk, KernelSU): chỉ có quét và cảnh báo, không chặn.
* **Không hỗ trợ** giả mạo bootloader/attestation, keybox rò rỉ, vượt phần mềm quản lý máy của người khác.

**Lịch sử vá:**
* 0.7.3: cổng không còn mở sau khi khởi động lại.
* 0.8.0: PIN lưu bằng PBKDF2.
* 0.9.x: thêm mã Aegis chống quay màn hình.
* 0.10.0: thêm bảo vệ bộ nhớ app.
* 0.11.0: hết dấu vân tay thời gian.
* v2.9: thêm cảnh báo sớm.
* Còn mở: [#2](https://github.com/kduyxqlc/rootguard/issues/2) cảnh báo tức thì khi có app mới được cấp root,
  [#3](https://github.com/kduyxqlc/rootguard/issues/3) giới hạn số lần thử superkey,
  [#4](https://github.com/kduyxqlc/rootguard/issues/4) nhật ký chống sửa.

## Ảnh demo

Chạy thật trên Red Magic 5G, RootGuardK 0.11.0.

<p align="center"><img src="assets/demo/webui_open.png" width="380" alt="WebUI: cổng root đang mở"></p>
<p align="center"><img src="assets/demo/test_sugate.png" width="680" alt="rguard test sugate"></p>
<p align="center"><img src="assets/demo/test_su_protect_kpm.png" width="680" alt="rguard test su, protect, kpm"></p>
<p align="center"><img src="assets/demo/duck_native_root.png" width="680" alt="Duck Detector: Native Root dưới ngưỡng"></p>

## Cài đặt

Tải ở [Releases](https://github.com/kduyxqlc/rootguard/releases) và kiểm tra bằng `SHA256SUMS.txt`.

1. **KPM**: APatch › KPModule › **+** › **Load** (khởi động lại là mất). Chạy thử các bài test, ổn rồi mới **Install**.
2. **Module**: APatch › APModule › cài `root_guard_*.zip`. Lúc cài, bấm âm lượng **+** để chọn chế độ Đơn giản (PIN),
   hoặc **−** để chọn Bảo mật cao (PIN + Aegis).
3. **Lệnh tắt trong Termux** (chỉ làm một lần):
   ```sh
   echo "alias rguard='sudo /system/bin/sh /data/adb/modules/root_guard/bin/rg'" >> ~/.bashrc && source ~/.bashrc
   ```

Trước khi cập nhật APatch, KPM hay Root Guard: vào APatch › KPModule › RootGuardK › **Điều khiển**, gõ `maint`. Làm
xong gõ `seal`. Dùng máy khác NX659J thì báo kết quả ở [Issue #5](https://github.com/kduyxqlc/rootguard/issues/5).

## Lối thoát khi máy không khởi động được

1. Giữ **nút nguồn** tới khi màn hình sáng, rồi **thả ra**.
2. **Sau đó** mới **bấm rồi thả** nút **giảm âm lượng** nhiều lần liên tiếp (không giữ), cho tới khi qua logo đầu tiên.
   Máy sẽ vào chế độ an toàn của APatch: KPM và module không được nạp.
3. Vào máy, gỡ RootGuardK hoặc module gây lỗi, rồi khởi động lại.

> ⚠️ **Đừng giữ giảm âm lượng cùng lúc với nút nguồn.** Trên nhiều máy, kể cả Red Magic, tổ hợp đó đưa máy vào
> **fastboot**. Lỡ vào fastboot thì không sao: giữ nguồn khoảng 10 giây để khởi động lại rồi làm lại. Root Guard cũng
> tự cất KPM sau 2 lần khởi động hỏng liên tiếp.

## Cổng root có mật khẩu

Mọi thao tác nằm trong **WebUI**: APatch › APModule › chạm vào thẻ Root Guard. Đổi cài đặt thì cần `maint` trước.

* **Đặt PIN**: ⚙ › Đặt PIN (6–64 số). Sai 5 lần bị khoá 5 phút, sai 10 lần bị khoá tới lần khởi động sau.
* **Thêm Aegis**:
  1. Cài [Aegis](https://f-droid.org/packages/com.beemdevelopment.aegis/) (hoặc từ
     [Play](https://play.google.com/store/apps/details?id=com.beemdevelopment.aegis) /
     [GitHub](https://github.com/beemdevelopment/Aegis/releases)), đặt mật khẩu kho khác PIN và bật sao lưu tự động.
  2. Trong WebUI: ⚙ › Mã dùng một lần › **Tạo khoá** › **Mở Aegis** › Lưu.
  3. Nhập mã 6 số Aegis đang hiện để xác nhận. **Đừng quay màn hình** ở bước này.
* **Mở cổng**: nhập PIN › sang Aegis xem mã › quay lại nhập mã 6 số. KPM nhớ "PIN đúng" trong 2 phút. Cũng có thể gõ
  trong ô Điều khiển: `su <PIN> <mã> [phút]`.
* **Bảo vệ bộ nhớ app**: ⚙ › Bảo vệ bộ nhớ app › bật cho các app cần bảo vệ.

## Lệnh thường dùng

* Kiểm tra máy: `rguard check` (lần đầu và sau mỗi lần cập nhật hợp lệ thì chạy `rguard baseline`).
* Quét trước khi cài/chạy: `rguard scan <file.zip|file.sh>`.
* Duyệt module bị cách ly: `rguard approve <id>`.
* Xem KPM đã chặn gì: `rguard kpm log`.
* Diễn tập: `rguard test kpm | su | sugate | protect | canhbao`.
* Thêm/bớt app được bảo vệ bộ nhớ: `rguard protect add|del <gói>`.
* Logo trạng thái (beta, chỉ Red Magic 5G/5S): `rguard splash tao`; trả logo gốc: `rguard splash restore`.
* Xem tất cả lệnh: `rguard help`, `rguard help kpm`.

Ô **Điều khiển** của RootGuardK: `maint` · `seal` · `su <PIN> [mã] [phút]` · `dong` · `lock` / `unlock` · `reset`.

## Hỏi đáp khi mất mã

> **Không ai lấy lại mật khẩu giúp bạn được, kể cả tác giả.** Đừng đưa PIN, mã hay superkey cho người tự xưng là "hỗ
> trợ". Ô **Điều khiển** của APatch luôn mở được cổng mà không cần PIN hay Aegis.

* **Quên PIN**: `maint` (nếu đang bị khoá thì gõ thêm `unlock`) › WebUI › ⚙ › **Đổi PIN** (không cần PIN cũ) › `seal`.
* **Mất Aegis**: nhập lại file sao lưu của Aegis. Không có sao lưu thì `maint` › WebUI › **Tạo khoá** mới › `seal`.
* **Mất toàn bộ dữ liệu**: cấu hình Root Guard mất theo nên không còn gì khoá bạn. Nhập superkey vào APatch rồi cài lại.
* **Thứ duy nhất không ai cứu được là superkey.** Ghi ra giấy, cất cùng mật khẩu kho Aegis.

## Dành cho người phát triển

Thư mục `kpm/rootguardk` chứa RootGuardK (C), `modules/` chứa các module (`root_guard`, `clean_root_traces`,
`rg_bootanim`), `tools/` chứa `rgsplash`, `rgsut`, `rgpin` và các script dựng ảnh. Kho không chứa ảnh của hãng.

```sh
cd kpm/rootguardk && make KP_DIR=/đường/dẫn/KernelPatch   # Arm GNU Toolchain 12.2 aarch64-none-elf
./build.sh                                                # module: python3, Pillow, zip, ziglang
```
Hướng dẫn tự dựng đầy đủ, kể cả cách **không cần PC** (dùng GitHub Actions trên bản fork) và cách so mã SHA với
bản phát hành: [BUILD.md](BUILD.md).

## Ủng hộ tác giả

Root Guard miễn phí. Nếu thấy hữu ích, bạn có thể mời tác giả một ly cà phê qua VietQR (Napas 247):

<p align="center"><img src="assets/donate.png" width="260" alt="VietQR: NGUYEN KHUONG DUY"></p>

> Tác giả **không bao giờ** nhắn tin xin tiền riêng hay xin PIN, superkey, mã của bạn. Chỉ tin mã QR trong kho này.

## Ghi công và giấy phép

Ý tưởng, yêu cầu và thử nghiệm trên máy thật: [kduyxqlc](https://github.com/kduyxqlc). Phần lớn mã và tài liệu được viết
với sự hỗ trợ của **Claude** (Anthropic). **Chưa được chuyên gia bảo mật độc lập kiểm tra.** Logo là thiết kế gốc của
dự án. Giấy phép **GPL-3.0**, dựng trên API của [KernelPatch](https://github.com/bmax121/KernelPatch) /
[APatch](https://github.com/bmax121/APatch). Issue và pull request đều được chào đón.

---

### English summary

Root Guard hardens **APatch**-rooted Android. A kernel module (KPM) gates `su` for Termux/adb behind a PIN or PIN + TOTP,
protects chosen apps' memory even from root, locks boot partitions and KernelPatch files outside a maintenance window, and
blocks APatch impersonation. A companion module scans modules and scripts, quarantines changes, warns about new
Accessibility/notification/overlay grants, USB-debugging hosts, CA certs, Zygisk modules and changed app signatures, and
ships harmless attack drills. It does **not** protect against superkey holders, physical access (bootloader unlocked,
EDL/BROM/recovery), authorized ADB hosts, malicious Zygisk modules, or non-root trojans (detection only). Developed on a
Red Magic 5G; docs in Vietnamese. Written largely with Claude (Anthropic); not independently audited. GPL-3.0.
