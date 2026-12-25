**Gộp thành một app** · app 0.25.0, module v2.48.0, RootGuardK 0.22.0 (không đổi) (thay đổi so với v0.43.0)

**Root Guard Tools nay nằm trong app Root Guard**
* **Nút nổi** mở mọi công cụ: Terminal, Tệp, Nhật ký máy, Quản lý app, Tường lửa, Thông tin máy, Đo giật, Kiểm tra app, Kiểm tra APK, Sửa lỗi, Gói lệnh. Chạm để mở bánh xe, hoặc giữ, vuốt vòng tới mục cần mở rồi thả.
* Đổi bên, xếp thứ tự hoặc tắt nút: Cài đặt › Nút nổi.
* Thanh dưới còn Trang chủ, Kiểm tra, Cài đặt. Nút mang tên chức năng thay cho câu hỏi. Không bỏ chức năng nào.

**Cổng root**
* Gỡ một app thì uid cũ của nó được bỏ khỏi danh sách cổng ở lần mở `maint` sau.
* `rguard check` báo khi có lệnh chạy ngầm dưới quyền app Root Guard.

**Nên biết:** terminal nay chung app với nơi nhập PIN. Đừng dán lệnh lạ vào shell thường rồi mở cổng: lệnh còn chạy ngầm sẽ có root. [Chi tiết](https://github.com/kduyxqlc/rootguard/blob/main/THREAT_MODEL.md#một-app-quyền-internet-và-tường-lửa).

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật (app + module), xong **khởi động lại máy**. RootGuardK không đổi, không cần nạp lại.

**Đang dùng Root Guard Tools:** cập nhật và khởi động lại trước. Sau đó chép tệp cần giữ trong thư mục nhà của Tools ra chỗ khác (gỡ app là mất), rồi gỡ Tools. App này không ra bản mới nữa.

**Đã thử** trên Android ảo 8.0 – 17, có root giả. **Chưa thử trên máy thật:** nút nổi, terminal nhiều phiên trong app gộp, cập nhật từ bản cũ, bỏ uid khỏi cổng khi RootGuardK đang chạy.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
