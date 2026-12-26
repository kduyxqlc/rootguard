**Sửa nhỏ trong Test toàn bộ** · app 0.27.1, module v2.51.1, RootGuardK 0.23.0 (thay đổi so với v0.46.0)

* **Test toàn bộ**: hết báo nhầm "máy không giữ nhật ký nhân", giải thích lý do khởi động lại bằng chữ dễ hiểu.
* App và RootGuardK không đổi: đang dùng RootGuardK 0.23.0 thì không phải Load lại.

**Chưa thử trên máy thật:** ghi phân vùng (đừng dùng trên máy chính nếu không có cách cứu máy).

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
