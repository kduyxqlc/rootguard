<p align="center"><img src="assets/logo.png" alt="Root Guard" width="160"></p>

<h1 align="center">Root Guard</h1>

<p align="center"><b>Lớp bảo vệ cho máy Android root bằng APatch: KPM chạy trong nhân và module cảnh báo sớm.</b></p>

<p align="center">
<a href="https://github.com/kduyxqlc/rootguard/releases/latest"><b>Tải bản mới</b></a> ·
<a href="docs/commands.md"><b>Lệnh điều khiển</b></a> ·
<a href="THREAT_MODEL.md"><b>Mô hình bảo mật</b></a> ·
<a href="docs/rescue.md"><b>Lối thoát</b></a>
</p>

<p align="center">
<a href="https://github.com/kduyxqlc/rootguard/actions/workflows/release.yml"><img src="https://github.com/kduyxqlc/rootguard/actions/workflows/release.yml/badge.svg" alt="build"></a>
<a href="https://github.com/kduyxqlc/rootguard/releases/latest"><img src="https://img.shields.io/github/v/release/kduyxqlc/rootguard?label=release" alt="release"></a>
<img src="https://img.shields.io/badge/APatch-KPM-orange" alt="APatch KPM">
<img src="https://img.shields.io/badge/Android-ARM64-3DDC84?logo=android&logoColor=white" alt="Android ARM64">
<a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="GPL-3.0"></a>
</p>

<p align="center"><b>Tiếng Việt</b> · <a href="#english-summary">English</a></p>

> **Vì sao có Root Guard?**
>
> Root mở cửa cho bạn, nhưng cũng mở cửa cho mọi script, module và app bạn lỡ tin. Một dòng lệnh "tối ưu pin" chạy bằng
> root có thể đọc dữ liệu app ngân hàng, cài khoá ADB lạ hay sửa phân vùng boot mà bạn không hề hay biết.
>
> **Root Guard giúp bạn thấy và chặn những thay đổi đó**: khoá các vùng sống còn trong nhân, đặt mật khẩu cho cổng root,
> và báo ngay khi máy có điều khác so với mốc bạn đã xác nhận. Bạn vẫn là người quyết định.

Thử trên **Red Magic 5G (NX659J)**, Android 11, kernel 4.19, APatch 11307.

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

## Cách hoạt động

```mermaid
flowchart LR
    subgraph U[Không gian người dùng]
        T[Termux / adb shell]
        A[App và module có root]
        M[Module Root Guard<br/>rguard check · scan · run]
    end
    subgraph K[Nhân Linux]
        G{{RootGuardK<br/>KPM}}
        B[(boot · KPM · APatch<br/>mốc so sánh)]
        P[(Bộ nhớ app<br/>được bảo vệ)]
    end
    T -- "su: cần PIN / mã Aegis" --> G
    A -- "ghi, đọc trộm" --> G
    G -. "chặn ngoài giờ bảo trì" .-> B
    G -. "chặn" .-> P
    M -- "so với mốc" --> N[🔔 Thông báo khi có thay đổi lạ]
```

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
5. Dùng lệnh theo thứ tự dưới đây. Termux nên tải từ [GitHub](https://github.com/termux/termux-app/releases) hoặc
   F-Droid. Chi tiết: ⌨️ **[Lệnh điều khiển](docs/commands.md)**.

```mermaid
flowchart LR
    A["🔧 maint<br/>(khi cần thay đổi)"] --> B["🔐 Mở cổng root<br/>(WebUI)"] --> C["⌨️ Termux<br/>rguard …"] --> D["🔒 dong + seal"]
```

## Cấu trúc

```text
rootguard/
├── kpm/rootguardk/        # RootGuardK: KPM chạy trong nhân (C)
├── modules/root_guard/    # module: bin/rg (lệnh rguard), WebUI, script khởi động
│   └── bin/rules.txt      # luật quét module và script
├── tools/                 # công cụ phụ (tạo PIN, logo khởi động…)
├── docs/                  # hướng dẫn chi tiết (tiếng Việt)
├── update/                # thông tin cập nhật cho nút Cập nhật của APatch
├── .github/workflows/     # GitHub Actions dựng KPM + module, kèm chứng thực nguồn gốc
├── THREAT_MODEL.md        # làm được / không làm được, các mối đe doạ
└── build.sh               # tự dựng trên Linux
```

## Ảnh demo

Ảnh chụp màn hình thật trên Red Magic 5G, RootGuardK 0.12.0 (đã che vài mã định danh của máy).

<p align="center">
<img src="assets/demo/webui_closed.png" width="300" alt="WebUI: cổng root đóng, nhập PIN (bước 1/2)">
<img src="assets/demo/webui_open.png" width="300" alt="WebUI: cổng root đang mở">
</p>
<p align="center"><sub>WebUI: nhập PIN mở cổng root · cổng đang mở</sub></p>
<p align="center">
<img src="assets/demo/test_kpm_su_protect_real.png" width="380" alt="rguard test kpm 8/8, su, protect">
<img src="assets/demo/test_canhbao_real.png" width="380" alt="rguard test canhbao: 13/13">
</p>
<p align="center"><sub>Diễn tập: lớp chặn của KPM, cổng root, bảo vệ bộ nhớ · cảnh báo sớm</sub></p>
<p align="center"><img src="assets/demo/notify_real.png" width="460" alt="Thông báo cảnh báo sớm của Root Guard sau khi khởi động"></p>
<p align="center"><sub>Thông báo tự bật sau khi khởi động khi có cảnh báo mới</sub></p>

## Ủng hộ tác giả

Nếu thấy hữu ích, mời tác giả một ly cà phê qua VietQR:

<p align="center"><img src="assets/donate.png" width="220" alt="VietQR: NGUYEN KHUONG DUY"></p>

> Tác giả **không bao giờ** nhắn tin xin tiền riêng hay xin PIN, superkey, mã của bạn.

## Ghi công

Ý tưởng và thử nghiệm: [kduyxqlc](https://github.com/kduyxqlc). Phần lớn mã được viết với sự hỗ trợ của **Claude**
(Anthropic). Giấy phép **GPL-3.0**, dựng trên [KernelPatch](https://github.com/bmax121/KernelPatch) /
[APatch](https://github.com/bmax121/APatch). Issue và pull request đều được chào đón.

---

<a id="english-summary"></a>**English summary:** Root Guard hardens APatch-rooted Android: a KPM gates `su` for Termux/adb behind a PIN or PIN + TOTP,
protects chosen apps' memory even from root, locks boot/KernelPatch files outside a maintenance window; a module scans
modules/scripts and warns about risky permission changes. It does not protect against superkey holders, physical access,
authorized ADB, malicious Zygisk modules or non-root trojans. Docs are in Vietnamese ([docs/](docs/)). Not independently
audited. GPL-3.0.
