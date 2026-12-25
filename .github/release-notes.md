**Thông tin máy, Phân vùng, bớt báo động nhầm** · app 0.26.0, module v2.49.0, RootGuardK 0.22.0 (không đổi) (thay đổi so với v0.44.0)

* **Thông tin máy** mới: chip, từng cụm nhân, đồ hoạ, RAM, độ mòn chip nhớ, màn hình, pin, camera, cảm biến; bootloader khoá hay mở, cờ vbmeta và máy này nạp tệp tuỳ biến thì ra sao. Trang cũ cùng tên nay gọi là **Tiến trình nền**; mục Sửa lỗi nay là **Tra lỗi**.
* **Nút nổi** dễ quen hơn: mỗi mục luôn ở đúng chỗ, xoay tới mục đầu và mục cuối thì dừng. Muốn xoay vô tận như cũ: Cài đặt › Nút nổi.
* **Phân vùng** mới: mọi phân vùng, cỡ, mức nguy hiểm theo màu; sao lưu, xuất ra Download, nạp tệp. Tự kiểm tệp, tự sao lưu, đọc lại so từng byte. Phân vùng mức đỏ chỉ nhận bản sao của chính máy. **Bạn tự chịu trách nhiệm khi nạp tệp.**
* **Chưa thử trên máy thật:** phần ghi phân vùng mới chỉ thử với tệp giả lập. Đừng dùng trên máy chính nếu không có cách cứu máy.
* **Test toàn bộ** bỏ qua bài cổng root cần gõ mã và PIN, không còn tự mở app xác thực rồi báo hỏng. Muốn chạy bài này: Terminal trong app, gõ `rguard test sugate`.
* Lần chặn do **Khám nhân** tự gây ra được ghi rõ là diễn tập, không còn báo "có thể là mã độc nằm chờ".
* App Root Guard đúng chữ ký chính thức không bị báo như app lạ khi vừa được cấp root.

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**. RootGuardK không cần nạp lại.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
