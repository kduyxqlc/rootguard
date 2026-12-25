**Bớt báo động nhầm** · app 0.25.0 (không đổi), module v2.48.1, RootGuardK 0.22.0 (không đổi) (thay đổi so với v0.44.0)

* **Test toàn bộ** bỏ qua bài cổng root cần gõ mã và PIN, không còn tự mở app xác thực rồi báo hỏng. Muốn chạy bài này: Terminal trong app, gõ `rguard test sugate`.
* Lần chặn do **Khám nhân** tự gây ra được ghi rõ là diễn tập, không còn báo "có thể là mã độc nằm chờ".
* App Root Guard đúng chữ ký chính thức không bị báo như app lạ khi vừa được cấp root.

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**. RootGuardK không cần nạp lại.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
