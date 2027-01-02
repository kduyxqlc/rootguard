<p align="center"><img src="assets/logo.png" alt="Root Guard" width="160"></p>

<h1 align="center">Root Guard</h1>

<p align="center"><b>Bảo vệ máy Android root bằng SukiSU Nova hoặc APatch: khoá trong nhân, cảnh báo sớm,<br>và bộ công cụ root bấm nút là dùng.</b></p>

<p align="center"><img src="docs/screenshots/preview.jpg" width="720" alt="App Root Guard: Trang chủ, Nút nổi, Phân vùng, Gói lệnh"></p>

<p align="center">
<a href="https://github.com/kduyxqlc/rootguard/releases/latest"><b>Tải bản mới</b></a> ·
<a href="#tài-liệu"><b>Tài liệu</b></a> ·
<a href="#cài-đặt"><b>Cài đặt</b></a> ·
<a href="#bản-xem-trước"><b>Ảnh</b></a> ·
<a href="#ủng-hộ-tác-giả"><b>Ủng hộ</b></a>
</p>

<p align="center">
<a href="https://github.com/kduyxqlc/rootguard/actions/workflows/release.yml"><img src="https://github.com/kduyxqlc/rootguard/actions/workflows/release.yml/badge.svg?branch=main" alt="build"></a>
<a href="https://github.com/kduyxqlc/rootguard/releases/latest"><img src="https://img.shields.io/github/v/release/kduyxqlc/rootguard?label=release" alt="release"></a>
<a href="https://github.com/SukiSU-Nova/SukiSU-Nova"><img src="https://img.shields.io/badge/SukiSU%20Nova-KPM-orange" alt="SukiSU Nova KPM"></a>
<a href="https://github.com/bmax121/APatch"><img src="https://img.shields.io/badge/APatch-KPM-orange" alt="APatch KPM"></a>
<a href="docs/build.md#dùng-trên-máy-khác"><img src="https://img.shields.io/badge/Android-ARM64-3DDC84?logo=android&logoColor=white" alt="Android ARM64"></a>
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

## Máy nào chạy được

**Trình quản lý root:**

