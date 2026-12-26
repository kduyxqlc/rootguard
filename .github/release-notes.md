**App nào đang làm nặng máy?** · app 0.28.0, module v2.52.0, RootGuardK 0.23.0 (thay đổi so với v0.46.0)

* **Tiến trình nền** có thẻ đứng yên ở đầu trang: nói thẳng app nào đang chạy nền và chiếm CPU, app nào dùng CPU nhiều nhất từ lúc bật máy. Không chạy ngầm thêm gì. Người rành: `rguard cpu`.
* **Sửa lỗi**: bấm Cập nhật đôi khi nhảy sang Terminal, nhất là ngay sau khi mở cổng bằng vân tay.
* **Test toàn bộ**: hết báo nhầm "máy không giữ nhật ký nhân", giải thích lý do khởi động lại bằng chữ dễ hiểu.
* RootGuardK không đổi: đang dùng RootGuardK 0.23.0 thì không phải Load lại.

**Chưa thử trên máy thật:** các phần mới ở trên (mới đạt trên Android ảo 8 – 17), ghi phân vùng (đừng dùng trên máy chính nếu không có cách cứu máy).

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
