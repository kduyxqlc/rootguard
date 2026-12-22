# App Root Guard (beta)

[← Về trang chính](../README.md)

App Android đi kèm module Root Guard: xem trạng thái, nhận thông báo, duyệt module và **terminal riêng** thay cho
Termux. Tải `RootGuard_app_<phiên bản>.apk` ở [Releases](https://github.com/kduyxqlc/rootguard/releases).

## Cài lần đầu

1. Nạp RootGuardK, cài module Root Guard trong APatch, khởi động lại, cài APK.
2. APatch › Siêu người dùng › bật **Root Guard**.
3. APatch › KPModule › RootGuardK › Điều khiển › gõ `maint`.
4. Trong app: **Cài đặt › Thiết lập cổng root**, đặt PIN. App tự được đưa vào cổng: **chỉ có root khi bạn mở cổng**.
   Từ đó mở cổng ở **Trang chủ › Mở bằng PIN**. Đã có PIN từ trước: gõ `rguard app link` trong Terminal.

## Ngôn ngữ

Cài đặt › Giao diện › **Ngôn ngữ**: **Tiếng Việt**, **English** hoặc **Theo máy** (mặc định; máy đặt tiếng Việt thì tiếng Việt,
còn lại tiếng Anh). Cổng đang mở thì app chạy `rguard lang …` để thông báo và lệnh rguard đổi theo; gõ `rguard lang …`
trong terminal thì app theo ở lần mở sau. Báo lỗi GitHub giữ tiếng Việt (gửi cho nhà phát triển).

Chữ **đã in** trong terminal không dịch lại khi đổi ngôn ngữ (terminal chỉ giữ chữ, không biết dòng nào là lời nhắn
nào); lệnh chạy **sau** khi đổi sẽ theo ngôn ngữ mới. Muốn xem lại: **Xoá màn** rồi chạy lại lệnh.

## Thành phần (thẻ ở Trang chủ)

App, module, KPM, cổng root, công cụ terminal chạy **độc lập**: thiếu phần nào thì phần còn lại vẫn chạy, thẻ ghi rõ
chức năng nào đang tắt vì thiếu phần đó. `rguard selftest` có mục `### thành phần` tương tự (phía module).

## Các tab (thanh dưới)

* **Trang chủ** (chỉ thông tin): trạng thái máy (nguy hiểm hiện trước), cổng root (**Mở bằng PIN**, **Đóng cổng**),
  Thành phần, nhật ký gần nhất. Góc trên: nút nhật ký (con bọ) và nút cập nhật (đỏ khi có bản mới).
* **Terminal**: terminal đầy đủ (thư viện terminal của Termux, Apache-2.0). Chữ bắt đầu ở đầu màn như Termux. Hàng lệnh
  nhanh (check, kpm log, log verify, redteam…) và hàng phím 2 dòng (mũi tên xếp như bàn phím, mỗi phím một ô).
  **Chọn chữ** (hoặc chạm giữ) để bôi đen rồi Sao chép; **Xoá màn** xoá cả phần đã cuộn. Vuốt không trôi quá ~3 màn;
  thanh cuộn bên phải kéo được, nút ↓ về cuối. Cổng mở thì vào thẳng shell root;
  cổng đóng thì vào shell thường và báo lý do. Chụm/xoè hai ngón để đổi cỡ chữ. Nút chạy lệnh bấm lúc terminal mới mở:
  lệnh chờ tới khi shell sẵn sàng (dải "Đang khởi động terminal…"). Đổi ngôn ngữ không ngắt lệnh đang chạy.
  Đầu mỗi phiên có lời chào ngắn (phiên bản, shell root hay thường, lệnh hay dùng, link tài liệu/báo lỗi). Ẩn: shell
  root `rguard term motd off`; shell thường `touch ~/.hushlogin`; hoặc `RG_NOMOTD=1`.
* **Tệp**: trình quản lý tệp (xem mục dưới).
* **Kiểm tra** (mọi việc quét):
  * **Máy**: kiểm tra máy, ghi mốc mới, diễn tập tấn công.
  * **Virus**: chọn app, chọn tệp, quét mọi app, **Thêm…** ([hướng dẫn](virus-scan.md)).
  * **Module và script lạ**: soát tệp trước khi cài, cập nhật luật soát, duyệt module đang bị cách ly (cần `maint`).
* **Web**: trình duyệt trong app.
* **Cài đặt** (mọi chức năng):
  * **Công cụ**: Quản lý app, Tường lửa, Camera & mic, Gói terminal.
  * **Cổng root và RootGuardK**: thiết lập cổng, vân tay, mã 6 số tự động, bảo trì, bảo vệ bộ nhớ app.
  * **Giám sát và thông báo**: mức giám sát, danh sách bỏ qua, bật/tắt từng mục rà soát tự động (`rguard passive`).
  * **Giao diện**, **Báo lỗi**, **Giới thiệu**.
  * **Nâng cao** (cho người rành, mục nào cũng có giải thích và hỏi lại): giữ mọi bản cập nhật module chờ duyệt, đổi cách mở
    cổng, đổi PIN/tắt cổng, tạm cất RootGuardK, logo khởi động, độ sáng lúc tắt/mở máy, diễn tập từng phần.
* **Nhật ký** (nút con bọ): nhật ký Root Guard và sự kiện RootGuardK, nút **Kiểm nhật ký**.

## Việc chạy ngay tại trang

Từ app 0.15 + module v2.38: quét virus, kiểm tra máy, cập nhật, Test toàn bộ, đổi cài đặt… chạy ngay trong thẻ vừa bấm: tiến độ,
đang làm gì, thời gian còn lại ước tính, 3 dòng log. Việc nào không đo được thì chỉ ghi "Đang làm…".

* **Xem chi tiết**: lệnh thật, log đầy đủ, sao chép, mở Terminal. **Dừng**: dừng việc (trừ lúc cập nhật, ghi mốc, đổi cổng root).
* Sang trang khác: thanh nhỏ phía trên thanh dưới, bấm **Xem** để quay lại. App bị đóng thì việc vẫn chạy tới cùng.
* Xong: kết quả bằng chữ dễ hiểu kèm nút xử lý. Cổng root đóng: **Mở bằng PIN và chạy tiếp**. Mỗi lúc chỉ chạy một việc.
* Vẫn ở **Terminal**: việc phải gõ (đặt PIN, cài module, chạy script, `rguard test sugate`) và lệnh bạn tự gõ. Module cũ hơn v2.38: mọi
  việc chạy trong Terminal như trước.

## Mở cổng bằng PIN trong app

App gửi PIN tới RootGuardK như WebUI; nhân chỉ nhận từ đúng uid của app đã `link` (dòng `app=` trong cấu hình cổng)
và vẫn giới hạn 5/10 lần sai. Kết quả trả về bằng mã lỗi, app không đọc được dmesg hay tệp cấu hình cổng.
Từ app 0.7 **mọi màn hình của app chặn chụp/quay màn hình** (cả ảnh xem trước ở Gần đây): muốn gửi log, dùng
**Sao chép log**.

**Mở bằng vân tay** (Android 9+, tuỳ chọn, mặc định tắt): bật công tắc trong Cài đặt, lần tới mở bằng PIN app hỏi
vân tay để lưu PIN. PIN được mã hoá bằng khoá trong AndroidKeyStore, khoá chỉ mở được bằng vân tay cho từng lần và tự
huỷ khi máy thêm vân tay mới (khi đó nhập PIN lại). PIN đã lưu mà nhân báo sai thì bị xoá. Tắt công tắc là xoá PIN đã lưu.
Thiếu điều kiện (chưa bật cổng, máy chưa có vân tay, cổng chỉ dùng mã, Android < 9, chưa có khoá mã 6 số) thì công tắc
mờ, dòng vàng dưới nói rõ thiếu gì; chạm dòng đó để tới đúng chỗ sửa (cài đặt vân tay, `rguard sugate setup`, Quản lý khoá).

**Mã 6 số tự động** (chế độ có mã): app tự tạo mã sau khi chạm vân tay, có sao lưu tệp `.rgbak` mã hoá bằng mật
khẩu - xem [Cổng root](root-gate.md#mã-6-số-do-app-root-guard-tạo-không-cần-app-xác-thực).

## Bộ công cụ trong terminal

bash, nano, less, curl, jq, git, vim, htop và busybox, dựng từ mã nguồn trong CI của dự án (ghim phiên bản và mã băm,
có attestation), không dùng apt hay kho gói bên ngoài. Applet nguy hiểm của busybox (mount, insmod, su…) bị tắt.

* **Shell thường** (cổng đóng): dùng thư mục của app.
* **Shell root** (cổng mở): `rguard` dựng môi trường riêng trong `/data/adb/root_guard/term`, lấy công cụ thẳng từ APK
  đã ký. Không đọc `.bashrc`, PATH hay cấu hình trong thư mục app, nên mã độc chạy dưới quyền app không cài sẵn được gì
  để chờ bạn mở cổng.
* **Mạng**: shell thường của app nay có mạng (app có quyền Internet từ 0.9, xem *Trình duyệt*); `curl`/`git` dùng được ở cả hai shell.

## Tab Tệp

* **Thường**: bộ nhớ trong, cần quyền "Quản lý mọi tệp" (app hỏi kèm giải thích). **ROOT** (bấm nút chế độ, cần cổng
  mở): cả máy qua `su`. Đường dẫn bấm từng đoạn để lên; lọc, sắp xếp, hiện tệp ẩn, dấu trang (Download, `/data/adb`,
  thư mục module…). Bấm giữ để chọn nhiều.
* Chép / cắt / dán, đổi tên, xoá (hỏi lại; xoá bằng root hỏi lần hai; liên kết chỉ xoá chính nó), thư mục/tệp mới,
  thuộc tính (quyền, chủ, SELinux, SHA-256, dung lượng thư mục), chmod (root).
* Nén zip / tar.gz / tar, xem và giải nén (từ chối mục `../`, đường tuyệt đối, liên kết trong tar).
* Xem/sửa văn bản nhỏ (≤ 1 MB, UTF-8), mở trong nano, mở bằng app khác / chia sẻ (chỉ tệp ở bộ nhớ trong, chỉ đọc).
* **Quét bằng Root Guard** (.sh/.zip), **Cài module** (quét trước, gõ `cai` để cài bằng APatch), **Chạy an toàn**
  (`rguard run`). **Terminal: cd tới đây / dán đường dẫn**.
* App khác **Chia sẻ** tệp tới Root Guard: tệp được chép vào `Download/RootGuard` rồi mở bảng thao tác.
* Vùng RootGuardK khoá ngoài bảo trì báo "cần bảo trì" thay vì lỗi khó hiểu.

Cùng tiện ích trong **cả hai** shell của terminal: `x <tệp nén> [thư mục]`, `pack <ra.tar.gz|.tar|.zip> <tệp…>`,
`sha <tệp>`, `scan <tệp>` (= `rguard scan`), `fm [đường]` (mở tab Tệp tại đó).

## Trình duyệt và tường lửa

**Trình duyệt** trong app, để tải tệp/module và chép lệnh từ GitHub mà không rời app:

* Thanh địa chỉ (gõ địa chỉ hoặc từ khoá để tìm), nhiều thẻ (tối đa 8), dấu trang, tìm trong trang, cỡ chữ, bản máy tính.
* **Chạm ổ khoá** mở bảng **Trang này**: chứng chỉ, đã chặn gì, và công tắc **riêng cho trang đó** (chặn quảng cáo, JavaScript,
  cookie bên thứ ba), xoá cookie của trang. Lựa chọn chung nằm trong Menu.
* **Chặn quảng cáo, theo dõi** (công tắc, bật sẵn): chặn phần tải kèm từ bên thứ ba theo danh sách tự soạn đi kèm app
  (`WebShield`), không tải danh sách ngoài, không gửi địa chỉ bạn xem đi đâu. Không chặn được quảng cáo do chính trang đó phục vụ.
* **Chế độ riêng tư** (công tắc, cần Android 9+): cửa sổ viền tím ở tiến trình và thư mục dữ liệu riêng; đóng cửa sổ hoặc tắt công
  tắc là xoá cookie, lịch sử, bộ nhớ đệm. Bị hệ thống dừng giữa chừng thì lần mở app sau xoá nốt. Tệp đã tải và dấu trang vẫn còn;
  nhà mạng và trang web vẫn thấy kết nối của bạn.
* **Tự mở lại thẻ**: Android đóng trình duyệt giữa chừng thì lần mở sau các thẻ được dựng lại (chỉ tải thẻ đang xem). Tự đóng trình duyệt
  hoặc xoá dữ liệu duyệt web thì danh sách này bị xoá; chế độ riêng tư không ghi. Trang làm trình duyệt chết hai lần liền sẽ không tự mở nữa.
* **Cảnh báo tên miền giả**: địa chỉ bắt chước vài trang quen thuộc (sai một chữ, thay chữ bằng số, trộn bảng chữ cái, tên thật đứng
  trước tên miền lạ) thì dừng và hỏi trước khi tải. Danh sách ngắn nên không cảnh báo không có nghĩa là trang thật.
* **Tải về**: lưu vào `Download/RootGuard/`. Module, script, app được **tự quét ngay khi tải xong** (công tắc; cần cổng root đang
  mở và trình duyệt còn mở); kết quả nằm ngay dưới tên tệp. Cổng đóng thì ghi "Chưa quét" và có nút mở cổng. Quét lỗi không bao giờ
  được báo là sạch. Trình duyệt không tự gọi root: nó nhờ tiến trình chính (`ScanService`, chỉ nhận tệp trong Download).
* Giữ lâu liên kết: sao chép, mở thẻ mới, tải. Bôi đen chữ → **Gửi vào Terminal**; hoặc bấm Copy trên GitHub rồi Menu ›
  **Dán lệnh từ bộ nhớ tạm**. Lệnh được hiện trước, gộp thành **một dòng** (bỏ dòng trống, chú thích, ký tự ẩn) và chỉ
  **dán**, không bao giờ tự chạy: bạn đọc rồi tự bấm Enter.
* An toàn: chạy ở **tiến trình riêng** (`:web`), tiến trình chính (PIN, khoá TOTP) tắt hẳn WebView. Chỉ https (http tự
  thử bản https, không có thì báo và gợi ý trình duyệt ngoài); chứng chỉ lỗi là dừng, không có nút "vẫn vào"; không tin
  CA người dùng cài; Safe Browsing; cookie bên thứ ba tắt (bật được, chung hoặc từng trang); không camera/micro/vị trí; không tự điền; chặn chụp
  màn hình; không cầu nối JavaScript ↔ app; không đọc `file:`/`content:`. Trang muốn mở app khác (`intent://`,
  `market://`, `mailto:`…) phải hỏi bạn, và không bao giờ được mở chính Root Guard. Menu: **Xoá dữ liệu duyệt web**.
* Tương thích trang mới: dùng **WebView của hệ thống** (Chromium, tự cập nhật qua Play "Android System WebView"). Log
  chẩn đoán hiện phiên bản; WebView cũ thì nhắc cập nhật. Đăng nhập Google trong WebView có thể bị Google từ
  chối (chính sách của Google, Root Guard không lách).

**Tường lửa theo app** (cần module Root Guard v2.26+, đổi cần cổng root mở; cổng đóng thì chỉ xem): danh sách app có
quyền Internet kèm biểu tượng và tên, công tắc **Chặn** từng app (Wi-Fi + di động, IPv4 + IPv6), công tắc bật/tắt cả
tường lửa, tìm kiếm, "Hiện cả app hệ thống". App đang bị chặn nằm đầu danh sách. Lệnh tương ứng: `rguard fw …`
(xem [commands](commands.md)). Không cho chặn app hệ thống (uid < 10000) và chính Root Guard (trừ `-f`).

## Báo lỗi / chẩn đoán

Trong **Cài đặt**, có trong mọi bản:

* **Test toàn bộ**: chạy `rguard selftest` (mọi bài diễn tập, môi trường, bộ công cụ, `rguard check`, hiệu năng /
  ổn định; cần cổng root đang mở, vài phút). Log ở `/sdcard/Download/RootGuard_test_<giờ>.txt`, đã lọc dòng PIN/mã/khoá.
* **Kiểm tra cập nhật**: chạy `rguard update` trong terminal; có bản mới thì hiện nút **Cài cập nhật**
  (`rguard update install`).
* **Kiểm app**: tự kiểm phía app (Keystore, vân tay, PIN vân tay/khoá mã 6 số có lưu không - không bao giờ nội dung,
  quyền bộ nhớ, tab Tệp ở chế độ root, chặn chụp màn, thông báo, phiên bản app/module/KPM, bộ công cụ terminal, cập
  nhật). Tự chạy khi Test toàn bộ xong; dòng trượt hiện ngay trên thẻ. Thành phần `### app` trong log và báo lỗi.
* **Gửi tệp log**: soạn log thành tệp rồi mở bảng chia sẻ (Messenger, Zalo, email…). Gửi riêng cho tác giả, đừng đăng công khai.
  Chưa dùng GitHub: Cài đặt › Giới thiệu › **Liên hệ tác giả qua Facebook**.
* **Sao chép log**: chép log (kèm phần `### app`, thời gian khởi động và lần văng gần nhất của app) vào bộ nhớ tạm.
* **Báo lỗi trên GitHub**: hiện trước **đúng nội dung sẽ đăng công khai**, rồi mở trình duyệt tới trang tạo issue
  (cần tài khoản GitHub; app không tự gửi gì). Nội dung chỉ gồm tên máy, phiên bản Android/
  module/KPM/app, số đạt/trượt từng bài, vài số đo hiệu năng và lỗi văng của app đã lọc. Không có tên app khác, đường
  dẫn, IP/MAC, số máy, mã băm hay dòng PIN/mã. Đính kèm tệp log đầy đủ nếu muốn: xem lại trước, tệp có thể có tên app.

Phần hiệu năng của selftest: mốc khởi động (`ro.boottime.*`, các bước của Root Guard), văng/ANR 48 giờ qua (dropbox,
`logcat -b crash`), thời gian mở và khung hình giật của app, chi phí `open`/`stat` (µs), tải, nhiệt, bộ nhớ. Không
đo bằng `am start -S` vì lệnh này tắt app (selftest thường chạy trong terminal của app): thời gian mở lấy từ logcat.

## Thông báo

Có app thì Root Guard gửi thông báo qua app (hiện dưới tên **Root Guard**), không qua Shell nữa. Chỉ tiến trình root
gửi được: bộ nhận đòi một quyền mà app thường không có.

## Riêng tư

Quyền Internet (từ 0.9) chỉ dùng cho trình duyệt (tiến trình riêng) và trình tải xuống của hệ thống; app không gửi
dữ liệu đi đâu. Trạng thái do `rguard` (root) chép vào thư mục riêng của app; app không tự đọc
`/data/adb` (trừ tab Tệp ở chế độ ROOT, khi chính bạn mở cổng và bấm vào). Lệnh: `rguard app` (xem tình trạng), `rguard app sync` (gửi lại trạng thái).