* ✅ **SukiSU Nova** (3.0.0) và **APatch** (11307): đủ chức năng, đã chạy trên máy thật. SukiSU Nova cần nhân có bật KPM và module Root Guard từ 2.53 (bản v0.48.0 trở về trước chưa hỗ trợ).
* 🧪 **SukiSU-Ultra**, ReSukiSU: cùng cách làm với SukiSU Nova, chưa ai thử.
* ⚠️ **KernelSU gốc, KernelSU Next, Magisk**: không có KPM nên [thiếu phần khoá trong nhân](#khong-kpm).

**Máy:**

* ✅ **Máy thật:** Red Magic 5G (NX659J), Android 11, kernel 4.19, với APatch và với SukiSU Nova.
* 🧪 **Đạt trong máy ảo:** toàn bộ Red Magic từ Mars đến 12 Pro và nhiều máy Redmi, Poco, OnePlus, realme, Legion, ROG → [xem danh sách](docs/compat.md#đã-đạt-trong-máy-ảo)
* ❔ **Chưa thử được:** Samsung, vivo, một số máy MediaTek, nubia Neo 2, Neo 5, Neo 5 GT… → [xem máy nào, vì sao](docs/compat.md#chưa-thử-được-và-vì-sao)

Có máy trong danh sách 🧪? Làm theo thẻ **RootGuardK mới** trong app, thử, rồi bấm **Gửi kết quả** để máy đó lên ✅.

<a name="gui-nhan"></a>

## Gửi nhân của máy để được hỗ trợ

Máy bạn chưa có ở trên, hoặc còn 🧪? Gửi nhân gốc để dự án thử trong máy ảo trước, **bạn chưa phải nạp gì**. App soạn sẵn bài, làm khoảng 3 phút:

<p align="center">
<img src="docs/screenshots/gui-nhan-1.png" width="270" alt="Bước 1: vào Cài đặt. Bước 2: ở thẻ RootGuardK bấm Lấy nhân gốc">
<img src="docs/screenshots/gui-nhan-2.png" width="270" alt="Bước 3: thấy dòng xanh không còn superkey thì bấm Tạo bài hỗ trợ">
<img src="docs/screenshots/gui-nhan-3.png" width="270" alt="Bước 4: đính kèm tệp trong Download/RootGuard_kernel. Bước 5: đọc lại rồi gửi">
</p>

Chưa cài app thì [tạo bài ở đây](https://github.com/kduyxqlc/rootguard/issues/new?template=ho-tro-may.yml) và dán link ROM gốc.

> 🔑 **Bài đăng là công khai. Đừng đăng `boot.img` tự lấy khi máy đang dùng APatch:** superkey nằm trong đó, ai tải về cũng đọc được. Nút **Lấy nhân gốc** đã gỡ phần này.

> ⚠️ Dự án cá nhân, chưa được kiểm định độc lập, **không kèm bảo hành**: bạn tự chịu trách nhiệm với máy và dữ liệu
> của mình. Luôn **Load (nạp thử) KPM trước khi Install**, sao lưu dữ liệu, và đọc trước
> 🆘 [Lối thoát khi máy không khởi động được](docs/rescue.md).

<a name="khong-kpm"></a>

> 📱 **Không chỉ Red Magic:** máy ARM64 chạy SukiSU Nova (nhân có KPM) hoặc APatch đều có thể thử. Máy chưa có trong mục trên: hãy cân nhắc, sao lưu, **Load thử trước**, tốt hay xấu cũng gửi kết quả giúp →
> [Trước khi thử và cách giúp](docs/compat.md#trước-khi-thử-hãy-cân-nhắc).
>
> **Máy không có KPM** (Magisk, KernelSU gốc…) vẫn cài được module Root Guard, chỉ **không đủ chức năng**:
> * ✅ Vẫn có: quét module/script, `rguard run`, cách ly module lạ, cảnh báo sớm và thông báo, các lệnh `rguard check`,
>   **quét virus** (YARA, mã băm, ClamAV tuỳ chọn), tường lửa theo app, theo dõi camera/micro, app Root Guard (cấp root cho app
>   trong trình root đang dùng).
> * ❌ Không có: cổng root có PIN, bảo vệ bộ nhớ app, khoá boot/KPM/mốc trong nhân, diễn tập `rguard test kpm` (những phần cần
>   RootGuardK).

## Tài liệu

🆘 [Lối thoát khi máy treo](docs/rescue.md) · 🔐 [Cổng root](docs/root-gate.md) · ⌨️ [Lệnh điều khiển](docs/commands.md) ·
🔑 [Khi mất mã](docs/lost-codes.md) · 🛡️ [Mô hình bảo mật](THREAT_MODEL.md) · 📜 [Lịch sử vá](docs/changelog.md) ·
🛠️ [Tự dựng](docs/build.md) · 📱 [App Root Guard](docs/app.md) · 🦠 [Quét virus](docs/virus-scan.md) ·
🧰 [Công cụ trong app](docs/tools.md)

## Làm được gì

* 🔐 **Cổng root có mật khẩu** cho Termux và `adb shell` (PIN, hoặc PIN + mã 6 số từ app xác thực). Các app root khác không bị ảnh hưởng.
* 🧠 **Bảo vệ bộ nhớ app** do bạn chọn (app xác thực, ví, ngân hàng…, tối đa 16 app): khi app đang chạy, mã OTP, mật khẩu,
  khoá đã giải mã nằm trong bộ nhớ. RootGuardK chặn **mọi tiến trình khác, kể cả app và module có root**, đọc hay sửa
  vùng nhớ đó (`/proc/<pid>/mem`, `ptrace`, `process_vm_readv/writev`). Bật trong app (Cài đặt) hoặc `rguard protect add <gói>`,
  kiểm chứng bằng `rguard test protect`. Không che được tệp dữ liệu trên bộ nhớ trong và module Zygisk chạy *bên trong*
  app ([chi tiết](docs/root-gate.md#bảo-vệ-bộ-nhớ-app)).
* 🧱 **Khoá boot, KPM và trình quản lý root** ngoài giờ bảo trì; chặn app giả danh SukiSU, APatch.
* 🔍 **Quét module và script** trước khi cài/chạy (`rguard run` quét rồi mới chạy), cách ly module lạ.
* 🚨 **Cảnh báo sớm** bằng thông báo khi có quyền Trợ năng, thông báo, lớp phủ mới, bàn phím mới, module LSPosed/Zygisk
  mới, app quản trị thiết bị, VPN/DNS lạ, khoá ADB mới, chứng chỉ CA lạ.
* 🧪 **Tự kiểm chứng** bằng các bài diễn tập `rguard test …`.
* 🔄 **Cập nhật trong app**: cài bản mới của app và module (đối chiếu SHA256, không tự khởi động lại); RootGuardK chỉ tải về, bạn tự Load.
* 🌐 **Tiếng Việt / English** cho app, `rguard`, WebUI (theo máy, đổi bằng `rguard lang`).

**Công cụ, mở từ nút nổi trong app** ([chi tiết](docs/tools.md)):

* 📱 **Thông tin máy**: chip, từng cụm nhân, RAM, độ mòn chip nhớ, màn hình, pin, cảm biến; bootloader khoá hay mở, cờ vbmeta.
* 🎨 **Phân vùng**: tô màu theo mức nguy hiểm, ghi rõ nạp sai thì máy ra sao; sao lưu, xuất, nạp tệp.
  ⚠️ Nạp phân vùng chưa thử trên máy thật, bạn tự chịu trách nhiệm.
* 📦 **Gói lệnh**: 22 gói cho terminal (ssh, rsync, 7zip, tmux, strace…), chọn nhiều rồi cài một lượt, kiểm SHA256 trước khi cài
  ([danh sách](docs/packages.md)).
* ⌨️ **Terminal root**: nhiều phiên, 12 giao diện kiểu iOS jailbreak (của [NewTerm](https://github.com/hbang/NewTerm)), 7 kiểu phông đủ chữ Việt, tìm chữ, cài phông riêng
* 🧰 **Và**: tệp root, nhật ký máy, quản lý app, tường lửa theo app, tiến trình nền, đo giật,
  kiểm tra app và APK, tra lỗi.

## Cách hoạt động

```text
Termux / adb shell
 └─ su ─▶ cổng PIN + mã 6 số

App, module có root
 └─▶ RootGuardK (trong nhân)
      ├─ chặn ghi boot, KPM,
      │  SukiSU / APatch
      ├─ chặn đọc trộm bộ nhớ
      │  app được bảo vệ
      └─ khoá mốc ngoài giờ bảo trì

Root Guard (module)
 ├─ quét module, script
 └─ so máy với mốc
      └─ có gì lạ ─▶ 🔔 báo ngay
```

## KHÔNG làm được gì

* **Không phải phần mềm diệt virus chuyên dụng**: Root Guard soát dấu hiệu nguy hiểm theo luật (script, module, cấu hình
  máy). Có thêm **quét virus thử nghiệm** (YARA + mã băm mã độc công khai + ClamAV tuỳ chọn, tải từ GitHub; chạy được cả khi
  không có KPM) nhưng không thay được phần mềm diệt virus chuyên dụng ([hướng dẫn](docs/virus-scan.md)).

Người hoặc app **biết superkey**; người **cầm máy** (bootloader mở khoá, EDL/BROM, recovery); **ADB** đã được cho phép;
**module Zygisk độc**; trojan **không cần root** (chỉ cảnh báo); máy **không có KPM** (chỉ quét, quét virus và cảnh báo; không có khoá trong nhân).
Chi tiết và cách tự phòng: [Mô hình bảo mật](THREAT_MODEL.md), riêng script `.sh`:
[Mối đe doạ từ script](THREAT_MODEL.md#mối-đe-doạ-từ-script-sh), các loại tệp khác (`.kpm`, `.img`, `.apk`, `.py`, link dán lệnh…):
[Các loại tệp và đường lây khác](THREAT_MODEL.md#các-loại-tệp-và-đường-lây-khác-tương-tự-sh).

## Cài đặt

1. Tải ở [Releases](https://github.com/kduyxqlc/rootguard/releases).
2. **Module** và **app** trước: SukiSU Nova › Module (APatch › APModule) › cài `root_guard_*.zip`; cài `RootGuard_app_*.apk`. Rồi
   **khởi động lại**, vì module chỉ có hiệu lực sau khi khởi động lại.
3. **KPM** sau, bạn tự nạp bằng tay:
   * **SukiSU Nova** › KPM › Cài KPM › chọn `RootGuardK-*.kpm`. Nạp tạm để thử trước, ổn rồi nạp lại kiểu lưu lại (Embed).
   * **APatch** › KPModule › **Load** (chạy ngay, khởi động lại là mất) để thử, ổn rồi mới **Install** (tự nạp từ lần khởi động sau).
4. **Đặt PIN**: SukiSU Nova hoặc APatch › Siêu người dùng › bật Root Guard. Mở bảo trì (mục dưới), rồi mở app › Cài đặt ›
   **Thiết lập cổng root**, đặt PIN. Từ đó mở cổng bằng PIN ngay trong app ([hướng dẫn](docs/app.md)).
5. App có sẵn trạng thái, cảnh báo, duyệt module, bảo vệ bộ nhớ app và **terminal root** (bash, nano, vim, git, curl…),
   không cần Termux. Không có app vẫn dùng được: WebUI của module là trang **cứu hộ** (trạng thái, đóng cổng, kiểm tra), mở cổng bằng ô lệnh của RootGuardK `su <PIN>`, lệnh `rguard` trong Termux ([cổng root](docs/root-gate.md), [lệnh](docs/commands.md)).

   🔧 `maint` *(khi cần thay đổi)* → 🔐 mở cổng bằng PIN trong app → ⌨️ `rguard …` → 🔒 `dong` + `seal`
6. Gặp lỗi: Cài đặt › Báo lỗi › **Test toàn bộ**, rồi **Báo lỗi trên GitHub**, hoặc **Gửi tệp log** cho tác giả qua
   💬 [Facebook](https://www.facebook.com/share/1ARMXWuDwJ/) nếu chưa dùng GitHub. Log không chứa PIN/khoá nhưng có tên app trên máy: hãy gửi riêng.

## Cập nhật

**Bảo trì (`maint`)** là "mở khoá tạm" 15 phút: ngoài lúc này RootGuardK khoá cứng các tệp của Root Guard và
trình quản lý root, kể cả với root, để mã độc không sửa được. Hết giờ tự đóng. Mở:

* **SukiSU Nova**: app Root Guard › Cài đặt › RootGuardK › **Mở bảo trì** (đóng sớm: Đóng bảo trì).
* **APatch** › KPModule › RootGuardK › **Control** › gõ `maint` › Gửi (đóng sớm: gõ `seal`).

Chỉ trình quản lý root và app Root Guard được nhận lúc này; dùng Termux hoặc app flash thì gõ `maint het` (mở hết, 5 phút).

* **App và module**: mở `maint` → mở cổng root bằng PIN trong app → nút **cập nhật** ở góc trên phải Trang chủ → **khởi động lại**.
* **KPM** (sau khi đã khởi động lại): thẻ RootGuardK ở Trang chủ chỉ từng bước. SukiSU Nova: Thực thi `nghi` → Cài KPM, chọn kiểu lưu lại (Embed).
  APatch: gõ `nghi` → **Load**. Chạy ngay, không cần khởi động lại.
* **Luật soát** module và script: mở cổng root → tab **Kiểm tra** › **Cập nhật luật soát**. Không cần `maint`.
* **Gói terminal** (ssh, 7zip, tmux…): mở cổng root → nút nổi › **Gói lệnh** › đánh dấu các gói cần → Cài.

Người rành: `rguard update install`, `rguard rules update`, `rguard pkg update` ([lệnh](docs/commands.md)).

## Cấu trúc

```text
rootguard/
├─ kpm/rootguardk/
│    KPM chạy trong nhân (C)
├─ modules/root_guard/
│    lệnh rguard, WebUI,
│    luật quét (bin/rules.txt)
├─ android/
│    app Root Guard (Java)
├─ tools/
│    tạo PIN, công cụ terminal
├─ docs/
│    hướng dẫn chi tiết
├─ update/
│    nút Cập nhật của
│    SukiSU / APatch
├─ .github/workflows/
│    dựng tự động + chứng thực
├─ THREAT_MODEL.md
│    làm được / không làm được
└─ build.sh
     tự dựng trên Linux
```

## Ảnh giao diện

> Bản **v0.45** (app 0.27.0). Ảnh dựng từ bài thử giao diện của app (dữ liệu mẫu, không phải máy thật).

<p align="center">
<img src="docs/screenshots/home.jpg" width="250" alt="Trang chủ: trạng thái máy, cổng root, thành phần">
<img src="docs/screenshots/wheel.jpg" width="250" alt="Nút nổi: vuốt vòng để chọn chức năng">
<img src="docs/screenshots/scan.jpg" width="250" alt="Kiểm tra: máy, virus, module và script lạ">
</p>
<p align="center">
<img src="docs/screenshots/device.jpg" width="250" alt="Thông tin máy: bootloader, chip, nhân">
<img src="docs/screenshots/parts.jpg" width="250" alt="Phân vùng tô màu theo mức nguy hiểm">
<img src="docs/screenshots/pkgs.jpg" width="250" alt="Gói lệnh: chọn nhiều gói cài một lượt">
</p>
<p align="center">
<img src="docs/screenshots/files.jpg" width="250" alt="Tệp kiểu ls -l">
<img src="docs/screenshots/firewall.jpg" width="250" alt="Tường lửa theo app">
<img src="docs/screenshots/terminal.jpg" width="250" alt="Terminal root có sẵn công cụ">
</p>
<p align="center"><sub>Trang chủ · Nút nổi · Kiểm tra<br>Thông tin máy · Phân vùng · Gói lệnh<br>Tệp · Tường lửa · Terminal</sub></p>

## Ủng hộ tác giả

Root Guard là dự án cá nhân, làm trong thời gian rảnh và thử nghiệm trên chính máy của tác giả. Nếu dự án giúp ích
cho bạn và bạn thấy thích, một khoản ủng hộ nhỏ qua VietQR sẽ giúp tác giả có thêm kinh phí duy trì, thử trên nhiều máy
hơn và tiếp tục phát triển. Không ủng hộ cũng hoàn toàn không sao: một ⭐ cho repo, một lời góp ý hay báo lỗi đã là
động viên lớn rồi.

<p align="center"><img src="assets/donate.png" width="220" alt="VietQR: NGUYEN KHUONG DUY"></p>

> Tác giả **không bao giờ** nhắn tin xin tiền riêng hay xin PIN, superkey, mã của bạn.

## Ghi công

Ý tưởng và thử nghiệm: [kduyxqlc](https://github.com/kduyxqlc). Phần lớn mã được viết với sự hỗ trợ của **Claude**
(Anthropic). Giấy phép **GPL-3.0** (trừ kho lỗi của trợ lý, xem [Trợ lý](docs/tools.md#trợ-lý)), lõi terminal của [Termux](android/termux/README.md) (Apache-2.0), dựng trên [KernelPatch](https://github.com/bmax121/KernelPatch) /
[APatch](https://github.com/bmax121/APatch). Issue và pull request đều được chào đón.

---

<a id="english-summary"></a>**English summary:** Root Guard hardens Android rooted with SukiSU Nova (KPM-enabled kernel) or APatch: a KPM gates `su` for Termux/adb behind a PIN or PIN + TOTP,
protects chosen apps' memory even from root, locks boot and root manager files outside a maintenance window; a module scans
modules/scripts and warns about risky permission changes. The app adds a root terminal with 22 optional packages, file manager,
per-app firewall, device info and a colour-coded partition viewer. It does not protect against superkey holders, physical access,
authorized ADB, malicious Zygisk modules or non-root trojans. Docs are in Vietnamese ([docs/](docs/)); the app, `rguard`
and the WebUI also speak English (`rguard lang en`, or follows the device language). Not independently
audited. GPL-3.0.
