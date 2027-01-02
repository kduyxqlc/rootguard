# Lệnh

[← Về trang chính](../README.md)

## Thứ tự dùng (quan trọng)

1. **Mở bảo trì**: APatch › KPModule › RootGuardK › ô **Điều khiển** › gõ `maint`. Cần cho mọi việc **thay đổi**
   (`baseline`, `approve`, `strict`, `protect`, `sugate setup`, cập nhật APatch/module). Chỉ xem (`check`, `kpm log`,
   `test …`) thì bỏ qua bước này.
2. **Mở cổng root**: chạm thẻ Root Guard trong APatch › APModule (WebUI), nhập PIN (và mã 6 số từ app xác thực nếu dùng). Hoặc gõ
   `su <PIN> [mã]` trong ô Điều khiển.
3. **Dùng Termux**: gõ các lệnh `rguard …` bên dưới.
4. **Xong thì đóng**: `dong` (đóng cổng root) và `seal` (đóng bảo trì) trong ô Điều khiển. Khởi động lại cũng tự đóng cả hai.

## Chuẩn bị Termux (một lần)

* Cài Termux từ [GitHub](https://github.com/termux/termux-app/releases) (bản tác giả dùng) hoặc F-Droid, theo khuyến
  nghị của dự án Termux. Bản trên Google Play là bản dựng khác, không nên trộn với bản GitHub/F-Droid.
* Cài lệnh `sudo` trong Termux bằng `pkg install` (gói `sudo` hoặc `tsu`), rồi cấp root cho Termux trong
  APatch › Siêu người dùng.

Tạo lệnh tắt trong Termux một lần (vì `sudo` của Termux không tìm thấy `rguard`):

```sh
echo "alias rguard='sudo /system/bin/sh /data/adb/modules/root_guard/bin/rg'" >> ~/.bashrc && source ~/.bashrc
```

Gộp nhiều lệnh trên một dòng bằng dấu `;`, ví dụ
`rguard baseline; rguard check`.

Ghi chú phiên bản: *(v2.12)* = có từ Root Guard v2.12; *(KPM 0.12)* = cần RootGuardK 0.12.0. Lệnh không ghi gì có từ
v2.5 trở về trước. Xem phiên bản đang cài: APatch › APModule › Root Guard. Chi tiết từng bản: [Lịch sử vá](changelog.md).

## Hằng ngày

* `rguard check`: kiểm tra toàn máy và cảnh báo sớm *(cảnh báo sớm từ v2.9, thêm mục ở v2.10, v2.14)*.
* `rguard baseline`: ghi mốc mới. Chạy lần đầu, và sau mỗi lần bạn cập nhật APatch, cấp quyền hay cài app hợp lệ.
  * Đang có cảnh báo thay đổi thì hỏi lại, gõ `dong y` mới ghi *(v2.10)*. `rguard baseline -y`: bỏ qua câu hỏi.
  * Cần mở bảo trì (`maint`) trước *(v2.11, KPM 0.12)*.
* `rguard status`: module bị cách ly và lý do.
* `rguard term motd on|off|show`: lời chào đầu phiên của shell root trong app (tắt = tệp `$RG_DATA/term/.hush`).
* `rguard lang [vi|en|auto]` *(v2.22)*: ngôn ngữ của rguard, thông báo và WebUI. `auto` (mặc định): máy đặt tiếng Việt
  thì tiếng Việt, còn lại tiếng Anh. Lựa chọn lưu ở `/data/adb/root_guard/lang` và gửi cho app. `guard.log` luôn tiếng Việt.
* `rguard kpm log`: RootGuardK đã chặn gì, ai làm. Cảnh báo chặn ghi kể luôn tên tệp *(v2.14.1)*.
* `rguard log [số dòng]` *(v2.16)*: xem nhật ký Root Guard. `rguard log verify`: kiểm nhật ký có bị sửa/xoá không.
  Mỗi dòng gửi mã băm cho RootGuardK *(KPM 0.14)*, nhân giữ đầu chuỗi nên tiến trình root không xoá dấu vết được mà
  không lộ. `guard.log` chỉ ghi thêm được (cờ `chattr +a`, đặt lúc khởi động; KPM chặn gỡ cờ). Máy có pstore thì kiểm
  được cả nhật ký lần chạy trước. `rguard check` tự kiểm.

## Cài module và chạy script

* `rguard scan <file.zip>`: quét module trước khi cài *(đánh dấu Zygisk, WebUI, CA v2.9; app/tệp hệ thống v2.14;
  init `.rc` v2.14.2)*.
* `rguard scan <file.sh>`: quét một script trước khi chạy *(v2.9)*.
* `rguard run <file.sh> [tham số]` *(v2.12)*: quét rồi mới chạy. Có dấu hiệu nguy hiểm thì dừng lại, phải gõ `chay` mới
  chạy. Luôn chạy đúng bản đã quét. **Thay cho `sudo sh file.sh`.**
  Từ chối chương trình đóng (ELF) và tệp không phải script shell: `.py`, `.js`, `.apk`, `.kpm`, `.img`… *(v2.14.2)*.
* `rguard approve <id|all>`: duyệt module bị giữ lại *(cần `maint` từ v2.11)*.
* `rguard strict on|off`: giữ lại mọi bản cập nhật module chờ bạn duyệt *(cần `maint` từ v2.11)*.

## Cổng root và bảo vệ bộ nhớ (cần `maint`)

* `rguard sugate`: trạng thái. `rguard sugate setup`: đặt PIN. `rguard sugate totp`: bật mã dùng một lần (app xác thực TOTP).
  `rguard sugate off`: tắt cổng.
  `rguard sugate mode pin|totp|pin+totp` *(v2.6)*: đổi chế độ.
  `rguard sugate add <gói>` *(v2.44)*: đưa một app root vào sau cổng (tối đa 8 uid).
  `rguard sugate clean` *(v2.48)*: bỏ uid của app đã gỡ khỏi danh sách cổng. Tự làm khi app đồng bộ lúc đang mở `maint`; uid còn được APatch cấp root thì giữ lại.
  `rguard sugate totp-app`: chỉ cho app Root Guard (giao khoá TOTP qua đường ống, cần `maint`, không in ra màn hình).
* `rguard protect` *(v2.6, KPM 0.10)*: danh sách app được bảo vệ. `rguard protect add|del <gói>`: thêm/bớt.

## Quản lý app *(v2.26; trong app: nút nổi › Quản lý app)*

* `rguard app stop|disable|enable|uninstall|clear <gói>`: buộc dừng, tắt/bật, gỡ, xoá dữ liệu.
  App hệ thống: `rguard app uninstall-user <gói>` (gỡ cho người dùng 0), hoàn tác `rguard app restore <gói>`.
  Không bao giờ động tới chính Root Guard; APatch không gỡ/tắt/xoá/cách ly được; gói lõi (SystemUI, Cài đặt,
  trình khởi chạy…) phải thêm `-f`.
* `rguard app quarantine|unquarantine <gói>`: cách ly = buộc dừng + tạm treo + thu hồi quyền khi chạy (+ chặn mạng
  nếu có `rguard fw`); bỏ cách ly trả lại đúng như cũ (bản ghi trong `root_guard/quarantine/`).
* `rguard app perms <gói>`, `rguard app grant|revoke <gói> <quyền>`, `rguard app appop <gói> <OP> allow|ignore`.
* `rguard app list [root]`: gói, uid, root, theo dõi, cách ly.
* `rguard app watch [add|del|accept <gói>]` (cần `maint`): `rguard check` so phiên bản, chữ ký, quyền, root với mốc
  (`baseline/appw/`) và báo qua thông báo; không chạy nền.
* `rguard auto [add <gói>|off|test]` *(v2.55)*: app tự động hoá, xem [Cổng root](root-gate.md#app-tự-động-hoá). `add` cần `maint` và RootGuardK đang chạy;
  `off` thu hồi bất cứ lúc nào; `test` diễn tập (không ghi gì); `test dong` đóng cổng root trước rồi mới thử.
* Mọi thao tác ghi `guard.log`. Dòng cuối cho app đọc: `OK` / `CAM` / `KHOA` / `LOI …`.

## Tường lửa theo app *(v2.26, cần root, không cần `maint`)*

* `rguard fw` / `rguard fw status`: iptables/ip6tables có dùng được không, số luật đang chạy, app bị chặn.
  `rguard fw list`: chỉ danh sách.
* `rguard fw block <gói|uid> [-f]`: chặn mọi kết nối (Wi-Fi + di động, IPv4 + IPv6, mọi người dùng/hồ sơ) của app;
  127.0.0.1 vẫn thông. Từ chối uid < 10000 (root, system, dịch vụ mạng) và app Root Guard (trừ `-f`).
  `rguard fw allow <gói|uid>`: cho lại. `rguard fw quarantine-net <gói>`: chặn + buộc dừng app (đánh dấu "cách ly mạng").
* `rguard fw on|off`: bật/tắt cả tường lửa, giữ danh sách. `rguard test fw`: tự kiểm bằng uid giả (có trong selftest).
* Cách làm: chuỗi `RG_FW` (bảng filter, nhảy từ đầu `OUTPUT`), luật `-m owner --uid-owner`. Danh sách ở
  `/data/adb/root_guard/fw`, nạp lại **một lần** lúc khởi động (`service.sh`), không chạy nền. Mọi thay đổi ghi vào
  `guard.log`. `rguard check` báo nếu có danh sách mà luật không chạy, và báo **proxy HTTP toàn hệ thống**.
* Giới hạn: app nhờ tiến trình khác tải hộ (Trình tải xuống của hệ thống, dịch vụ Google…) hay phân giải tên miền qua
  `netd` không bị chặn phần đó; root khác vẫn gỡ được luật (`rguard check` sẽ báo).

## Diễn tập (vô hại)

* `rguard part` *(v2.49)*: phân vùng: cỡ, mức nguy hiểm, bootloader khoá hay mở, cờ và khoá ký vbmeta, máy này nạp tệp tuỳ biến thì ra sao. `rguard part state`: chỉ phần kết luận.
* `rguard part save <tên>` | `part export <tên>` | `part write <tên> <tệp>` | `part files <tên>` | `part del <bản sao>` *(v2.49)*: sao lưu vào kho riêng, xuất ra Download, nạp tệp
  (tự kiểm, tự sao lưu, gõ lại tên để xác nhận, đọc lại so từng byte), xem tệp nạp được, xoá bản sao. Ghi cần `maint het` nếu RootGuardK đang chạy.
* `rguard cpu [giây]` *(v2.52)*: app nào đang làm nặng máy (trung bình, 1.00 = trọn một nhân CPU) và app nào dùng CPU nhiều nhất từ lúc bật máy. Trong app: nút nổi › Tiến trình nền.
* `rguard module [on|off|rm|undo|info <id>]` *(v2.54)*: danh sách mô-đun như trong SukiSU / APatch, ai tắt và vì sao; bật, tắt, gỡ, hoàn tác gỡ. Có hiệu lực sau khi khởi động lại.
* `rguard maint on|het|off` *(v2.54, SukiSU)*: mở, đóng bảo trì. Chỉ nhận trong app Root Guard, Termux bị từ chối.
* `rguard kernel` *(v2.42)*: khám nhân: thiếu gì, mất lớp nào, móc nào đặt được mà không chạy, người dựng nhân cần bật mục nào. Chỉ đọc; chưa nạp RootGuardK cũng chạy được.
* `rguard kernel xuat [boot.img]` *(v2.42)*: tách nhân gốc ra `Download/RootGuard_kernel` để đính kèm bài GitHub. Kiểm boot đã vá APatch chưa, gỡ phần vá; còn dấu vết là không xuất.
* `rguard job xem` *(v2.42)*: xem việc đang chạy (bấm từ app hay gõ ở terminal khác) mà không chạy thêm bản nào. Ctrl+C chỉ thôi xem.
* `rguard device`: thông tin máy để nhờ hỗ trợ khi nhân chưa được thử *(v2.40)*, kèm kết quả `test kpm` và lần sập nhân gần nhất *(v2.41)*. Xem [Máy nào chạy được](compat.md).
* `rguard test kpm`: các lớp chặn của KPM *(9, khoá mốc: v2.11; 10-13, bộ quét virus, gắn đè, tên dài, cả ổ đĩa: v2.40; 14, phân vùng phần cứng: v2.41)*. Kết quả được giữ lại để gửi giúp.
* `rguard test su`: đóng vai từng app có root để chắc không app nào bị mất root.
* `rguard test sugate` *(v2.6)*: diễn tập tấn công vào cổng root PIN + mã.
* `rguard test protect` *(v2.6)*: đọc trộm bộ nhớ app được bảo vệ.
* `rguard test fw` *(v2.26)*: tường lửa từ chối uid hệ thống, nạp/gỡ luật thử trên IPv4/IPv6.
* `rguard test redteam`: đóng vai kẻ tấn công đã có root (module độc, app được cấp su) thử vượt Root Guard.
* `rguard test canhbao` *(v2.9)*: cảnh báo sớm (chỉ đọc). Từ v2.14 khoảng 16 mục (tuỳ máy có mục để thử). Từ v2.41 luôn gửi một thông báo thật và kiểm nó có hiện không.
* `rguard test boot` rồi `rguard test boot-result`: diễn tập qua một lần khởi động thật. `rguard test clean`: dọn mẫu thử.

## Thông báo

* Sau mỗi lần khởi động, Root Guard tự kiểm tra và **bật thông báo cho mọi cảnh báo mới** (kể cả mức CHÚ Ý) *(v2.13)*.
  Cảnh báo đã báo rồi thì không báo lại.
* `rguard notify test` *(v2.13)*: gửi một thông báo thử. Không thấy gì thì vào Cài đặt › Ứng dụng › **Shell** › bật
  thông báo (Root Guard gửi thông báo dưới tên app Shell).
* `rguard watch on|off` *(v2.13)*: kiểm tra lại khi bạn **tắt màn hình**, tối đa mỗi 3 giờ một lần (mặc định **tắt**).
  Chỉ chờ sự kiện tắt màn hình, không quét liên tục. `rguard watch every <giờ>` để đổi khoảng cách.
* `rguard suwatch on|off` *(v2.15)*: **báo ngay** khi có app mới được cấp root (mặc định **bật**). Chỉ chờ sự kiện:
  APatch ghi danh sách su, hoặc RootGuardK *(KPM 0.13)* thấy uid mới vào danh sách su. Không có KPM thì chỉ có cách
  thứ nhất. `rguard suwatch` xem trạng thái.
* `rguard job <lệnh rguard>` *(v2.38)*: chạy một lệnh tách nền, in tiến độ cho app (`@P xong tổng nhãn`, `@E mã thoát`). `job attach`: xem lại
  việc đang chạy; `job stop`: dừng. Lệnh cần gõ phím bị từ chối.
* `rguard passive [on|off <mục>]` *(v2.26)*: bật/tắt rà quét thụ động khi máy giật/lỗi. Mục: `boot` (kiểm sau khởi
  động), `notify` (thông báo khi có thay đổi), `suwatch`, `screen` (= `watch`), `net` (quét cổng mạng trong check).
  Không đối số: xem trạng thái. App: Cài đặt › Giám sát và thông báo.
* `rguard check` *(v2.26)*: in `[OK]` trước, rồi `[THÔNG TIN]`, `[CHÚ Ý]`, **`[NGUY HIỂM]` cuối** (sát dấu nhắc).

## Cập nhật

Trong terminal của app: lời chào hiện khung **CÓ BẢN CẬP NHẬT** khi có bản mới; `rguard update install` hỏi y/n trước khi cài và hỏi có khởi động lại không.

* App › **Kiểm tra cập nhật**, hoặc `rguard update` *(v2.24)*: so module, RootGuardK và app với Release mới nhất trên
  GitHub (cần mạng; dùng `curl` của app). Dòng cuối cho máy đọc: `UPDATE_AVAILABLE module=… kpm=… app=…`
  (`-` = không có bản mới) hoặc `UPDATE_NONE`.
* `rguard update install [all|module|kpm|app]` *(v2.24)*: tải về `/data/adb/root_guard/update`, đối chiếu **mọi** tệp
  với `SHA256SUMS.txt` rồi mới cài. Module (qua `apd`) cần `maint`. **RootGuardK chỉ được tải về** `Download/RootGuard_update`, không
  bao giờ tự cài *(v2.41)*: bạn tự Load trong APatch. App cài bằng `pm install` (Android buộc cùng chữ ký); app tự đóng và mở lại.
  Không bao giờ tự khởi động lại: module mới có hiệu lực sau lần khởi động sau.
  App Root Guard Tools đã gộp vào app chính, `rguard` không cài hay cập nhật nó nữa *(v2.48)*.
* APatch hiện nút **Cập nhật** khi có bản mới *(v2.11)*. Không bao giờ tự cài; muốn cài thì `maint` trước.
* `rguard update off|on` *(v2.11)*: tắt/bật nút nhắc này và việc tự hỏi GitHub tối đa 3 giờ một lần (lựa chọn được giữ qua các lần cập nhật).

## Quét virus (thử nghiệm)

Không cần KPM: chỉ cần module + root. Hướng dẫn đầy đủ: [virus-scan.md](virus-scan.md).

* `rguard av`: trạng thái bộ quét. `rguard av update`: tải bộ quét từ release `av-v*` (YARA aarch64, luật, mã băm APK độc),
  kiểm SHA256. `rguard av scan` (app người dùng cài) | `scan all` (cả app hệ thống) | `scan <gói|tệp|thư mục>…` (một hoặc nhiều). Dòng cuối:
  `AV_SCAN <số mục> <nguy hiểm> <nghi vấn>`. Chỉ luật `RG_MAL_*`, mã băm và ClamAV là nguy hiểm; luật khác chỉ là nghi vấn (app thật cũng có thể làm vậy).
* Người bảo trì: tạo tag `av-v1` (pre-release). Muốn có danh sách mã băm: tạo tài khoản miễn phí ở abuse.ch, dán Auth-Key
  vào Secrets tên `ABUSECH_AUTH_KEY`. CI tự cộng dồn mã băm hằng ngày vào release `av-v*` mới nhất.
* `rguard av scan files`: quét APK, zip, `.so`, `.dex` trong Download (chưa cài). Mọi lần quét APK đều xem cả `.so` arm64.
* `rguard av last`: kết quả lần quét gần nhất. `rguard av stop`: dừng lượt đang chạy. `rguard av test`: thử bộ quét bằng mẫu vô hại.
  Quét chạy nền: đóng cổng, thoát terminal hay Ctrl+C chỉ thôi xem, không dừng quét. Mỗi lúc chỉ một lượt quét.
* `rguard av watch on|off`: tự quét app mới cài (chờ sự kiện, không chạy vòng); thấy mã độc hoặc nghi vấn thì gửi thông báo.
* `rguard av clamav install`: tải thêm ClamAV (tuỳ chọn; khoảng 120 MB kho mẫu, dùng khoảng 1 GB RAM khi quét). Kho mẫu tải thẳng từ máy chủ ClamAV. Có ClamAV thì `rguard av scan` dùng thêm ClamAV (tự quét app mới thì không, vì nặng). `rguard av clamav update` cập nhật kho mẫu (tối đa một lần mỗi 4 giờ), `rguard av clamav remove` xoá.

## Camera và micro

* `rguard privacy`: app có quyền camera/micro, lần dùng gần nhất. `rguard privacy revoke <gói>`: thu hồi cả hai và buộc
  dừng. `rguard privacy allow|unallow <gói>`: tắt/bật báo cho app đó. `rguard privacy mode now|change|off`: báo mỗi
  lần / chỉ lần đầu / tắt. `rguard alerts level relaxed|balanced|strict`: mức giám sát Nhẹ /
  Cân bằng / Nghiêm ngặt; `rguard alerts`: xem mức và CPU phần nền đã dùng. `rguard privacy probe`: dòng log liên quan (gửi kèm khi báo micro bị sót).

## Phương thức bảo mật (luật quét)

* `rguard rules`: xem số luật gốc và luật tải thêm. `rguard rules check`: có bản mới không. `rguard rules update`:
  tải `rules.txt` từ release `rules-v*` mới nhất, kiểm SHA256 và từng dòng, rồi dùng **thêm** cùng luật gốc.
  Dòng cuối cho máy đọc: `RULES_DONE <tag>` / `RULES_NONE` / `RULES_AVAILABLE <tag>` / `RULES_ERROR <lý do>`.
  Trong app: tab **Kiểm tra** > **Cập nhật phương thức bảo mật**.
* Phát hành luật mới (người bảo trì): sửa `modules/root_guard/bin/rules.txt` trên `main`, tạo tag `rules-vN`
  (pre-release, không đặt latest); CI `rules.yml` kiểm luật và gắn tệp.

## Gói thêm cho terminal root

* `rguard pkg list|search <chữ>|info <gói>|install <gói...>|remove <gói>|update`: tree, zstd, xz, sqlite3, tmux từ
  Release `pkgs-v*` của kho, kiểm SHA256 trước khi cài; chỉ dùng trong terminal root. Dòng cuối cho máy đọc:
  `PKG_DONE` / `PKG_ERROR <lý do>`. Chi tiết: [packages.md](packages.md).

## Logo trạng thái (beta, chỉ Red Magic 5G/5S)

* `rguard splash tao` *(v2.8, beta)*: tạo nền từ splash gốc của máy và bật.
* `rguard splash restore`: trả logo gốc và tắt tự cập nhật. `rguard splash off|on`: tắt/bật.
* `rguard splash`: vẽ lại ngay. `rguard splash show`: xem trước. `rguard splash why`: kết quả kiểm tra đã tạo ra logo.
* `rguard bl`: trạng thái đồng bộ độ sáng hoạt ảnh tắt máy/khởi động. `rguard bl off|on`: tắt/bật (tắt mặc định, vì tốn CPU).
* Không vẽ lại logo khi đang mở bảo trì *(v2.10)*.

## KPM trong Termux

* `rguard kpm`: trạng thái (tự nạp / đang bị cất / nạp tay).
* `rguard kpm why`: giải thích bằng chữ vì sao APatch báo lỗi (vd -5) hoặc thao tác không ăn *(v2.41.1)*.
* `rguard kpm park`: cất KPM, lần khởi động sau **không** tự nạp. `rguard kpm restore`: trả lại tự nạp.

## Ô Điều khiển của RootGuardK (APatch › KPModule › RootGuardK)

* `maint`: mở bảo trì 15 phút, chỉ cho app APatch và app Root Guard *(0.21)*. `maint het`: mở hết 5 phút cho mọi tiến trình root
  (Termux, `adb`, app flash kernel, module đặt script khởi động). `seal`: đóng bảo trì. Khởi động lại cũng tự đóng.
* `su <PIN> [mã] [phút]`: mở cổng root (`[mã]` 6 số từ app xác thực, KPM 0.9). `dong`: đóng cổng.
* `lock` / `unlock` (hoặc `monitor`): bật/tắt các lớp chặn. `reset`: đặt lại bộ đếm. Để trống: xem trạng thái.
* Ô tham số khi **Load** bằng tay: bình thường để trống; `monitor` = chỉ ghi lại, `sealed` = khoá zygote ngay.

Toàn bộ lệnh: `rguard help` và `rguard help kpm`.
