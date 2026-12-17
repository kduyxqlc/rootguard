<p align="center"><img src="assets/banner.png" alt="Root Guard" width="100%"></p>

# Root Guard

Bộ công cụ bảo vệ máy Android đã root bằng **APatch**, gồm **RootGuardK** (KPM chạy trong nhân) và module
**Root Guard** (quét, kiểm tra, giao diện WebUI). Tác giả [kduyxqlc](https://github.com/kduyxqlc). Viết và thử trên
**Red Magic 5G (NX659J)**, Android 11, kernel 4.19, APatch 11307 / KernelPatch 0.14.0. *English summary at the bottom.*

> ⚠️ Dự án cá nhân, chưa được kiểm định độc lập. KPM chạy trong nhân nên lỗi có thể làm treo máy. Luôn **nạp thử
> (Load) trước khi cài (Install)**, và nhớ [lối thoát khi máy treo](#lối-thoát-khi-máy-không-khởi-động-được).

## Lối thoát khi máy không khởi động được

**Chế độ an toàn của APatch** tắt mọi module và KPM cho lần khởi động đó. Làm đúng thứ tự, **đừng bấm quá sớm**:

1. Giữ **nút nguồn** tới khi màn hình sáng (hiện logo đầu tiên) → **thả nút nguồn ra**.
2. **Sau đó** mới **bấm rồi thả** nút **giảm âm lượng** nhiều lần liên tiếp (bấm – thả, bấm – thả…, **không giữ**),
   cho tới khi qua logo đầu tiên.
3. Vào máy: APatch › KPModule › gỡ RootGuardK hoặc module gây lỗi, rồi khởi động lại bình thường.

> ⚠️ **Đừng giữ giảm âm lượng cùng lúc với nút nguồn**, cũng đừng bấm khi màn hình chưa sáng: trên nhiều máy (kể cả
> Red Magic) **Nguồn + Giảm âm lượng là vào fastboot**, không phải chế độ an toàn. Lỡ vào fastboot thì không hỏng gì:
> giữ nút nguồn khoảng 10 giây (hoặc dùng phím âm lượng chọn *Start/Reboot* rồi bấm nguồn) để khởi động lại và làm lại.
> Chế độ an toàn của **Android** (chữ "Safe mode" ở góc màn hình) là thứ khác – nó chỉ tắt app, không tắt module.

Root Guard còn **tự cất KPM** sau 2 lần khởi động hỏng liên tiếp hoặc khi APatch đổi phiên bản.

## Root Guard làm được gì

| | Tính năng | Cần KPM |
|---|---|:-:|
| 🔐 | **Cổng root có mật khẩu**: Termux và `adb shell` không có root cho tới khi mở bằng PIN, hoặc PIN + mã Aegis (chống quay màn hình). Tự đóng sau thời hạn và khi khởi động lại. App khác đã được cấp root không bị ảnh hưởng. | ✅ |
| 🧠 | **Bảo vệ bộ nhớ app**: Aegis, ngân hàng, ví, VNeID… (tối đa 16 app). Chặn ptrace, `/proc/<pid>/mem`, `process_vm_*`, **kể cả từ app có root**. | ✅ |
| 🧱 | **Khoá hệ thống ngoài giờ bảo trì**: phân vùng boot/vbmeta/dtbo/recovery, thư mục KPM, `apd`, busybox, kptools; chặn nạp module nhân lạ. | ✅ |
| 🎭 | **Chặn giả danh APatch**: không cho app khác đổi sang UID của trình quản lý APatch, ptrace hay ghi bộ nhớ zygote và APatch. | ✅ |
| 🔍 | **Quét module trước khi cài**, cách ly module mới hoặc bị đổi mã, kiểm tra boot/vbmeta/KPM/script ẩn sau mỗi lần khởi động. | – |
| 🚨 | **Cảnh báo sớm** (v2.9): `rguard check` báo khi có app mới được bật Trợ năng / đọc thông báo / vẽ lên app khác, máy tính mới được phép gỡ lỗi USB, Gỡ lỗi USB đang bật, chứng chỉ CA lạ, module Zygisk mới, chữ ký Aegis hoặc app được bảo vệ bị đổi (APK giả). Quét được cả file `.sh` đơn lẻ. *Chỉ phát hiện, không chặn.* | – |
| 🧪 | **Tự kiểm chứng**: `rguard test kpm / su / sugate / protect` diễn tập tấn công vô hại để bạn tự thấy lớp nào chặn được. | – |
| 🖼️ | **Logo khởi động hiện trạng thái thật** (Red Magic 5G/5S, 🧪 beta). | – |

Không để lại dấu vân tay thời gian: Duck Detector "Native Root" đo được 1,06, dưới ngưỡng 1,1. Root Guard cũng không
che giấu hay giả mạo bất cứ thứ gì: bootloader mở khoá vẫn hiện là mở khoá.

## Root Guard KHÔNG làm được gì

Nói thẳng để bạn tự phòng. Chi tiết và các điểm yếu đã biết: [THREAT_MODEL.md](THREAT_MODEL.md).

* **Người cầm máy có bootloader mở khoá** (`fastboot boot` một ảnh khác là qua hết), hoặc **người, app biết superkey**. Superkey là
  chìa khoá gốc: ai có nó đều gỡ được RootGuardK, gõ `maint`/`unlock`, cấp root tuỳ ý. → Chỉ nhập superkey vào app APatch.
  Khi đó chỉ còn mã hoá dữ liệu và mật khẩu màn hình khoá giữ dữ liệu.
* **Chế độ nạp cấp thấp của chip** (Qualcomm EDL 9008, MediaTek BROM/Preloader, Samsung Download mode, Unisoc…) **và
  recovery/fastboot**: chạy trước nhân Linux, Root Guard không thấy. Người cầm máy
  có PC đọc/ghi được mọi phân vùng, hoặc xoá sạch máy qua recovery. Dữ liệu vẫn được **mã hoá theo tệp** của
  Android → **mật khẩu màn hình khoá mạnh** là lớp phòng quyết định. Root Guard chỉ khoá *ghi* phân vùng từ trong
  Android.
* **Cổng sạc/máy tính độc khi Gỡ lỗi USB đang bật** và bạn đã bấm "Cho phép": chỉ chặn được root. Cài app, chụp màn
  hình, đọc `/sdcard` qua ADB thì không chặn. → Tắt Gỡ lỗi USB khi không dùng, sạc bằng cục sạc của mình.
  *Từ v2.9: cảnh báo khi Gỡ lỗi USB đang bật và khi có máy tính mới được cho phép.*
* **Thiết bị USB giả bàn phím (BadUSB), lỗi trong nhân, driver hay KernelPatch**: chỉ bản vá của hãng xử lý được.
* **Script đã được cấp root làm việc "bình thường" của root**: đọc file dữ liệu app, xoá file, gửi dữ liệu lên
  mạng. KPM chỉ khoá các vùng trọng yếu (xem bảng dưới). → Không chạy `sudo sh` hay cấp root cho script lạ.
  *Từ v2.9: quét script trước khi chạy bằng `rguard scan file.sh`.*
* **Module Zygisk độc**: chèn mã vào *bên trong* app lúc app khởi động, nên **vượt cả lớp bảo vệ bộ nhớ app**.
  **Module có WebUI** thì gọi được lệnh root khi bạn mở giao diện. → Chỉ cài từ nguồn chính thức.
  *Từ v2.9: quét module đánh dấu Zygisk, WebUI gọi lệnh root, chứng chỉ CA; `rguard check` báo module Zygisk mới.*
* **Trojan dùng Trợ năng, lớp phủ giả, quyền đọc thông báo** (kiểu phổ biến nhất của trojan ngân hàng): không cần
  root, Root Guard không chặn. → Định kỳ kiểm tra Cài đặt › Trợ năng, quyền *Hiển thị trên app khác*, *Truy cập
  thông báo*; tắt mọi app lạ. *Từ v2.9: `rguard check` tự báo app MỚI có các quyền này.*
* **APK giả mạo** (APatch, Aegis, app mod tải từ nguồn lạ) và **lừa đảo xin PIN/superkey/mã**: Root Guard chỉ chặn
  app khác giả danh UID của APatch, không kiểm tra nguồn tải APK. *Từ v2.9: báo khi chữ ký Aegis hoặc app được
  bảo vệ bị đổi (dấu hiệu bị thay bằng bản giả).*
* **Mã độc đã có root chạy trước khi KPM được nạp.**
* **Máy không có KPM** (Magisk, KernelSU): chỉ có các dòng không cần KPM ở bảng trên, tức là phát hiện chứ không chặn.
* **Không hỗ trợ**: giả mạo trạng thái bootloader/attestation, keybox rò rỉ, vượt phần mềm quản lý máy của người khác.

### Với mã độc dạng script (`.sh`)

| Script… | Kết quả |
|---|---|
| nằm trong module (`service.sh`, `post-fs-data.sh`, `customize.sh`) | ✅ Quét trước khi cài, cách ly module mới hoặc bị đổi mã (bắt `curl … \| sh`, `base64 -d \| sh`, gửi file lên mạng, `dd` vào boot, xoá `/data`…) |
| chạy với root, cố ghi boot/KPM/`apd`, đọc bộ nhớ app được bảo vệ, giả danh APatch | ✅ KPM chặn |
| gọi `su` từ Termux / adb | ✅ Cổng PIN chặn |
| app thường chạy `sh` (không root) | Chỉ có quyền của app đó |
| chạy với root rồi đọc/xoá file, gửi dữ liệu đi | ❌ Không chặn |
| che giấu nhiều lớp, tải phần độc về sau khi cài | ⚠️ Quét tĩnh có thể bỏ sót; KPM vẫn giữ các vùng trọng yếu |

### Đã vá / đã thêm theo phiên bản

| Phiên bản | Lỗ hổng / điểm yếu | Kết quả |
|---|---|---|
| RootGuardK 0.7.3 | Cổng root mở sau khi khởi động lại (cấu hình chưa nạp) | ✅ Đã vá |
| RootGuardK 0.8.0 · Root Guard v2.5 | PIN lưu bằng `cksum` (dễ dò) | ✅ PBKDF2-SHA256 + khoá sau 5/10 lần sai |
| RootGuardK 0.9.x · v2.6 | PIN lộ khi bị quay màn hình | ✅ PIN + mã Aegis dùng một lần, WebUI ẩn PIN |
| RootGuardK 0.10.0 · v2.7 | App có root đọc trộm bộ nhớ Aegis/ngân hàng | ✅ Chặn từ bên ngoài (chưa chặn Zygisk) |
| RootGuardK 0.11.0 | Dấu vân tay thời gian (Duck "Native Root" đỏ) | ✅ Đã vá (1,54 → 1,06) |
| Root Guard v2.7.1 | Nút ABC làm kẹt ô nhập PIN | ✅ Đã vá |
| Root Guard v2.9 | Trojan Trợ năng/thông báo/lớp phủ, cổng USB, CA giả, Zygisk, APK giả, script `.sh` | ⚠️ **Phát hiện và cảnh báo**, chưa chặn |
| Chưa làm | Giới hạn số lần thử superkey (#3), nhật ký chống sửa (#4), cảnh báo tức thì khi có app mới được cấp root (#2) | ❌ Đang mở |

## Ảnh demo

Chạy thật trên Red Magic 5G, RootGuardK 0.11.0 + Root Guard v2.7.1.

<p align="center"><img src="assets/demo/webui_open.png" width="420" alt="WebUI Root Guard: cổng root đang mở"></p>
<p align="center"><img src="assets/demo/test_sugate.png" width="720" alt="rguard test sugate: 7 đòn bị chặn"></p>
<p align="center"><img src="assets/demo/test_su_protect_kpm.png" width="720" alt="rguard test su, protect, kpm"></p>
<p align="center"><img src="assets/demo/duck_native_root.png" width="720" alt="Duck Detector: Native Root dưới ngưỡng"></p>

Duck vẫn báo đỏ Bootloader, SELinux và TEE. Đó là do bootloader đã mở khoá và do chính APatch.

## Cài đặt

Tải ở [Releases](https://github.com/kduyxqlc/rootguard/releases), kiểm tra bằng `SHA256SUMS.txt`.

1. **KPM: nạp thử trước.** APatch › KPModule › **+** › **Load** `RootGuardK_*.kpm` (khởi động lại là mất).
   Chạy thử các bài test bên dưới. Ổn rồi mới **+** › **Install** để KPM tự nạp mỗi lần khởi động.
2. **Module:** APatch › APModule › cài `root_guard_*.zip`. Lúc cài, bấm phím âm lượng để chọn chế độ cổng root:
   **+** Đơn giản (PIN) / **−** Bảo mật cao (PIN + Aegis).
3. **Lệnh tắt trong Termux** (làm một lần). `sudo` của Termux không tìm thấy `rguard`, nên tạo alias:
   ```sh
   echo "alias rguard='sudo /system/bin/sh /data/adb/modules/root_guard/bin/rg'" >> ~/.bashrc && source ~/.bashrc
   ```
   Các lệnh `rguard …` chạy được khi cổng root đang mở.

Máy khác NX659J: hãy Load thử rồi báo kết quả ở [Issue #5](https://github.com/kduyxqlc/rootguard/issues/5).

## Cổng root có mật khẩu (Termux / adb shell)

Mọi thao tác đều làm trong **WebUI**: APatch › APModule › **chạm vào thẻ Root Guard**. Thay đổi cài đặt cần **mở bảo
trì** trước: APatch › KPModule › RootGuardK › **Điều khiển** › gõ `maint`. Làm xong gõ `seal`.

**Đặt PIN:** WebUI › ⚙ › **Đặt PIN** (6–64 số). PIN lưu dạng PBKDF2-SHA256 có salt. Sai 5 lần khoá 5 phút, sai 10
lần khoá tới lần khởi động sau.

**Bảo mật cao với Aegis** (chống quay màn hình, vì mã đổi sau 30 giây và không dùng lại được):
1. Cài **Aegis Authenticator** (Beem Development, mã nguồn mở) từ
   [F-Droid](https://f-droid.org/packages/com.beemdevelopment.aegis/),
   [Google Play](https://play.google.com/store/apps/details?id=com.beemdevelopment.aegis) hoặc
   [GitHub](https://github.com/beemdevelopment/Aegis/releases). Đặt mật khẩu kho (**khác** PIN), bật
   **Sao lưu tự động**.
2. WebUI › ⚙ › **Mã dùng một lần (Aegis)** › **Tạo khoá** › **Mở Aegis** › *Lưu*. Hoặc **Sao chép** rồi trong
   Aegis chọn **+** › *Nhập thủ công*. Ở bước này **đừng chụp hay quay màn hình**.
3. Nhập mã 6 số Aegis đang hiện › **Xác nhận**. Chế độ chỉ được bật khi mã khớp, nên không thể tự khoá mình ở ngoài.

**Mở cổng hằng ngày:** WebUI › **PIN** › *Tiếp* › sang Aegis xem mã › quay lại WebUI › **mã 6 số**. KPM nhớ
"PIN đúng" trong 2 phút, nên WebUI bị đóng giữa chừng cũng không sao. Cũng có thể gõ trong ô Điều khiển:
`su <PIN> <mã> [phút]`.

**Bảo vệ bộ nhớ app:** WebUI › ⚙ › **Bảo vệ bộ nhớ app** › bật cho các app cần bảo vệ.

## Lệnh thường dùng

| Lệnh (Termux) | Việc |
|---|---|
| `rguard check` / `rguard status` | Kiểm tra toàn máy / xem module bị cách ly |
| `rguard scan <file.zip>` · `rguard approve <id>` | Quét module trước khi cài · duyệt module bị giữ |
| `rguard kpm log` | Xem RootGuardK đã chặn gì |
| `rguard test kpm` · `su` · `sugate` · `protect` | Diễn tập tấn công vô hại để tự kiểm chứng |
| `rguard protect add\|del <gói>` | Thêm/bỏ app được bảo vệ bộ nhớ (cần `maint`) |
| `rguard splash tao` · `restore` | Bật logo trạng thái (beta) · trả logo gốc |
| `rguard help` · `rguard help kpm` | Toàn bộ lệnh |

Ô **Điều khiển** của RootGuardK (cần APatch/superkey): `maint` · `seal` · `su <PIN> [mã] [phút]` · `dong` (đóng
cổng) · `lock` / `unlock` · `reset` · để trống để xem trạng thái.

## Hỏi đáp khi mất mã

> **Không ai lấy lại mật khẩu giúp bạn được, kể cả tác giả.** Không có mật khẩu chủ, không có cửa sau, không gửi gì
> lên mạng. **Đừng hỏi ai PIN hay mã, và đừng đưa cho ai** tự xưng "hỗ trợ". Mọi trường hợp dưới đây bạn đều tự làm
> được, vì ô **Điều khiển** của APatch luôn mở được cổng mà không cần PIN hay Aegis.

* **Quên PIN:** `maint` (đang bị khoá thì gõ thêm `unlock`; khoá do 10 lần sai thì khởi động lại) › WebUI › ⚙ ›
  **Đổi PIN** (không cần PIN cũ) › `seal`.
* **Mất Aegis:** có file sao lưu thì cài lại Aegis › **Nhập** › mật khẩu kho. Không có thì `maint` › WebUI › ⚙ ›
  **Tạo khoá** mới, hoặc chọn chế độ *Đơn giản* › `seal`.
* **Mất toàn bộ dữ liệu:** cấu hình Root Guard mất theo, nên không còn gì khoá bạn. APatch nằm trong boot nên vẫn còn:
  nhập superkey, cài lại KPM và module.
* **Thứ duy nhất không ai cứu được là superkey APatch.** Ghi ra giấy, cất cùng mật khẩu kho Aegis.

## Logo khởi động hiện trạng thái (🧪 beta, Red Magic 5G/5S)

Gõ `rguard splash tao` khi cổng đang mở. Root Guard lấy chính ảnh splash gốc của máy làm nền (lưu bản gốc), rồi vẽ
trạng thái vào vùng trống dưới logo. Không cần PC, và file phát hành không chứa logo hãng. Trả logo gốc:
`rguard splash restore`. Tính năng mới thử trên bản sao phân vùng, chưa thử trên máy thật; nếu bạn thử, hãy báo kết
quả qua Issue. Máy khác chỉ nhận thông báo "không hỗ trợ" và không có gì bị ghi.

## Dành cho người phát triển

| Thư mục | Nội dung |
|---|---|
| `kpm/rootguardk` | RootGuardK (C, KernelPatch API) |
| `modules/root_guard` | Module Root Guard: lệnh `rguard`, WebUI, trình cài |
| `modules/clean_root_traces` | Ẩn `Android/data`, `obb` của app root khỏi app khác (NoMount) |
| `modules/rg_bootanim` | Khung animation khởi động/tắt máy tiếng Việt (ảnh phải tự dựng) |
| `tools/` | `rgsplash`, `rgsut`, `rgpin` và các script dựng ảnh |

```sh
cd kpm/rootguardk && make KP_DIR=/đường/dẫn/KernelPatch   # Arm GNU Toolchain 12.2 aarch64-none-elf
./build.sh                                                # module: python3, Pillow, zip, ziglang
# Tuỳ chọn, từ file gốc trên máy bạn (kho không chứa ảnh của hãng):
python3 tools/rgsplash/make_base.py <khung_logo.png> <splash_backup.img>   # nền splash kiểu bootanimation
python3 tools/bootanim/mk.py <bootanimation_gốc> <ra> ; python3 tools/bootanim/mksd.py <shutdownanimation_gốc> <ra>
```
GitHub Actions dựng lại KPM và module cho mỗi PR và tag `v*`. Bản dựng KPM tái lập được: mã SHA khớp với bản dựng tay.

## Ủng hộ tác giả

Root Guard miễn phí và mã nguồn mở. Nếu dự án giúp ích cho bạn, có thể ủng hộ tác giả một ly cà phê qua VietQR
(mọi ngân hàng / ví hỗ trợ Napas 247):

<p align="center"><img src="assets/donate.png" width="300" alt="VietQR ủng hộ: NGUYEN KHUONG DUY"></p>

> Tác giả **không bao giờ** nhắn tin xin tiền riêng, đòi phí mở khoá, hay xin PIN/superkey/mã của bạn. Chỉ tin mã QR
> nằm trong kho chính thức `github.com/kduyxqlc/rootguard`.

## Ghi công, đóng góp, giấy phép

* **Ý tưởng, yêu cầu, thử nghiệm trên máy thật:** [kduyxqlc](https://github.com/kduyxqlc). **Mã và tài liệu:** phần lớn
  viết với sự hỗ trợ của **Claude** (trợ lý AI của Anthropic). **Chưa được chuyên gia bảo mật độc lập kiểm tra.**
* Issue và pull request đều được chào đón: thử trên máy khác (kèm `rguard kpm log`), giảm chạy nền, dịch README.
* Mã nguồn công khai không làm yếu bảo vệ, vì bí mật nằm ở superkey và PIN, không nằm ở mã.
* Logo (`assets/logo.svg`, `banner.svg`) là thiết kế gốc của dự án: khiên, ổ khoá và rễ cây như mạch điện.
* Giấy phép **GPL-3.0** (xem `LICENSE`). Dựng trên API của [KernelPatch](https://github.com/bmax121/KernelPatch) /
  [APatch](https://github.com/bmax121/APatch).

---

### English summary

Root Guard hardens **APatch**-rooted Android. **What it does:** a kernel module (KPM) that gates `su` for Termux/adb
shell behind a PIN or PIN + TOTP (Aegis); protects the memory of chosen apps (banking, authenticator…) even from root;
locks boot partitions and KernelPatch files outside a maintenance window; blocks APatch manager impersonation and
foreign kernel modules. Since v2.9 it also warns (detection only) about new Accessibility/notification/overlay grants,
new USB-debugging hosts, unknown CA certificates, new Zygisk modules and changed signatures of protected apps. A companion module scans modules before install, quarantines changed ones, and ships harmless
attack drills (`rguard test …`). **What it does not do:** protect against someone holding a bootloader-unlocked device,
anyone who knows the superkey, low-level chip flashing modes (Qualcomm EDL, MediaTek BROM, Samsung Download, Unisoc…), recovery/fastboot access (only Android file-based encryption and a strong lock-screen password protect data there), malicious USB hosts when USB debugging is on and authorized (only root is blocked),
BadUSB/kernel bugs, root malware that runs before the KPM loads, or malicious Zygisk modules (they run inside the app, bypassing memory protection), Accessibility/overlay/notification-listener trojans, fake APKs and social engineering, root-granted scripts doing ordinary root things (reading/deleting files, uploading data); without KPM (Magisk/KernelSU) it only detects. It
never spoofs bootloader/attestation state. Developed on a Red Magic 5G (kernel 4.19); docs mainly in Vietnamese. Ideas
and on-device testing by kduyxqlc; most code written with Claude (Anthropic). Not independently audited. GPL-3.0. Donations (Vietnam, VietQR): see the "Ủng hộ tác giả" section.
