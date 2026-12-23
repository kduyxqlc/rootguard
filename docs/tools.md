# Root Guard Tools (beta)

[← Về trang chính](../README.md)

App thứ hai, cho người ngồi làm việc lâu với máy root. **Root Guard** giữ cổng và cảnh báo; **Tools** để làm việc. Tách ra để nơi bạn nhập PIN
không nằm chung với nơi chạy lệnh và mở tệp lạ.

## Cài

1. App Root Guard › Cài đặt › **Tải và cài Root Guard Tools** (hoặc tải `RootGuard_tools_*.apk` ở Releases). Cần app Root Guard 0.21+, module v2.44+.
2. APatch › Siêu người dùng › bật **Root Guard Tools**.
3. RootGuardK › Điều khiển: `maint` › app Root Guard › **Đưa Tools vào cổng**. Bỏ bước này thì Tools có root cả khi cổng đóng, và Trang chủ sẽ nhắc.

Không cấp root vẫn dùng được: shell thường, tệp trong bộ nhớ máy, log của chính app.

## Terminal

* **Tối đa 12 phiên**, đặt tên được (chạm phiên đang mở). `●` = đang chạy lệnh, `✕` = lệnh trước lỗi, `#` = root, `🔒` = đang khoá.
* **Cổng đóng thì khoá, không giết**: phiên root bị che, không xem và không gõ được; lệnh bên trong chạy tiếp. Nhập PIN là hiện lại nguyên chỗ cũ.
  Nghĩa là lệnh đã chạy giữ quyền root tới khi xong. Muốn dừng hẳn: **Đóng phiên này**.
* **Mở bằng PIN / Gia hạn** gọi màn nhập PIN của Root Guard: 15 phút, 1, 2 hoặc 4 giờ. Báo trước 5 phút khi cổng sắp đóng.
* **Rời app**: có lệnh đang chạy thì một thông báo giữ cho Android không tắt, lệnh chạy quá 15 giây thì báo khi xong (được hay lỗi mã mấy), rồi tự
  thôi. Lúc rảnh không chạy gì, trừ khi bật **Luôn giữ phiên**.
* Hàng ký hiệu, Home/End/PgUp/PgDn, F1 – F12, CTRL, ALT; bàn phím hiện lên thì thanh dưới tự ẩn.

## Tệp · Log · Máy

* **Tệp**: như tab Tệp của Root Guard, có chế độ ROOT.
* **Log**: log Android hoặc log nhân, lọc theo chữ, mức, app; nhảy tới lỗi trước/sau. Chép hay gửi thì mật khẩu, mã, email, số dài được che; vẫn nên
  đọc lại. Dòng có superkey không bao giờ hiện.
* **Máy**: app nào ngốn CPU, bộ nhớ; nhiệt độ, pin; app nào đang nối tới địa chỉ nào, cổng nào mở ra mạng; app nào giữ máy thức.

Các trang này chỉ đọc khi đang mở.

**Vì sao app này giật?** (trang Máy): chọn app, dùng như thường 30 giây rồi quay lại. Tools cho biết bao nhiêu khung hình bị trễ, app nào ăn CPU đúng lúc đó, máy có nóng, hãm xung hay thiếu bộ nhớ không, và riêng Root Guard dùng bao nhiêu.
Hình trong video phát bằng lớp riêng nên không tính vào số khung trễ.

## Trợ lý

* **Máy › Hỏi trợ lý**: gõ điều đang gặp ("app mở lên là văng"), hoặc dán dòng lỗi. Chắc thì trả lời, chưa chắc thì đưa ba mục gần nhất để chọn, ngoài phạm vi thì nói chưa biết.
* **Log › Giải thích lỗi**: tìm lỗi đã biết trong các dòng đang hiện.
* Trợ lý là một mô hình nhỏ (khoảng 1 MB) chỉ để **nhận ra câu hỏi**; câu trả lời lấy nguyên từ kho lỗi. Nó không cần mạng, không chạy lệnh, không lưu hay gửi câu hỏi. Chỉ hiểu tiếng Việt.
* Đo trên 64 câu hỏi thật lấy từ diễn đàn, cất riêng không cho học: đoán đúng nhất 81%, đáp án nằm trong ba gợi ý 95%. Người viết câu dạy đã đọc các câu này nên con số có thể hơi cao.
* Câu nó chưa biết: bấm **Gửi câu này cho tác giả**, bạn tự chọn app để gửi. Tools không tự gửi gì.
* Kho lỗi và mô hình là dữ liệu riêng của kduyxqlc, không theo GPL-3.0 (xem `android/tools/src/main/assets/KHO-LOI.txt`).

## An toàn

* Tools **không có PIN, mã 6 số hay khoá nào**. Hỏi cổng và nhờ mở cổng qua hai lối chỉ nhận app **ký cùng chìa khoá**.
* Với RootGuardK, Tools chỉ là một app có root bình thường: `maint` không mở vùng khoá cho nó. Việc cần `maint` làm trong app Root Guard.
* Shell root dựng môi trường riêng từ APK đã ký (`/data/adb/root_guard/term_tools`), không đọc gì trong thư mục app.
* Quyền mạng chỉ phục vụ lệnh bạn gõ. App không tự gửi gì, không có trình duyệt.

Chưa có: so trước/sau khi cài, mổ xẻ APK, SQLite và hex, xưởng module, `ssh`/`rsync`/`strace`/`tcpdump`. Sẽ thêm dần.
