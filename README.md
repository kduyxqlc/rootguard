<p align="center"><img src="assets/banner.png" alt="Root Guard" width="100%"></p>

# Root Guard

Bộ công cụ bảo vệ máy Android root bằng **APatch**, gồm **RootGuardK** (KPM chạy trong nhân) và module **Root Guard**.
Thử trên **Red Magic 5G (NX659J)**, Android 11, kernel 4.19, APatch 11307. *English summary at the bottom.*

> ⚠️ Dự án cá nhân, chưa được kiểm định độc lập, **không kèm bảo hành**: bạn tự chịu trách nhiệm với máy và dữ liệu
> của mình. Luôn **Load (nạp thử) KPM trước khi Install**, sao lưu dữ liệu, và đọc trước
> 🆘 [Lối thoát khi máy không khởi động được](docs/rescue.md).

> 📱 **Không chỉ Red Magic:** máy ARM64 chạy APatch, hoặc trình root khác có hỗ trợ KPM (như SukiSU-Ultra), đều có thể
> thử. Hãy **Load thử trước** và báo kết quả, mọi máy đều được chào đón →
> [Dùng trên máy khác](docs/build.md#dùng-trên-máy-khác).

## Tài liệu

🆘 [Lối thoát khi máy treo](docs/rescue.md) · 🔐 [Cổng root](docs/root-gate.md) · 📲 [Cài Aegis](docs/aegis.md) · ⌨️ [Lệnh điều khiển](docs/commands.md) ·
🔑 [Khi mất mã](docs/lost-codes.md) · 🛡️ [Mô hình bảo mật](THREAT_MODEL.md) · 📜 [Lịch sử vá](docs/changelog.md) ·
🛠️ [Tự dựng](docs/build.md)

## Làm được gì

* 🔐 **Cổng root có mật khẩu** cho Termux và `adb shell` (PIN, hoặc PIN + mã Aegis). Các app root khác không bị ảnh hưởng.
* 🧠 **Bảo vệ bộ nhớ app** (Aegis, ngân hàng…), chặn cả từ app có root.
* 🧱 **Khoá boot, KPM và APatch** ngoài giờ bảo trì; chặn giả danh APatch.
* 🔍 **Quét module và script** trước khi cài/chạy (`rguard run` quét rồi mới chạy), cách ly module lạ.
* 🚨 **Cảnh báo sớm** bằng thông báo khi có quyền Trợ năng, thông báo, lớp phủ mới, bàn phím mới, module LSPosed/Zygisk
  mới, app quản trị thiết bị, VPN/DNS lạ, khoá ADB mới, chứng chỉ CA lạ.
* 🧪 **Tự kiểm chứng** bằng các bài diễn tập `rguard test …`.

## KHÔNG làm được gì

Người hoặc app **biết superkey**; người **cầm máy** (bootloader mở khoá, EDL/BROM, recovery); **ADB** đã được cho phép;
**module Zygisk độc**; trojan **không cần root** (chỉ cảnh báo); máy **không có KPM** (chỉ quét và cảnh báo).
Chi tiết và cách tự phòng: [Mô hình bảo mật](THREAT_MODEL.md), riêng script `.sh`:
[Mối đe doạ từ script](THREAT_MODEL.md#mối-đe-doạ-từ-script-sh), các loại tệp khác (`.kpm`, `.img`, `.apk`, `.py`, link dán lệnh…):
[Các loại tệp và đường lây khác](THREAT_MODEL.md#các-loại-tệp-và-đường-lây-khác-tương-tự-sh).

## Cài đặt

1. Tải ở [Releases](https://github.com/kduyxqlc/rootguard/releases).
2. **KPM**: APatch › KPModule › **Load** để thử, ổn rồi mới **Install**.
3. **Module**: APatch › APModule › cài `root_guard_*.zip`.
4. Mở cổng và cài đặt trong WebUI: APatch › APModule › chạm vào thẻ Root Guard ([hướng dẫn](docs/root-gate.md)).
5. Dùng lệnh theo thứ tự: **`maint`** (ô Điều khiển của RootGuardK, khi cần thay đổi) › **mở cổng root** (WebUI) ›
   **Termux** (`rguard check`…) › xong thì `dong` và `seal`. Termux nên tải từ
   [GitHub](https://github.com/termux/termux-app/releases) hoặc F-Droid. Chi tiết: ⌨️ **[Lệnh điều khiển](docs/commands.md)**.

## Ảnh demo

Ảnh chụp màn hình thật trên Red Magic 5G, RootGuardK 0.12.0 (đã che vài mã định danh của máy).

<p align="center">
<img src="assets/demo/webui_closed.png" width="300" alt="WebUI: cổng root đóng, nhập PIN (bước 1/2)">
<img src="assets/demo/webui_open.png" width="300" alt="WebUI: cổng root đang mở">
</p>
<p align="center">
<img src="assets/demo/test_kpm_su_protect_real.png" width="380" alt="rguard test kpm 8/8, su, protect">
<img src="assets/demo/test_canhbao_real.png" width="380" alt="rguard test canhbao: 13/13">
</p>
<p align="center"><img src="assets/demo/notify_real.png" width="460" alt="Thông báo cảnh báo sớm của Root Guard sau khi khởi động"></p>

## Ủng hộ tác giả

Nếu thấy hữu ích, mời tác giả một ly cà phê qua VietQR:

<p align="center"><img src="assets/donate.png" width="220" alt="VietQR: NGUYEN KHUONG DUY"></p>

> Tác giả **không bao giờ** nhắn tin xin tiền riêng hay xin PIN, superkey, mã của bạn.

## Ghi công

Ý tưởng và thử nghiệm: [kduyxqlc](https://github.com/kduyxqlc). Phần lớn mã được viết với sự hỗ trợ của **Claude**
(Anthropic). Giấy phép **GPL-3.0**, dựng trên [KernelPatch](https://github.com/bmax121/KernelPatch) /
[APatch](https://github.com/bmax121/APatch). Issue và pull request đều được chào đón.

---

**English summary:** Root Guard hardens APatch-rooted Android: a KPM gates `su` for Termux/adb behind a PIN or PIN + TOTP,
protects chosen apps' memory even from root, locks boot/KernelPatch files outside a maintenance window; a module scans
modules/scripts and warns about risky permission changes. It does not protect against superkey holders, physical access,
authorized ADB, malicious Zygisk modules or non-root trojans. Docs are in Vietnamese ([docs/](docs/)). Not independently
audited. GPL-3.0.
