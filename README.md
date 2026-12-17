<p align="center"><img src="assets/banner.png" alt="Root Guard" width="100%"></p>

# Root Guard

Bộ công cụ bảo vệ máy Android đã root bằng **APatch**: một KPM chạy trong nhân (RootGuardK) và các module đi kèm.
Tác giả: [kduyxqlc](https://github.com/kduyxqlc). Viết và thử nghiệm trên **Nubia Red Magic 5G (NX659J)**, Android 11, kernel 4.19, APatch 11307 / KernelPatch 0.14.0.

> ⚠️ Dự án cá nhân, đang thử nghiệm. RootGuardK chạy trong nhân: lỗi có thể làm treo máy. Luôn biết cách vào
> **chế độ an toàn của APatch** (bấm giảm âm lượng 3 lần lúc khởi động) để tắt KPM/module trước khi thử.
> Các offset cấu trúc nhân được kiểm tra lúc chạy, nhưng chỉ đã thử trên kernel 4.19.

*English summary at the bottom.*

## Thành phần

| Thư mục | Là gì |
|---|---|
| `kpm/rootguardk` | **RootGuardK** – KPM: chặn giả danh UID của app APatch, chặn ptrace/ghi bộ nhớ zygote và app APatch, khoá ghi `kpm/`, `apd`, busybox, phân vùng boot/vbmeta/dtbo/recovery ngoài lúc bảo trì, chặn nạp module nhân lạ, **cổng root bằng mã PIN** cho Termux/adb shell |
| `modules/root_guard` | **Root Guard** – module: quét module trước khi cài, cách ly module mới/đổi mã, kiểm tra boot/vbmeta/KPM/script ẩn, lệnh `rguard`, bài thử `rguard test kpm / redteam / su`, logo khởi động hiện trạng thái thật, đồng bộ độ sáng khi tắt máy |
| `modules/clean_root_traces` | Dùng NoMount ẩn `Android/data`, `obb` của app root khỏi app khác |
| `modules/rg_bootanim` | Khung module animation khởi động/tắt máy tiếng Việt (ảnh phải tự dựng, xem dưới) |
| `tools/` | Mã nguồn `rgsplash` (vẽ trạng thái lên ảnh splash), `rgsut` (bài thử cổng root), script dựng animation |

## Dựng

```sh
# KPM: cần mã nguồn KernelPatch và Arm GNU Toolchain 12.2.rel1 (aarch64-none-elf) trong PATH
cd kpm/rootguardk && make KP_DIR=/đường/dẫn/KernelPatch

# Module: cần python3, Pillow, zip, ziglang (pip install ziglang)
./build.sh
```

**Không kèm ảnh logo hãng.** Logo REDMAGIC thuộc về Nubia nên kho này không chứa ảnh nào lấy từ máy.
Tự dựng từ file **gốc trên máy bạn**:

```sh
# Ảnh nền splash: khung logo từ bootanimation.zip gốc + bản sao lưu phân vùng splash của bạn
python3 tools/rgsplash/make_base.py <khung_logo.png> <splash_backup.img>   # -> splash_base.bmp, chép vào modules/root_guard/bin/
# Animation: giải nén bootanimation.zip / shutdownanimation.zip gốc rồi
python3 tools/bootanim/mk.py   <thư_mục_bootanimation_gốc>   <thư_mục_ra>
python3 tools/bootanim/mksd.py <thư_mục_shutdownanimation_gốc> <thư_mục_ra>
```
**🧪 BETA – Không cần tự dựng nữa (từ v2.8):** trên Red Magic 5G/5S, cài module xong gõ `rguard splash tao` (khi cổng
root đang mở). Root Guard lấy chính ảnh splash gốc của máy bạn làm nền, lưu bản gốc, rồi vẽ trạng thái vào vùng trống
dưới logo. Không cần PC, và file phát hành không chứa logo hãng. Trả lại logo gốc: `rguard splash restore`.
Đây là bản beta: đã thử trên bản sao phân vùng splash (tạo nền → ghi → trả lại giống hệt từng byte), chưa thử trên
máy thật. Nếu bạn thử, hãy báo kết quả trong Issue (kèm `rguard splash why` và ảnh chụp logo lúc khởi động).
Cách dựng tay ở trên chỉ cần nếu bạn muốn nền khác (khung từ bootanimation).

Thiếu ảnh nền thì Root Guard chỉ bỏ qua tính năng logo, phần còn lại vẫn chạy.
Tính năng splash ghi thẳng vào phân vùng `splash` (định dạng DDPH của Nubia) – **chỉ dùng trên đúng máy đó** và luôn giữ bản sao lưu.

## Dùng nhanh

* **Nạp thử trước, cài hẳn sau** – nhất là trên máy/kernel khác NX659J:
  1. **APatch › KPModule › + › Load**: nạp tạm, khởi động lại là mất. Máy treo/lỗi thì chỉ cần khởi động lại.
  2. Dùng thử, chạy `rguard test kpm` / `rguard test su`; xem `rguard kpm log` không có lỗi.
  3. Ổn rồi mới **APatch › KPModule › + › Install** (tự nạp mỗi lần khởi động).
* Ô **Control** của RootGuardK: `maint` (mở bảo trì 15 phút trước khi cập nhật APatch/cài KPM/module Root Guard), `seal`,
  `su <PIN> [phút]` (mở cổng root cho Termux), `dong` (đóng cổng), `lock`/`unlock`, `reset`, để trống = trạng thái.
* **WebUI**: APatch › APModule › chạm vào thẻ Root Guard – mở/đóng cổng bằng bàn phím số riêng, PIN hiện thành chấm. Hướng dẫn đầy đủ: [Cổng root có mật khẩu](#cổng-root-có-mật-khẩu-termux--adb-shell).
* **Mã dùng một lần (TOTP)**: `rguard sugate totp` rồi thêm khoá vào app xác thực (Aegis…). Chọn cách mở:
  `rguard sugate mode pin|totp|pin+totp`. Mã đổi sau 30 giây, không dùng lại được – quay màn hình cũng vô dụng.
* Trong Termux: `rguard help`, `rguard check`, `rguard test kpm`, `rguard sugate setup`.
* Lệnh `rguard` nằm trong `/data/adb/ap/bin`, `sudo` của Termux không tìm tới đó. Tạo lệnh tắt một lần:
  ```sh
  echo "alias rguard='sudo /system/bin/sh /data/adb/modules/root_guard/bin/rg'" >> ~/.bashrc && source ~/.bashrc
  ```
  Sau đó gõ `rguard test su`… khi cổng root đang mở (không cần thêm `sudo`).

## Cổng root có mật khẩu (Termux / adb shell)

Khi bật, Termux và `adb shell` **không có root** cho tới khi bạn mở cổng. Các app đã được cấp root trong APatch
(MT Manager, Swift Backup…) **không bị ảnh hưởng**. Mọi thao tác nằm trong **WebUI**: APatch › APModule ›
**chạm vào thẻ Root Guard**.

Lúc cài module bạn chọn một trong hai chế độ (bấm phím âm lượng):

| Chế độ | Mở cổng bằng | Hợp với |
|---|---|---|
| **Đơn giản** (Âm lượng +) | PIN | Chống người cầm máy mở Termux gõ `su` |
| **Bảo mật cao** (Âm lượng −) | PIN **+** mã 6 số từ app Aegis | Chống cả khi bị **quay màn hình** – mã đổi sau 30 giây, không dùng lại được |

Đổi chế độ sau này: WebUI › ⚙ › **Chế độ**. Mọi thay đổi cài đặt cần **mở bảo trì** trước:
APatch › KPModule › RootGuardK › **Điều khiển** › gõ `maint` (xong thì gõ `seal`).

### Đặt PIN

WebUI › ⚙ › **Đặt PIN** › nhập PIN (6–64 số) › nhập lại › **Lưu PIN**.
PIN được lưu dạng PBKDF2-SHA256 có salt; sai 5 lần khoá 5 phút, sai 10 lần khoá tới lần khởi động sau.

### Bảo mật cao với Aegis

**1. Cài Aegis Authenticator** – miễn phí, mã nguồn mở, tự chặn chụp/quay màn hình. Chỉ tải từ nguồn chính thức
(nhà phát triển **Beem Development**):

* F-Droid: <https://f-droid.org/packages/com.beemdevelopment.aegis/>
* Google Play: <https://play.google.com/store/apps/details?id=com.beemdevelopment.aegis>
* GitHub: <https://github.com/beemdevelopment/Aegis/releases>

**2. Mở Aegis lần đầu** – đặt **mật khẩu kho** (mật khẩu mới, chỉ để mở Aegis – **khác** PIN Root Guard) và bật
mở khoá bằng vân tay nếu muốn. Nên bật thêm *Sao lưu tự động* trong Cài đặt của Aegis.

**3. Thêm khoá Root Guard vào Aegis** (đang mở bảo trì, **không chụp/quay màn hình** ở bước này):
WebUI › ⚙ › **Mã dùng một lần (Aegis)** › **Tạo khoá** › bấm **Mở Aegis** (mục Root Guard được điền sẵn, bấm
*Lưu*) – hoặc **Sao chép** rồi trong Aegis: **+** › *Nhập thủ công* › dán vào ô **Bí mật**
(TOTP · SHA1 · 6 chữ số · 30 giây – đều là mặc định).

**4. Xác nhận** – quay lại WebUI, nhập mã 6 số Aegis đang hiện › **Xác nhận**. Chế độ Bảo mật cao chỉ được bật khi
mã khớp, nên dán sai khoá cũng không tự khoá mình ở ngoài. Xong gõ `seal` trong Điều khiển.

**Mở cổng hằng ngày:** WebUI › nhập **PIN** › *Tiếp* › sang Aegis xem mã (trang WebUI có thể bị đóng – không sao,
KPM nhớ “PIN đã đúng” trong 2 phút) › mở lại thẻ Root Guard › nhập **mã 6 số** › cổng mở.
Cũng có thể gõ một lần trong ô Điều khiển: `su <PIN> <mã 6 số> [phút]`.

**Kiểm chứng:** `rguard test sugate` diễn tập 8 đòn tấn công vào cổng (gọi thẳng KPM từ Termux, mã sai,
thiếu PIN, dùng lại mã, đọc tệp khoá, đọc kho Aegis…) và kiểm tra kho Aegis đã mã hoá chưa.

**Bảo vệ bộ nhớ Aegis và app nhạy cảm:** WebUI › ⚙ › **Bảo vệ bộ nhớ app** › bật cho Aegis, app ngân hàng, ví,
VNeID… (cần bảo trì, tối đa 16 app). RootGuardK chặn mọi tiến trình khác – **kể cả app có root** – ptrace, đọc/ghi
`/proc/<pid>/mem` và `process_vm_readv/writev` vào các app đó. Kiểm chứng: `rguard test protect` (mở app cần
thử trước).

Mất Aegis, quên PIN hay mất hết dữ liệu: xem [Hỏi đáp khi mất mã](#hỏi-đáp-khi-mất-mã) – bạn luôn tự lấy lại được.

## Hỏi đáp khi mất mã

> **Không ai lấy lại mật khẩu giúp bạn được – kể cả tác giả.** Root Guard không có mật khẩu chủ, không có cửa sau,
> không gửi gì lên mạng: PIN chỉ lưu dạng băm, khoá Aegis chỉ nằm trên máy bạn. Vì vậy **đừng hỏi ai PIN/mã, và đừng
> đưa PIN/mã cho ai** tự xưng "hỗ trợ". Tin tốt: mọi trường hợp dưới đây bạn đều **tự làm được trên máy**, vì ô
> **Điều khiển** của APatch (cần superkey/APatch) luôn mở được cổng mà không cần PIN hay Aegis.

**Quên PIN**
1. APatch › KPModule › RootGuardK › **Điều khiển** › gõ `maint`.
2. Nếu đang bị khoá vì nhập sai: gõ thêm `unlock` (khoá 10 lần sai thì khởi động lại máy là hết).
3. WebUI Root Guard › ⚙ › **Đổi PIN** – đặt PIN mới, không cần PIN cũ.
4. Gõ `seal`.

**Mất Aegis** (gỡ app, reset máy, đổi điện thoại)
* Có file sao lưu Aegis (bật *Sao lưu tự động* lên Google Drive): cài lại Aegis › **Nhập** file › nhập mật khẩu kho.
  Mã Root Guard trở lại như cũ.
* Không có sao lưu: gõ `maint` như trên › WebUI › ⚙ › **Tạo khoá** mới và thêm vào Aegis (hoặc tạm chọn **Chế độ** ›
  *Đơn giản* – chỉ PIN) › `seal`.

**Mất toàn bộ dữ liệu** (khôi phục cài đặt gốc)
* Cấu hình Root Guard nằm trong `/data/adb` nên mất cùng – **không còn cổng nào khoá bạn**. APatch nằm trong boot nên
  vẫn còn: cài lại app APatch, nhập superkey, rồi cài lại KPM (Load thử trước) và module, đặt PIN mới.

**Thứ duy nhất không ai cứu được: superkey APatch.** Ghi nó ra giấy, cất cùng mật khẩu kho Aegis. Có hai thứ đó
(và tài khoản Google giữ bản sao lưu Aegis) là khôi phục được mọi thứ còn lại.

## Ảnh demo

Chạy thật trên Red Magic 5G (NX659J), RootGuardK 0.11.0 + Root Guard v2.7.1.

<p align="center"><img src="assets/demo/webui_open.png" width="420" alt="WebUI Root Guard: cổng root đang mở"></p>

<p align="center"><img src="assets/demo/test_sugate.png" width="720" alt="rguard test sugate: 7 đòn bị chặn"></p>

<p align="center"><img src="assets/demo/test_su_protect_kpm.png" width="720" alt="rguard test su, protect, kpm"></p>

<p align="center"><img src="assets/demo/duck_native_root.png" width="720" alt="Duck Detector: Native Root dưới ngưỡng"></p>

Duck Detector vẫn báo đỏ Bootloader, SELinux và TEE: đó là do bootloader đã mở khoá và chính APatch,
Root Guard không che giấu (và không giả mạo) những dấu hiệu này.

## Mô hình bảo mật

Chi tiết: [THREAT_MODEL.md](THREAT_MODEL.md).

**Root Guard KHÔNG chống được** (nói thẳng để bạn tự phòng):
* Người cầm máy có bootloader mở khoá (`fastboot boot` ảnh khác là qua hết), hoặc người biết superkey.
* Cổng sạc / máy tính độc khi **Gỡ lỗi USB đang bật** và đã bấm "Cho phép": chỉ root bị chặn, còn cài app, chụp màn
  hình, đọc `/sdcard` qua ADB thì không. → Tắt Gỡ lỗi USB khi không dùng, dùng cục sạc của mình.
* Thiết bị USB giả bàn phím (BadUSB), lỗi trong nhân hay driver – chỉ bản vá của hãng xử lý được.
* Mã độc đã có root chạy trước khi KPM được nạp. Máy **không có KPM** (Magisk, KernelSU) chỉ có lớp quét/cảnh báo,
  không có lớp chặn.

Mã nguồn công khai không làm yếu bảo vệ: bí mật nằm ở **superkey của APatch** và **mã PIN** (lưu dạng PBKDF2-SHA256
có salt trong thư mục được khoá), không nằm ở mã. Dùng PIN dài, trộn chữ và số.

Không hỗ trợ: giả mạo trạng thái khoá bootloader/attestation, keybox rò rỉ, vượt phần mềm quản lý máy của người khác.

## Nguồn gốc và ghi công

* **Ý tưởng, yêu cầu, thử nghiệm trên máy thật:** [kduyxqlc](https://github.com/kduyxqlc).
* **Viết mã và tài liệu:** phần lớn được viết với sự hỗ trợ của **Claude** (trợ lý AI của Anthropic), theo yêu cầu
  và kết quả thử nghiệm của tác giả.
* Dự án **chưa được chuyên gia bảo mật độc lập kiểm tra** và có thể còn sai sót. Xem [THREAT_MODEL.md](THREAT_MODEL.md)
  để biết dự án bảo vệ được gì, không bảo vệ được gì và các điểm yếu đã biết.

## Đóng góp

Issue và pull request đều được chào đón: báo lỗi trên máy/kernel khác (kèm `rguard kpm log` và phiên bản APatch),
giảm việc chạy nền, chuyển thêm tính năng vào nhân, dịch README.

## Logo

Logo Root Guard (`assets/logo.svg`, `assets/banner.svg`) là thiết kế gốc của dự án: một chiếc khiên với ổ khoá,
rễ cây toả ra như mạch điện – "root" được canh giữ. Dùng chung giấy phép GPL-3.0 với mã nguồn.

## Giấy phép

GPL-3.0 – xem `LICENSE`. RootGuardK dựng trên API của [KernelPatch](https://github.com/bmax121/KernelPatch) / [APatch](https://github.com/bmax121/APatch).

---

### English summary

Root Guard is a hardening kit for **APatch**-rooted Android devices: a kernel module (KPM) that blocks APatch manager UID
impersonation, ptrace/memory writes to zygote and the manager, writes to KernelPatch files and boot partitions outside a
maintenance window, foreign kernel modules, and gates `su` for Termux/adb shell behind a PIN; plus companion modules for
module scanning, self-tests and a real-status boot splash. Developed on a Red Magic 5G (kernel 4.19). Messages and docs are
mainly in Vietnamese; contributions and testing on other devices are welcome. GPL-3.0.

Ideas, requirements and on-device testing by kduyxqlc; most code and docs were written with the help of Claude (Anthropic's AI assistant). Not independently audited — see THREAT_MODEL.md for scope and known weaknesses.
