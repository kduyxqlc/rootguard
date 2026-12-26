# Công cụ trong app Root Guard

[← Về trang chính](../README.md) · [App Root Guard](app.md)

Từ app 0.25.0, mọi công cụ của **Root Guard Tools** nằm ngay trong app Root Guard. App Tools không ra bản mới nữa.

## Đang có app Root Guard Tools

1. Cập nhật app Root Guard và module, rồi khởi động lại.
2. Chép tệp cần giữ trong thư mục nhà của Tools ra chỗ khác, ví dụ `Download`. Gỡ app là các tệp này mất. Thẻ **Tools đã gộp vào đây** ở Trang chủ có
   nút mở thẳng tới đó (cần mở cổng root).
3. Gỡ Tools. Tệp trong thư mục nhà của **shell root** (`/data/adb/root_guard/term_tools/home`) được tự chuyển sang `/data/adb/root_guard/term/home/tu-tools`.
4. Lần tới bạn mở `maint`, Root Guard tự bỏ uid cũ của Tools khỏi danh sách cổng root, vì Android có thể cấp lại uid đó cho app khác. Làm tay:
   `rguard sugate clean`.

Chưa gỡ cũng không sao: Tools cũ vẫn chạy và vẫn nằm sau cổng PIN như trước.

## Nút nổi

Chạm để mở bánh xe rồi chọn; hoặc giữ, vuốt vòng tới mục cần mở và thả ra. Bánh xe dừng ở mục đầu và mục cuối. Cài đặt › **Nút nổi**: đặt bên trái, xếp lại thứ tự, hoặc tắt (khi đó các
mục hiện thành nút trong Cài đặt).

* **Terminal**, **Tệp**, **Nhật ký máy**
* **Quản lý app**, **Tường lửa**, **Gói lệnh**
* **Thông tin máy**, **Tiến trình nền**, **Đo giật**, **Phân vùng**
* **Kiểm tra app**, **Kiểm tra APK**, **Tra lỗi**

Không cấp root vẫn dùng được: shell thường, tệp trong bộ nhớ máy, log của chính app.

## Terminal

* **Tối đa 12 phiên**, đặt tên được (chạm phiên đang mở). `●` = đang chạy lệnh, `✕` = lệnh trước lỗi, `#` = root, `🔒` = đang khoá.
* **Cổng đóng thì khoá, không giết**: phiên root bị che, không xem và không gõ được; lệnh bên trong chạy tiếp. Nhập PIN là hiện lại nguyên chỗ cũ.
  Nghĩa là lệnh đã chạy giữ quyền root tới khi xong. Muốn dừng hẳn: **Đóng phiên này**.
* **Mở bằng PIN / Gia hạn** ngay trên trang. Báo trước 5 phút khi cổng sắp đóng.
* **Rời app**: có lệnh đang chạy thì một thông báo giữ cho Android không tắt, lệnh chạy quá 15 giây thì báo khi xong (được hay lỗi mã mấy), rồi tự
  thôi. Lúc rảnh không chạy gì, trừ khi bật **Luôn giữ phiên**.
* Hàng ký hiệu, Home/End/PgUp/PgDn, F1 – F12, CTRL, ALT. Giữ phím mũi tên thì lặp lại.
* **Giao diện**: Cài đặt › Terminal › **Giao diện**. Có đủ 12 bộ màu của NewTerm (terminal trên iOS jailbreak): Basic, Basic (Dark), Grass, Homebrew, kirb, Man Page, Novel,
  Ocean, Pro, Red Sands, Silver Aerogel, VSCode; hàng phím và thẻ đổi theo kiểu iOS.
* **Phông**: cũng ở đó. 7 kiểu có sẵn, đều đủ chữ tiếng Việt, hoặc **cài phông từ tệp** `.ttf`, `.otf`. Phông hẹp (Inconsolata Condensed) cho nhiều cột hơn trên màn hình điện thoại.
* **Chuông**: rung, tiếng bíp khi chương trình cần bạn chú ý (vd bấm TAB mà không có gì để điền).
* **Tìm** chữ trong mọi thứ đã in ra. **Chạm một liên kết**: hiện đủ địa chỉ rồi mới hỏi mở hay chép. **Chạm hai lần**: chọn một từ. Chụm hai ngón: đổi cỡ chữ, nhớ cho lần sau.
* Đang xem lại phía trên thì đứng yên, kể cả khi lệnh còn in ra; gõ phím hoặc bấm **↓** để về cuối.
* **Gõ tiếng Việt**: bật trong Cài đặt nếu bàn phím không cho gõ Telex/VNI ở terminal. Bật rồi thì giữ phím cách và kéo để dời con trỏ (Gboard).
* Dán nhiều dòng vào shell chạy ngay từng dòng thì app hỏi trước. Chương trình không tự ghi được bộ nhớ tạm trừ khi bạn cho phép.
* Muốn biết bên trong: [Terminal hoạt động thế nào](terminal.md).

## Nhật ký máy, Tiến trình nền, Thông tin máy, Đo giật

* **Nhật ký máy**: log Android hoặc log nhân, lọc theo chữ, mức, app; nhảy tới lỗi trước/sau. Chép hay gửi thì mật khẩu, mã, email, số dài được che; vẫn
  nên đọc lại. Dòng có superkey không bao giờ hiện. **Giải thích lỗi** tìm lỗi đã biết trong các dòng đang hiện.
