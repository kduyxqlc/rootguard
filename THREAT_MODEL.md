# Mô hình mối đe dọa (Threat model)

[← Về trang chính](README.md)

Tài liệu này nói rõ Root Guard **bảo vệ được gì** và **không bảo vệ được gì**, để người dùng không tin nhầm
và người đóng góp biết nên tập trung vào đâu.

> **Ghi chú về nguồn gốc.** Ý tưởng, yêu cầu và toàn bộ việc thử nghiệm trên máy thật do
> [kduyxqlc](https://github.com/kduyxqlc) thực hiện. Phần lớn mã nguồn và tài liệu (kể cả tài liệu này)
> được viết với sự hỗ trợ của **Claude**, trợ lý AI của Anthropic. Mô hình này **chưa được chuyên gia bảo mật
> độc lập kiểm tra** và có thể còn sai sót, kể cả sai sót về an ninh. Rất mong được soát lỗi: hãy mở Issue.

## Tài sản cần bảo vệ

1. **Superkey của APatch** – ai có nó là có toàn quyền nhân (nạp/gỡ KPM, cấp root).
2. **Quyền root** – danh sách app được cấp su, và su từ Termux/adb shell.
3. **Tính toàn vẹn khi khởi động** – phân vùng boot/vbmeta/dtbo/recovery, thư mục `/data/adb/ap` (KPM, `apd`, busybox, kptools), script chạy sớm.
4. **Chính Root Guard** – KPM, module và cấu hình cổng PIN, để kẻ tấn công không tắt được lớp bảo vệ.

## Kẻ tấn công trong phạm vi

| Kẻ tấn công | Khả năng | Lớp chống |
|---|---|---|
| **A1. App độc không có root** | Chạy như app thường, có thể khai thác lỗi để giả danh UID khác | Chặn đổi sang UID app APatch ngoài zygote/installd; chặn ptrace / `/proc/pid/mem` / `process_vm_*` vào zygote và app APatch; chặn tự chuyển ngữ cảnh SELinux sang zygote/init |
| **A2. Module/KPM độc** người dùng lỡ cài | Chạy script root lúc khởi động | Quét trước khi cài, cách ly module mới/đổi mã; khoá ghi `kpm/`, `apd`, phân vùng boot ngoài cửa sổ bảo trì; chặn `init_module`/`finit_module` từ miền lạ |
| **A3. Người cầm máy đang mở khoá** (người thân, mượn máy) dùng Termux/adb | Gõ `su` | **Cổng root bằng PIN** cho Termux và uid 2000; tự đóng sau thời hạn và khi khởi động lại |
| **A4. Tiến trình đã có root nhưng không phải trình quản lý** | Ghi phân vùng, sửa KPM, đọc superkey, đọc trộm bộ nhớ app khác (mã OTP, phiên ngân hàng) | Khoá bảo trì (`maint`/`seal` chỉ qua superkey); chặn mở dữ liệu và bộ nhớ app APatch; **bảo vệ bộ nhớ app do người dùng chọn** (ptrace, `/proc/pid/mem`, `process_vm_*`, từ 0.10.0; từ 0.18.0 chặn tại một điểm chung của nhân nên không còn đường vòng `/proc/pid/task/…/mem`) |
| **A5. Cổng sạc/máy tính độc qua USB** (sạc công cộng, máy lạ) | Mở `adb shell` nếu gỡ lỗi USB đang bật và máy đó đã được bấm "Cho phép" | **Chỉ chặn được root**: adb shell (uid 2000) nằm sau cổng PIN. Mọi việc ADB làm được *không cần root* thì Root Guard **không chặn** (xem Ngoài phạm vi) |

## Ngoài phạm vi (KHÔNG chống được)

- **App tự động hoá mà chính bạn đăng ký** (module 2.55, mặc định không có): app đó có root mọi lúc, không cần PIN, và Root Guard thôi báo động khi nó dùng root.
  Nó (hoặc kẻ chiếm được nó) đọc, sửa, xoá được gần như mọi dữ liệu trên máy, cài app, chạm màn hình thay bạn. Chỉ các vùng RootGuardK khoá là còn giữ được: boot và
  phân vùng, mã và mốc của Root Guard, SELinux, bộ nhớ app được bảo vệ. Root khác giả uid của nó (`su <uid>`) thì thông báo "vừa dùng root lúc cổng mở" cũng im theo,
  chỉ còn dòng trong nhật ký.
- **Kẻ có bootloader đã mở khoá và cầm máy vật lý**: có thể `fastboot boot` một ảnh tuỳ ý, bỏ qua toàn bộ KPM.
  Khi đó chỉ còn **mã hoá /data** và **mật khẩu màn hình khoá** giữ dữ liệu. Hãy đặt mật khẩu mạnh.
- **Chế độ nạp cấp thấp của chip** – mọi hãng chip đều có:
  | Chip | Chế độ | Công cụ thường gặp |
  |---|---|---|
  | Qualcomm | EDL (9008) | firehose programmer, QFIL |
  | MediaTek | BROM / Preloader | SP Flash Tool, mtkclient (nhiều chip MTK đời cũ có lỗi BROM cho vượt cả xác thực) |
  | Samsung Exynos | Download mode | Odin |
  | Unisoc (Spreadtrum) | Download / Research mode | ResearchDownload |
  | Google Tensor và các chip khác | chế độ nạp USB riêng / fastboot | công cụ của hãng |

  Các chế độ này chạy từ ROM khởi động hoặc bootloader của chip, **trước cả nhân Linux**. Ai cầm máy, có PC và công cụ
  hợp lệ (hoặc khai thác được lỗi) là đọc/ghi được **mọi phân vùng**: flash boot độc, xoá máy, sao chép
  nguyên phân vùng dữ liệu. Root Guard không thấy và không chặn được. Thứ còn lại bảo vệ dữ liệu là **mã hoá theo
  tệp (FBE)** của Android: vào EDL bắt buộc khởi động lại, khoá giải mã chỉ có sau khi bạn nhập mật khẩu màn hình
  khoá, nên bản sao chỉ là dữ liệu đã mã hoá – **mật khẩu màn hình khoá mạnh là lớp phòng quyết định**.
  Root Guard chỉ chặn được việc *ghi* phân vùng từ Android; lệnh khởi động lại vào các chế độ này (`reboot edl`,
  `reboot download`…) từ adb vẫn chạy được khi Gỡ lỗi USB đang bật.
- **Recovery**: recovery gốc chỉ cài được bản OTA có chữ ký của hãng, nhưng **cho phép xoá sạch máy** (factory reset)
  không cần mật khẩu – kẻ trộm vẫn xoá được máy, chỉ không đọc được dữ liệu. Với bootloader mở khoá, kẻ cầm máy có thể
  `fastboot flash recovery` một recovery tuỳ ý (như TWRP) – thuộc trường hợp đầu ở trên. Root Guard chỉ khoá ghi
  phân vùng recovery từ trong Android ngoài giờ bảo trì.
- *(Từ Root Guard v2.9 có **phát hiện**: quét đánh dấu Zygisk/WebUI/CA, `rguard check` so mốc quyền Trợ năng, đọc thông báo, lớp phủ, khoá ADB, chứng chỉ CA, module Zygisk và chữ ký app nhạy cảm. Vẫn chưa **chặn** các mục dưới.)*
- **Module Zygisk** (Zygisk Next, NeoZygisk…): mã của module chạy **ngay trong tiến trình app** từ lúc app được tạo,
  nên lớp bảo vệ bộ nhớ app (chặn đọc/ghi *từ bên ngoài*) không có tác dụng. Module có thư mục `webroot` (WebUI) gọi
  được lệnh root qua `ksu.exec` khi người dùng mở giao diện. Cả hai chỉ được quét tĩnh như mọi module.
- **Trojan không cần root**: lạm dụng Trợ năng (đọc màn hình, tự bấm), lớp phủ giả lên app ngân hàng, quyền đọc thông
  báo để lấy OTP, chiếm clipboard. Đây là các quyền Android cấp theo lựa chọn của người dùng, Root Guard không can
  thiệp.
- **APK giả mạo và lừa đảo**: APatch/app xác thực/app mod giả tải từ nguồn lạ; người tự xưng "hỗ trợ" xin PIN, superkey, mã
  OTP. Root Guard chỉ chặn đổi sang UID của trình quản lý APatch, không xác minh nguồn APK.
- **Chứng chỉ CA hệ thống do module thêm vào** (nghe lén HTTPS): chỉ được quét tĩnh.
- **Kẻ đã biết superkey và mở được app APatch**: superkey là gốc tin cậy; nhập nó vào app APatch là toàn quyền.
- **Lỗi trong nhân hoặc KernelPatch** cho phép chạy mã ở mức nhân.
- **Tiến trình root đã chạy trước khi RootGuardK được nạp** (KPM nạp ở giai đoạn post-fs-data).
- **Cổng USB độc, phần không cần root**: khi gỡ lỗi USB đang bật và máy tính đã được uỷ quyền, ADB vẫn cài/gỡ app,
  chụp màn hình, đọc `/sdcard`, giả lập thao tác chạm và sao lưu dữ liệu app cho phép sao lưu – **không cần root, nên
  cổng PIN không chặn**. Cách phòng: tắt *Gỡ lỗi USB* khi không dùng, *Thu hồi uỷ quyền gỡ lỗi USB*, bấm **Từ chối**
  hộp thoại lạ, dùng cục sạc của mình hoặc cáp/đầu chặn dữ liệu.
- **Thiết bị USB giả bàn phím/chuột (BadUSB) và lỗi driver USB trong nhân**: chạy ở tầng mà Root Guard không kiểm soát;
  chỉ bản vá bảo mật của hãng mới xử lý được. Máy đã hết cập nhật (như NX659J) chịu rủi ro này lâu dài.
- **Truyền tệp MTP**: do Android quyết định (cần máy đang mở khoá và bạn chọn "Truyền tệp"), Root Guard không can thiệp.
- **Phần mềm quản lý thiết bị của bên thứ ba, attestation, trạng thái khoá bootloader** – dự án không làm giả hay vượt các cơ chế này.

## Điểm yếu đã biết

1. ~~Mã băm PIN là POSIX `cksum`~~ – **đã sửa ở RootGuardK 0.8.0 / Root Guard v2.5** (#1): PIN lưu dạng
   PBKDF2-HMAC-SHA256, salt ngẫu nhiên 16 byte, 100 000 vòng; so sánh thời gian hằng; sai 5 lần khoá 5 phút,
   sai 10 lần khoá cổng tới lần khởi động sau. Vẫn đọc định dạng cũ để nâng cấp. **Lưu ý:** salt và số vòng chỉ
   làm chậm việc dò; nếu ai đọc được tệp `sugate`, PIN ngắn vẫn dò được offline – hãy dùng PIN dài, trộn chữ và số.
   Tệp `sugate` có dòng `pin2=` hỏng (ví dụ số vòng ngoài 1000–500000) sẽ bị bỏ qua, tức là cổng **tắt** – tệp nằm
   trong thư mục bị khoá nên chỉ sửa được khi mở bảo trì.
2. ~~App mới được cấp root chỉ bị phát hiện ở lần `rguard check`~~ – **đã sửa ở RootGuardK 0.13.0 / Root Guard v2.15**
   (#2): báo ngay khi apd ghi danh sách su hoặc khi RootGuardK thấy uid mới vào danh sách su (cả cấp thẳng qua
   supercall). Chỉ chờ sự kiện (`inotifyd`, `dmesg -w`), không quét định kỳ. **Còn lại:** tiến trình root có thể giết
   bộ chờ trước rồi mới tự cấp root – khi đó vẫn chỉ bị phát hiện ở lần `rguard check` sau; chưa chặn su cho uid mới.
3. ~~Không giới hạn số lần thử superkey~~ – **đã xử lý** (#3): KernelPatch 0.14 bỏ qua supercall của app không có root, nên app thường không dò được. Tiến trình **đã có root** thì
   không cần dò (đọc được superkey trong boot đã vá), nên từ RootGuardK 0.22 có đúng superkey cũng không điều khiển, gỡ RootGuardK hay nạp KPM khác được: chỉ nhận từ chính app APatch.
4. ~~Nhật ký sự kiện có thể bị tiến trình root xoá/sửa~~ – **đã sửa ở RootGuardK 0.14.0 / Root Guard v2.16** (#4):
   đầu chuỗi băm của `guard.log` nằm trong nhân, `guard.log` chỉ ghi thêm được, KPM chặn gỡ cờ và đổi tên thư mục.
   Bộ đếm và vòng sự kiện trong nhân vốn chỉ xoá được bằng `reset` (cần superkey). **Còn lại:** tiến trình root vẫn
   *thêm* được dòng giả (không xoá được dòng thật); nhật ký lần chạy trước chỉ kiểm được khi máy có pstore
   (console-ramoops); sửa trước khi RootGuardK nạp lúc khởi động thì chỉ pstore phát hiện.
5. **Offset cấu trúc nhân**: đã thử trên máy thật với 4.19 (NX659J); nhân Google 5.10 – 6.12 và nhân của 13 máy khác mới thử trong máy ảo
   (`tests/kvm`, chạy lại mỗi lần sửa KPM). Nhân của hãng có thể khác. Đời nhân chưa đo bố cục thì phần khoá tệp tự tắt và `rguard check` báo rõ.
6. **Kênh mở cổng cho tiến trình root** (`/dev/.rgk_su_<hex>`, dùng cho WebUI, từ RootGuardK 0.9.0): mọi tiến trình
   uid 0 đều thử mở cổng được qua kênh này. Vì đã là root, chúng không cần cổng; rủi ro chính là **cố ý nhập sai
   10 lần để khoá cổng của bạn tới lần khởi động sau** (từ chối dịch vụ). Cổng chỉ chặn Termux / adb shell.
7. **Quay màn hình khi nhập PIN**: ô Control của APatch hiện rõ chữ. WebUI của Root Guard hiện PIN thành chấm và dùng
   bàn phím riêng (không phóng to phím), nhưng video vẫn thấy vị trí chạm. Cách khắc phục: chế độ **mã dùng một lần
   (TOTP, RFC 6238)** – mã đổi sau 30 giây và KPM không nhận lại mã đã dùng. WebUI mở cổng theo 2 giai đoạn
   (từ 0.9.1): PIN đúng thì KPM nhớ **trạng thái "PIN đã đúng" 120 giây** (không lưu PIN) để người dùng sang app
   xác thực lấy mã; trong khoảng đó tiến trình root chỉ cần mã 6 số đúng – vẫn phải có mã từ app xác thực.
8. **Bảo vệ bộ nhớ app không chặn mọi đường**: tiến trình root vẫn có thể đọc tệp dữ liệu của app (kho của app xác
   thực đã mã hoá thì không đọc được mã), chèn mã lúc zygote tạo app (Zygisk/LSPosed – cố ý cho phép), hoặc nạp module nhân lạ
   (đã có lớp chặn riêng). Đây là lớp làm khó, không phải bảo đảm tuyệt đối trước kẻ đã có root.
9. **Dấu vân tay thời gian** (sửa ở 0.11.0): bản 0.7–0.10 móc vào `is_su_allow_uid` – hàm KernelPatch gọi trên mỗi
   `fstatat`/`faccessat` – làm `fstatat` chậm hơn `statx` đủ để công cụ đo thời gian nhận ra. Từ 0.11.0 cổng hoạt
   động bằng cách **rút uid bị chặn khỏi danh sách su** của KernelPatch khi cổng đóng và trả lại khi mở; chỉ móc
   `su_add_allow_uid` (hiếm khi chạy). Khi gỡ KPM, mọi uid đã rút được trả lại. Hệ quả: lúc cổng đóng, tab Siêu người
   dùng của APatch có thể hiển thị Termux như chưa được cấp quyền – đó là trạng thái thật trong nhân.
10. **Tệp cấu hình cổng PIN được đọc lười**; đã sửa ở 0.7.3 (thử lại mỗi giây khi có tiến trình root mở tệp), cần thêm kiểm thử.

11. **Nhân cũ, hết bản vá bảo mật** (Red Magic 5G dừng ở Android 11): lỗi nhân/driver đã công khai không được vá, app độc
    có thể tự lấy root **không qua APatch** và vượt mọi lớp. Root Guard không sửa được; chỉ cài app từ nguồn tin cậy.
12. **Shizuku chạy bằng root**: server chạy uid 0, app được Shizuku cho phép gọi API hệ thống mức root, không qua cổng
    PIN. *Từ v2.10: `rguard check` cảnh báo.* Nên chạy Shizuku ở chế độ ADB và cho phép ít app.
13. **Gỡ lỗi không dây** (Android 11+, cổng ngẫu nhiên) trước đây không bị phát hiện. *Từ v2.10: `rguard check` cảnh báo.*
14. **Nhập PIN trong Termux** (`rguard test sugate`): Termux đã bị sửa (`.bashrc`, `sudo`) có thể ghi lại PIN. Bình
    thường chỉ nhập PIN trong WebUI. *Từ v2.10: bài thử nhắc trước khi hỏi PIN.*
15. **Ghi mốc nhầm**: chạy `rguard baseline` khi máy đã nhiễm sẽ biến thay đổi độc thành "bình thường". *Từ v2.10:
    `baseline` liệt kê các cảnh báo đang có và bắt gõ xác nhận; cập nhật module không tự ghi mốc lại.*
16. **App đã có root đọc được tệp cấu hình cổng** (khoá TOTP, mã băm PIN). PIN ngắn dò ngoại tuyến được trong vài giờ,
    nên **không dùng lại PIN này** cho ngân hàng hay màn hình khoá. Ảnh hưởng tới cổng là nhỏ vì app đó vốn đã có root.
17. **Chuỗi cung ứng**: tài khoản GitHub của tác giả bị chiếm có thể phát hành bản độc. Đã bật 2FA. *Từ v0.11.3: mỗi file
    phát hành có chứng thực nguồn gốc, kiểm bằng `gh attestation verify` (xem docs/build.md).*
18. **Sao lưu trên đám mây**: tài khoản Google bị chiếm thì lộ bản sao lưu app xác thực (đã mã hoá bằng mật khẩu kho) và mọi
    tệp chưa mã hoá như mã khôi phục GitHub. Bật 2FA cho Google, đừng để tệp bí mật dạng chữ thường trên Drive.

19. **Người cầm máy mở thẳng app APatch**: app APatch lưu sẵn superkey, nên ai mở được app (máy đang mở khoá) là gỡ được
    RootGuardK, cấp root cho Termux, gõ `unlock`. Cổng PIN chỉ chặn đường Termux/adb. → **Khoá app APatch** bằng tính
    năng khoá ứng dụng của máy (vân tay/mật khẩu) và đừng cho mượn máy đang mở khoá.
20. **Tiến trình root tự sửa mốc so sánh** (không cần người dùng bấm `baseline`). *Đã vá ở RootGuardK 0.12.0:* sau khi
    máy lên, `baseline/`, `approved/`, `su_allowed`, `strict` chỉ ghi được khi mở bảo trì; thư mục module Root Guard và
    các thư mục script chạy ngầm vốn đã được khoá từ trước. Kiểm bằng `rguard test kpm` (phép thử 9).
21. **Bắt PIN lúc WebUI mở cổng**: PIN và mã đi qua biến môi trường của một tiến trình root chạy trong vài mili giây; tiến
    trình root khác theo dõi liên tục `/proc` có thể bắt được. Tác hại nhỏ (kẻ đó vốn đã có root) trừ khi PIN bị dùng
    lại ở nơi khác.
22. **Logo khởi động bị làm giả**: phân vùng `splash` không bị khoá (Root Guard cần ghi nó sau mỗi lần kiểm tra), nên mã
    độc có root có thể vẽ logo "OK" giả. Hãy tin `rguard check` hơn logo.

23. **App Root Guard** *(beta, từ v2.17)*: có root thì app là một đường vào root như Termux. `rguard app link` đưa app
    vào cổng root (chỉ có root khi mở cổng). Bộ nhận thông báo đòi quyền mà app thường không có, nên app khác không
    giả được thông báo; trạng thái được root chép vào thư mục riêng của app (app khác không đọc được). APK ký bằng khoá
    riêng của dự án, kèm mã kiểm tra và attestation như KPM. *Từ RootGuardK 0.15:* app gửi PIN mở cổng thẳng cho
    nhân (chỉ uid trong dòng `app=`, vẫn giới hạn sai 5/10 lần); bản beta chưa chặn chụp màn hình lúc nhập PIN.
    *Từ app 0.4 / v2.20:* shell root của terminal do `rguard term` dựng (thư mục của root, công cụ lấy từ APK), không dùng
    PATH/HOME/rc trong thư mục app – khác Termux, nơi `.bashrc` bị sửa là chạy được mã khi lên root (mục 14).
    *Từ v2.24:* `rguard app link` bật luôn bảo vệ bộ nhớ cho app, nên tiến trình khác không đọc được PIN đang gõ.
24. **Cập nhật trong app** *(v2.24)*: `rguard update install` chỉ tải từ trang Releases của kho, dùng `curl` do hệ thống
    sở hữu (không dùng công cụ trong thư mục app/Termux) và đối chiếu mọi tệp với `SHA256SUMS.txt`. Mã kiểm tra tải cùng
    nguồn nên chỉ chống tệp hỏng/bị tráo trên đường truyền, **không** chống tài khoản GitHub bị chiếm; máy không tự kiểm
    attestation (kiểm tay bằng `gh attestation verify`). APK còn được Android buộc cùng chữ ký; module/KPM mới chỉ cài
    được khi mở bảo trì.
25. **Gói thêm cho terminal root** (`rguard pkg`): gói chạy bằng root nên là đường cung ứng mới. Chỉ tải từ Release
    `pkgs-v*` của kho (CI dựng từ mã nguồn ghim sha256, có attestation), chỉ URL của kho, kiểm sha256 + cỡ theo
    `index.txt` trước khi giải nén, từ chối tar có đường tuyệt đối/`..`/hardlink/symlink ra ngoài thư mục, bỏ setuid.
    `index.txt` cùng nguồn nên **không** chống tài khoản GitHub bị chiếm (như mục 17, 24). Lệnh gói nằm cuối PATH của
    shell root (không che lệnh hệ thống) và không có trong shell thường (thư mục app ghi được → giả được gói).
    Xem [docs/packages.md](docs/packages.md).

26. **Đợt rà "app có root sửa được gì của Root Guard"** *(RootGuardK 0.19, module v2.40)*. Đã vá: bộ quét virus, gắn đè, tên tệp dài lách khoá,
    ghi boot qua cả ổ đĩa hoặc device-mapper, "số" có lệnh giấu trong tệp trạng thái, module mượn tên bài thử, lệnh tắt `rguard`, tệp cài đặt của
    app trong `/data/app`. **Còn lại, nói rõ:**
    * Công tắc và danh sách bỏ qua (tắt thông báo, tắt báo app mới có root, app được bỏ qua) không khoá, vì khoá thì mỗi lần đổi phải mở bảo trì.
      `rguard check` luôn liệt kê cái nào đang tắt.
    * Kết quả hiển thị (`last_check.txt`, tệp trạng thái trong thư mục app) sửa được trước khi app đọc.
    * Gói thêm cho terminal root (`pkgs/`) không khoá: từng cấp root cho app lạ thì gỡ rồi cài lại gói.
    * `maint` *(từ RootGuardK 0.21)* chỉ nhận tiến trình do app APatch hoặc app Root Guard mở ra, nhưng vẫn là lúc yếu nhất: mở khi cần, xong thì `seal`.
      Còn hở: module độc **bạn tự cài** đúng lúc này gài được bản cập nhật giả của Root Guard (nó đi qua `apd` y như bản thật); mã độc có root **trước khi** cài Root Guard;
      mã độc tự chạm màn hình thay bạn trong app APatch; trang WebUI của module lạ mở trong APatch (chạy lệnh dưới tên APatch): đang `maint` thì đừng mở. `maint het` mở cho **mọi** tiến trình root trong 5 phút.
    * Nhân không dò được dòng dõi tiến trình (`rguard kpm log`: `lin=0`) thì `maint` chỉ còn lớp "đúng phần".
    * Khoá cả ổ đĩa và `/data/app` chỉ áp dụng cho miền SELinux của su; kẻ có root đổi sang miền của dịch vụ hãng thì lách được. Lệnh SCSI/UFS
      thô (`SG_IO`) và ghi thô phân vùng `/data` chưa chặn, vì dịch vụ khoá mã của hãng cũng dùng, chặn nhầm là hỏng máy.
    * Kẻ có root giết được bộ chờ cảnh báo tới lần khởi động sau.
27. **Móc vào hàm không ai gọi** *(vá ở RootGuardK 0.20)*. Nhân GKI 5.10 và 5.15 dựng bằng LTO: trình biên dịch nhúng `security_inode_*` vào nơi gọi, nên
    bản 0.19 trở về trước báo "đã khoá" mà **không chặn xoá, đổi tên, cắt tệp, gắn đè, ptrace, tự đổi miền** trên các nhân này. Nay móc thêm vào
    `selinux_*` (gọi qua con trỏ, không nhúng được). Nhân 4.19 của NX659J không bị.
28. **Phân vùng phần cứng** *(RootGuardK 0.20)*. Tiến trình su/magisk không ghi, không gắn kiểu ghi được mọi phân vùng của ổ thật (sóng/IMEI, `persist`,
    bootloader, system…) và không gửi được lệnh SCSI/MMC thô khi chưa mở bảo trì. Ngoại lệ: `userdata`, `cache`, `metadata`, `misc`, `splash`. **Còn lại:** dịch
    vụ của hãng (không phải su) vẫn ghi được phân vùng của nó; tiến trình root tự đổi sang miền của một dịch vụ như vậy thì lách được (trừ các phân vùng
    boot, vốn khoá với mọi tiến trình); root vẫn xoá được dữ liệu trong `/data`.
29. **Đường vòng quanh chỗ khoá** *(vá ở RootGuardK 0.22)*. Bản 0.21 trở về trước khoá đúng tệp nhưng để hở lối bên cạnh: thư mục cha, lớp phủ overlay, thẻ tệp, io_uring, miền SELinux mượn
    của dịch vụ hãng, lệnh su của KernelPatch, `packages.list`, chương trình do nhân chạy hộ, tệp trong `persist`/`efs` đang gắn. Mỗi lối có một bài tấn công trong `tests/kvm`. **Còn lại:**
    * Kẻ có root chiếm được một **dịch vụ hãng chạy uid 0** (ptrace vào nó) thì hành động dưới tên dịch vụ đó; phân vùng boot và chỗ khoá của Root Guard vẫn khoá.
    * Kẻ sửa được chính sách SELinux lúc chạy thì tạo được lối chuyển miền mới mà RootGuardK chưa biết.
    * Tiến trình mượn miền rồi bỏ uid 0 nhưng giữ lại đặc quyền (capability) chưa bị tính là su.

Đã kiểm lại: module chưa duyệt **không** chạy trước bộ quét, vì chốt chặn của Root Guard nằm trong `post-fs-data.d`,
chạy trước script `post-fs-data` của mọi module.

Lộ trình xử lý: xem các Issue có nhãn `security`.

*Từ v2.14, `rguard check` còn báo: module LSPosed hoặc app mới trong phạm vi LSPosed (LSPosed chạy bên trong app, vượt
lớp bảo vệ bộ nhớ như Zygisk), bàn phím mới (có thể ghi lại mọi phím gõ), app quản trị thiết bị mới, VPN luôn bật hay
DNS riêng bị đổi; bộ quét đánh dấu module thay app/tệp hệ thống hoặc `hosts`. Vẫn chỉ phát hiện, không chặn.*

## Nạp tệp vào phân vùng (từ v2.49)

Người dùng tự chọn và tự chịu trách nhiệm; Root Guard không tự ghi. Chức năng này không mở thêm đường cho mã độc: tiến trình có root vốn đã gọi được `dd`, và RootGuardK vẫn khoá mọi phân vùng
phần cứng cho tới khi chính người dùng gõ `maint het` (cần superkey). Tệp được chép vào chỗ chỉ root đọc rồi mới kiểm, lúc ghi so lại mã băm, nên tráo tệp trong Download giữa chừng không có tác dụng.
Trong 5 phút `maint het`, mọi tiến trình root đều ghi được: xong việc phải gõ `seal`. Bản sao boot đã vá có thể chứa superkey nên kho sao lưu chỉ root đọc được; bản xuất ra Download thì app có quyền bộ nhớ đọc được.
Có máy (đã gặp ở nubia/Red Magic) nhận vbmeta ký bằng khoá thử công khai của Android: chữ "khoá bootloader" ở đó không chứng minh boot là của hãng, `rguard part` nói rõ điều này.

## Một app, quyền Internet và tường lửa

App Root Guard **không có trình duyệt** (từ 0.21), WebView bị tắt (`WebView.disableWebView()`); Internet chỉ để hỏi số phiên bản mới (https, không tin CA
người dùng cài) và cho lệnh gõ trong terminal.

**Terminal và nơi nhập PIN chung một uid** *(từ app 0.25.0)*. Trước đó terminal, tệp, log nằm ở app riêng (Root Guard Tools). Gộp lại thì tiện hơn nhưng **mất một lớp
ngăn cách**: với Android và RootGuardK, lệnh gõ ở shell thường (không root) chính là app Root Guard.

Mã lạ chạy được trong shell thường của app thì:
* **có root ngay khi bạn mở cổng**, nếu nó còn chạy ngầm. Đang mở `maint` nữa thì nó sửa được cả phần của Root Guard (danh sách cổng, mốc so sánh), vì RootGuardK coi
  mọi tiến trình do app này mở ra là của bạn. Trước đây app Tools không có quyền này;
* gửi được PIN đoán mò tới RootGuardK. Giới hạn 5/10 lần sai vẫn giữ nên khó đoán trúng, nhưng nó có thể **cố ý sai để khoá cổng** của bạn tới lần khởi động sau;
* đọc và sửa được tệp riêng của app: cài đặt, trạng thái đang hiện, bản PIN và khoá TOTP **đã mã hoá**;
* dùng được khoá của app trong Android Keystore. Khoá giữ PIN đòi vân tay cho từng lần. Khoá giữ TOTP thì mở trong **5 giây sau mọi lần chạm vân tay, kể cả lúc mở màn
  hình**, nên nó chờ được để lấy khoá TOTP;
* cài sẵn mã vào tệp khởi động của shell thường (`~/.bashrc` trong thư mục app) để chạy lại ở phiên sau, hoặc in ra màn nhập PIN giả trong terminal.

**Vẫn còn chặn:**
* PIN gốc chỉ có dạng băm PBKDF2 trong tệp cổng ở phía root; khoá TOTP gốc cũng nằm ở đó. App không đọc được khi cổng đóng. App chỉ có bản mã hoá của PIN khi bạn bật
  vân tay, và của khoá TOTP khi bạn nạp khoá.
* RootGuardK chặn **uid khác**, kể cả root, đọc bộ nhớ app. Nó không chặn tiến trình **cùng uid**; phần này chỉ dựa vào việc Android không cho gỡ lỗi app bản phát hành.
* Shell root không dùng gì trong thư mục app: PATH, HOME, tệp khởi động, công cụ đều do root dựng từ APK đã ký.
* Cổng đóng thì không có root mới. Phiên root đang mở bị che, không gõ được trên màn hình.
* **Cổng đóng không giết lệnh đang chạy**: shell root đã mở vẫn sống. Đóng phiên khi xong việc nếu lo điều này.

**Chữ in ra màn hình là của người lạ** *(từ app 0.29.0)*. Log, tệp, máy chủ ssh in gì cũng đi qua lõi terminal nằm cùng tiến trình với PIN. Lõi được dựng từ mã nguồn trong kho,
tắt ảnh, chặn ghi bộ nhớ tạm, đã thử bằng hàng trăm nghìn chuỗi ngẫu nhiên. Phần còn lại: màu và con trỏ vẫn cho phép in ra màn hình giả; `CSI H` rồi chèn dòng liên tục trên dòng
đầy chữ rộng vẫn làm chậm máy trong lúc in.

**Nên làm:** không dán lệnh lạ vào shell thường; nghi ngờ thì buộc dừng app Root Guard rồi mới nhập PIN; chỉ mở `maint` khi cần. `rguard check` báo khi có lệnh chạy ngầm dưới quyền
app (chỉ thấy lệnh đã tách khỏi terminal, và kẻ cố ý ẩn thì lách được).

**App Root Guard Tools cũ** còn trên máy vẫn là app root bình thường, nằm sau cổng như trước; hỏi cổng và nhờ mở cổng chỉ được trả lời khi **cùng chữ ký**. Gỡ rồi thì uid cũ của
nó được bỏ khỏi danh sách cổng lúc mở `maint`. Uid còn được APatch cấp root thì Root Guard giữ lại trong cổng.

App được cấp root mà chưa có tên trong cổng thì PIN không chặn được nó: `rguard sugate add <gói>` để đưa vào (tối đa 8 uid).

**Tường lửa theo app** (`rguard fw`, iptables owner match) chặn app gửi dữ liệu ra mạng. Không chống được: root khác gỡ
luật (bị `rguard check` báo nhưng không chặn), app nhờ tiến trình hệ thống tải hộ, rò rỉ qua DNS của `netd`. Chặn nhầm
app hệ thống có thể làm mất mạng nên uid < 10000 bị từ chối.

## Mối đe doạ từ script (`.sh`)

Script là cách phổ biến nhất để mã độc vào máy đã root: một dòng lệnh "tối ưu pin", "mở khoá FPS", "fix lỗi" được chia
sẻ trên Telegram, nhóm Facebook, rồi người dùng tự chạy bằng root.

**Script đến từ đâu:**
* Nằm trong **module** (`customize.sh`, `post-fs-data.sh`, `service.sh`, `action.sh`): chạy bằng root lúc cài và mỗi lần
  khởi động.
* **Tự chạy bằng root**: `sudo sh file.sh`, `su -c`, hoặc bấm "chạy bằng root" trong trình quản lý tệp (MT Manager…).
* **Một dòng tải về rồi chạy ngay** (`curl … | sh`): nội dung thật không bao giờ được nhìn thấy.
* **Thư mục script chạy ngầm** (`post-fs-data.d`, `service.d`…): script độc tự cài vào để sống qua các lần khởi động.
* Script chạy trong **Termux** không có root: chỉ có quyền của Termux.

**Root Guard chặn hoặc phát hiện được:**
* Quét script trong module **trước khi cài** và mỗi lần khởi động; module mới hoặc bị đổi mã bị cách ly.
* `rguard scan file.sh` quét một script; **`rguard run file.sh`** (v2.12) quét rồi mới chạy, chạy đúng bản đã quét,
  nguy hiểm thì phải gõ `chay` mới chạy.
* Luật quét bắt: tải mã rồi chạy, giải mã rồi chạy (`base64 -d | sh`, `eval`), mở cổng/shell từ xa, ghi phân vùng,
  xoá `/data`, tắt SELinux, tắt Play Protect, tự bật Trợ năng/đọc thông báo, thêm khoá ADB, đọc dữ liệu tài khoản/tin nhắn.
* Dù script đã có root, **KPM vẫn chặn**: ghi phân vùng boot, sửa KPM/`apd`/kptools, ghi vào thư mục script chạy ngầm,
  sửa Root Guard và mốc so sánh, đọc bộ nhớ app được bảo vệ, giả danh APatch.
* Termux gõ `su`/`sudo` khi cổng đóng: bị chặn.

**Không chặn được:**
* Script **bạn đã cho chạy bằng root** vẫn làm được mọi việc "bình thường" của root: đọc file dữ liệu app, xoá file,
  gửi dữ liệu lên mạng, cài app, đổi cài đặt. Root Guard không phân biệt được ý định tốt hay xấu.
* Script **che giấu nhiều lớp** (mã hoá lạ, ghép chuỗi, tải phần độc về **sau** khi đã chạy) có thể lọt qua quét tĩnh.
* Script chạy qua **app root khác** (trình quản lý tệp, app tự động hoá) không đi qua `rguard run`.

**Lời khuyên:**
* Không chạy script không rõ nguồn. Thay `sudo sh file.sh` bằng `rguard run file.sh`.
* Không bao giờ chạy kiểu `curl … | sh`: tải về, `rguard scan`, đọc qua, rồi mới chạy.
* Mở cổng root ngắn nhất có thể, đóng ngay khi xong (`dong`).
* Sau khi chạy script lạ: `rguard check`. Nếu có thay đổi lạ, **đừng** `rguard baseline`.

## Các loại tệp và đường lây khác (tương tự `.sh`)

Cùng một kiểu lừa "tải về rồi chạy/cài cho nhanh", chỉ khác định dạng. Mức nguy hiểm xếp từ cao xuống thấp.

* **`.kpm` (module nhân APatch/SukiSU)**: chạy **trong nhân**, quyền cao hơn mọi thứ, kể cả RootGuardK.
  Root Guard **không quét được** mã nhân. KPM chỉ nạp/thay được khi mở bảo trì, nhưng bạn tự nạp thì không có gì cản.
  → Chỉ nạp KPM có mã nguồn và tự dựng hoặc đối chiếu SHA256 với bản dựng của GitHub Actions.
* **`.img` (boot đã vá sẵn do người khác gửi), gói OTA/ROM "mod"**: thay cả nhân. Root Guard phát hiện phân vùng boot bị đổi
  **sau khi** khởi động, không ngăn được việc bạn tự nạp bằng fastboot. → Luôn tự vá boot từ ROM gốc của chính máy mình.
* **`.zip` module (APatch/Magisk/KSU)**: script chạy bằng root khi cài và mỗi lần khởi động. Được quét **trước khi cài**,
  module mới/bị đổi bị cách ly; quét đánh dấu Zygisk, WebUI gọi lệnh root, chứng chỉ CA, thay app/tệp hệ thống,
  dịch vụ init `.rc` (v2.14.2). → Bật `rguard strict on` để mọi bản cập nhật phải được bạn duyệt.
* **Chương trình đóng (ELF, `.so`)**: không đọc được nội dung. `rguard run` từ chối chạy; module có `.so` Zygisk bị đánh dấu.
* **Script ngôn ngữ khác (`.py`, `.js`, `.pl`, `.lua`… chạy bằng root qua Termux)**: luật quét chỉ viết cho shell.
  `rguard run` từ chối các tệp này (v2.14.2) để bạn không tưởng là đã được quét.
* **`.apk`, `.apks`, `.xapk` (app "mod", app giả mạo, "app hỗ trợ")**: không cần root vẫn hại được bằng cách xin
  Trợ năng, đọc thông báo (lấy OTP), vẽ đè, quản trị thiết bị, bàn phím, VPN. Root Guard **không quét APK**, nhưng
  báo khi có app **mới** được cấp các quyền đó và khi app nào xin root (cổng root). → Chỉ cài từ Play/nguồn chính hãng,
  để Play Protect bật.
* **Màn hình chuyển khoản giả dùng để lừa người khác** ("chuyển khoản thành công", biên lai, số dư giả chạy trên máy kẻ
  lừa đảo): đây không phải mã độc trên máy bạn nên **không phần mềm nào trên máy bạn phát hiện được**, kể cả Root Guard.
  → Khi bán hàng hay nhận tiền: chỉ tin **biến động số dư trong app ngân hàng thật của chính bạn** (hoặc tin nhắn từ ngân
  hàng), không tin ảnh chụp, màn hình hay biên lai người khác đưa ra. Chưa thấy tiền về tài khoản thì chưa giao hàng.
* **Lệnh dán từ trang web, nhóm chat, link chia sẻ tệp (`file.io`, trang `*.github.io`, link rút gọn…)**: trang có thể hiện
  một lệnh nhưng **chép vào bộ nhớ tạm lệnh khác** (pastejacking); link chia sẻ tệp thường tự xoá sau khi tải nên không ai
  kiểm chứng được. → Dán vào trình soạn thảo đọc trước, lưu thành tệp rồi `rguard run`, không dán thẳng vào Termux có `sudo`.
* **Gói cài trong Termux (`pip`, `npm`, `pkg` từ nguồn lạ)**: script cài đặt tự chạy. Không có root thì chỉ hại được dữ liệu
  Termux; **đừng** chạy `sudo pip/npm install`.
* **Tài liệu, ảnh, video (`.pdf`, `.docx`, `.webp`…) khai thác lỗi trình xem**: ngoài phạm vi Root Guard. → Cập nhật app và
  bản vá bảo mật; đừng mở tệp lạ bằng app chạy root.

## Tấn công tự động hàng loạt và hậu lượng tử (12/2026)

Giả định: mã độc được tự động hoá (kể cả có AI hỗ trợ) quét và tấn công hàng loạt thiết bị cá nhân "dễ ăn". Đường vào
chính vẫn là: lừa người dùng (nhập PIN, cấp quyền), module/app độc, bản cập nhật giả (chuỗi cung ứng). Lớp chống:

* Lừa bấm khi nhập PIN: bàn phím PIN bỏ chạm khi bị lớp phủ che (tapjacking); cảnh báo khi có app Trợ năng trước khi
  nhập PIN; Android 12+ ẩn lớp phủ của app khác trên cửa sổ Root Guard. Cửa sổ có FLAG_SECURE (chặn chụp/quay).
* "Ăn ké" cửa sổ root: trong lúc cổng mở, `rguard gatewatch` báo app nào chạy lệnh bằng root.
* App Root Guard bị thay bản đóng gói lại: `rguard check` so chữ ký với bản phát hành chính thức.
* Đường lây qua cài app: `check` báo app MỚI được phép cài app khác; giám sát camera/micro (`rguard privacy`).
* Chuỗi cung ứng: mọi tệp tải về kiểm SHA256SUMS + chứng thực GitHub; cài module quét và cài đúng bản chép riêng.
  Điểm yếu còn lại: mã băm và tệp cùng nằm trên một release - tài khoản GitHub bị chiếm thì thay được cả hai
  (giảm rủi ro: xác thực 2 bước, bảo vệ nhánh `main`).

Hậu lượng tử: SHA-256 (mã băm, chuỗi nhật ký), AES-256-GCM (khoá TOTP, sao lưu `.rgbak`) và PBKDF2-HMAC-SHA256 vẫn
được coi là đủ an toàn trước máy tính lượng tử ở cỡ khoá này. Phần CHƯA an toàn về lâu dài là chữ ký số dùng đường
cong elliptic/RSA: khoá ký APK, chứng thực GitHub (Sigstore), chữ ký của Android/APatch. Root Guard không tự thay
được các phần này; sẽ chuyển sang chữ ký hậu lượng tử khi Android và GitHub hỗ trợ.

## Báo lỗi bảo mật

Lỗi cho phép vượt lớp bảo vệ: xin báo riêng qua
[Security advisories](https://github.com/kduyxqlc/rootguard/security/advisories/new) thay vì Issue công khai.
