**Thông tin máy, Phân vùng, Gói lệnh cài một lượt, hỗ trợ nhân 6.18** · app 0.27.0, module v2.50.0, RootGuardK 0.23.0 (thay đổi so với v0.44.0)

* **Thông tin máy** mới: chip, từng cụm nhân, đồ hoạ, RAM, độ mòn chip nhớ, màn hình, pin, camera, cảm biến; bootloader khoá hay mở, cờ vbmeta. Trang cũ cùng tên nay gọi là **Tiến trình nền**; Sửa lỗi nay là **Tra lỗi**.
* **Phân vùng** mới: mọi phân vùng, cỡ, mức nguy hiểm theo màu và nạp sai thì máy ra sao; sao lưu, xuất, nạp tệp. Tự kiểm tệp, tự sao lưu, đọc lại so từng byte. **Bạn tự chịu trách nhiệm khi nạp tệp.**
* **Gói lệnh**: đánh dấu nhiều gói hoặc Chọn tất cả rồi cài một lượt, tiến độ hiện tại chỗ. Thêm 17 gói: ssh, rsync, 7zip, strace, tcpdump, fastfetch…
* **Nút nổi** dễ quen hơn: mỗi mục luôn ở đúng chỗ, tới đầu và cuối thì dừng. Muốn xoay vô tận như cũ: Cài đặt › Nút nổi.
* **Nhật ký** (nút con bọ) có nút Sao chép. **Test toàn bộ** ghi thêm vì sao dịch vụ âm thanh văng, và bỏ qua bài cần gõ PIN.
* **RootGuardK 0.23.0**: chạy đủ trên nhân 6.18 (Red Magic 12 Pro, OnePlus 16), vá một lỗi ghi lố bộ nhớ trên nhân 6.14 trở lên. Đã thử trong máy ảo với nhân gốc của toàn bộ Red Magic và nhiều máy gaming khác ([danh sách](https://github.com/kduyxqlc/rootguard/blob/main/docs/compat.md)). Máy nhân 6.12 trở xuống không bắt buộc cập nhật RootGuardK.
* Ít báo động nhầm: phần chặn do Khám nhân tự gây ra và app Root Guard đúng chữ ký không còn bị báo như mã lạ.

**Chưa thử trên máy thật:** ghi phân vùng (đừng dùng trên máy chính nếu không có cách cứu máy), cài nhiều gói một lượt, và RootGuardK 0.23.0.

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**. RootGuardK không tự cài: muốn dùng bản mới thì tải về, Load trong APatch, thử rồi mới Install.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
