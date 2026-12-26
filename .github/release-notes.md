**Chi tiết từng app đang chạy, tự bảo vệ app quản lý root** · app 0.27.1, module v2.51.0, RootGuardK 0.23.0 (thay đổi so với v0.45.0)

* **Tiến trình nền**: chạm một dòng để xem app đó cài từ đâu, 7 ngày qua đã đọc vị trí, micro, danh bạ… lúc nào, đang nối tới đâu, có tự đặt tên giống hệ thống không. App chiếm trọn một nhân CPU được tô cam. Đây là số liệu để bạn tự quyết, không phải kết luận app tốt hay xấu.
* **App quản lý root luôn được bảo vệ bộ nhớ**: đúng trình root máy đang dùng (APatch, KernelSU, SukiSU…), có hai trình root thì cả hai. Tự thêm ở lần mở `maint` kế tiếp. Cần RootGuardK đang chạy; SukiSU chưa ai thử.
* **Phân vùng, Thông tin máy**: mở cổng root xong là đọc lại ngay, không phải thoát ra vào lại.
* **Kiểm tra máy** nhanh hơn, và không còn treo mãi: kẹt quá 5 phút thì tự dừng, nói rõ và ghi lại chỗ kẹt.
* **Test toàn bộ** ghi thêm lý do máy khởi động lại, vì sao dịch vụ âm thanh văng, và chạy thử từng gói lệnh đã cài.
* RootGuardK không đổi: đang dùng 0.23.0 thì không phải Load lại.

**Chưa thử trên máy thật:** các phần mới ở trên (mới đạt trên Android ảo 8 – 17), ghi phân vùng (đừng dùng trên máy chính nếu không có cách cứu máy).

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