* **Thông tin máy**: chip, từng cụm nhân và xung đang chạy, đồ hoạ, RAM, chip nhớ và độ mòn, màn hình, pin (dung lượng còn lại, số lần sạc), camera, cảm biến; bootloader
  khoá hay mở, cờ vbmeta và máy này nạp tệp tuỳ biến thì ra sao. Không đọc IMEI, số máy, địa chỉ MAC.
* **Tiến trình nền** (trước 0.26 tên là Thông tin máy): app nào ngốn CPU, bộ nhớ; nhiệt độ, pin; app nào đang nối tới địa chỉ nào, cổng nào mở ra mạng; app nào giữ máy thức.
  Đầu trang nói thẳng **app nào đang làm nặng máy** (tính trung bình nên đứng yên, dễ đọc) và app nào dùng CPU nhiều nhất từ lúc bật máy.
  Chạm một dòng để xem **chi tiết app**: cài từ đâu, ngày nào; 7 ngày qua đã đọc vị trí, micro, danh bạ, bộ nhớ tạm… lúc nào (Android ghi lại); đang nối tới địa chỉ nào; có tự đặt tên tiến trình
  giống tên hệ thống không. Từ đó mở thẳng phần gỡ quyền, chặn mạng. Đây là số liệu để bạn tự quyết, không phải kết luận app tốt hay xấu.
* **Đo giật**: chọn app, dùng như thường 30 giây rồi quay lại. Cho biết bao nhiêu khung hình bị trễ, app nào ăn CPU đúng lúc đó, máy có nóng, hãm xung hay
  thiếu bộ nhớ không, và riêng Root Guard dùng bao nhiêu. Hình trong video phát bằng lớp riêng nên không tính vào số khung trễ.

Các trang này chỉ đọc khi đang mở.

## Phân vùng

Danh sách mọi phân vùng, cỡ, công dụng và mức nguy hiểm theo màu: xanh (chỉ hỏng hình), vàng (nhóm khởi động), cam (hệ thống, sóng, dữ liệu), đỏ (chết máy hoặc mất IMEI).
Bootloader đang khoá thì nhóm khởi động lên một mức, vì hỏng là fastboot thường không cho nạp lại.

* **Sao lưu**: vào kho riêng chỉ root đọc được. **Xuất ra Download**: để chép sang nơi khác. Boot đã vá APatch có thể chứa superkey, phân vùng sóng có IMEI: không gửi ai.
* **Nạp tệp**: chọn tệp trong Download hoặc bản sao. Root Guard kiểm cỡ, kiểu tệp, chữ ký vbmeta; tự sao lưu bản đang có; bắt gõ lại tên phân vùng; ghi xong đọc lại so
  từng byte, sai thì trả bản cũ. **Bạn tự chịu trách nhiệm**, và bản sao nằm trong máy không giúp được khi máy không lên.
* Phân vùng mức **đỏ** chỉ nhận lại bản sao do chính máy này tạo. Phân vùng Android đang dùng (system, userdata…) không ghi được khi máy đang chạy.
* Có RootGuardK thì phải mở `maint het` trong APatch trước khi ghi, xong gõ `seal`. Root Guard không bao giờ tự ghi phân vùng nào.

## Kiểm tra app, Kiểm tra APK

Đối chiếu app đã cài, hoặc một tệp APK, với máy: phiên bản Android, chip, phần cứng, thư viện, gói con, chữ ký, chỗ trống, dịch vụ Google, quyền, lần văng
gần nhất. Nêu lý do app không chạy và cách sửa. Không giúp lách kiểm tra root.

## Trợ lý

* **Tra lỗi**: gõ điều đang gặp ("app mở lên là văng"), hoặc dán dòng lỗi. Chắc thì trả lời, chưa chắc thì đưa ba mục gần nhất để chọn, ngoài phạm vi thì
  nói chưa biết.
* Trợ lý là một mô hình nhỏ (khoảng 1 MB) chỉ để **nhận ra câu hỏi**; câu trả lời lấy nguyên từ kho lỗi. Nó không cần mạng, không chạy lệnh, không lưu
  hay gửi câu hỏi. Chỉ hiểu tiếng Việt.
* Đo trên 64 câu hỏi thật lấy từ diễn đàn, cất riêng không cho học: đoán đúng nhất 81%, đáp án nằm trong ba gợi ý 95%. Người viết câu dạy đã đọc các câu
  này nên con số có thể hơi cao.
* Câu nó chưa biết: bấm **Gửi câu này cho tác giả**, bạn tự chọn app để gửi. App không tự gửi gì.
* Kho lỗi và mô hình là dữ liệu riêng của kduyxqlc, không theo GPL-3.0 (xem `android/app/src/main/assets/KHO-LOI.txt`).

## An toàn

Terminal nay chung một app với nơi nhập PIN. Shell root vẫn dựng môi trường riêng từ APK đã ký, không đọc gì trong thư mục app. Nhưng lệnh gõ ở **shell
thường** chạy dưới quyền của chính app Root Guard:

* Đừng dán lệnh lạ vào shell thường rồi mở cổng: lệnh còn chạy ngầm sẽ có root ngay lúc đó.
* `rguard check` báo khi thấy lệnh như vậy. Không phải của bạn thì **buộc dừng app Root Guard** trước khi nhập PIN.

Chi tiết: [Mô hình bảo mật](../THREAT_MODEL.md#một-app-quyền-internet-và-tường-lửa).
