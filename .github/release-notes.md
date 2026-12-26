**Tự bảo vệ app quản lý root, Test toàn bộ ghi rõ hơn** · app 0.27.1, module v2.51.0, RootGuardK 0.23.0 (thay đổi so với v0.45.0)

* **App quản lý root luôn được bảo vệ bộ nhớ**: đúng trình root máy bạn đang dùng (APatch, KernelSU, SukiSU…), có hai trình root thì cả hai. Tự thêm ở lần mở `maint` kế tiếp. Cần RootGuardK đang chạy; SukiSU chưa ai thử.
* **Test toàn bộ** ghi thêm vì sao dịch vụ âm thanh văng, các đầu ra âm thanh đang mở, lý do máy khởi động lại, chạy thử từng gói lệnh đã cài.
* **Tiến trình nền**: chạm một dòng để xem app đó cài từ đâu, 7 ngày qua đã đọc vị trí, micro, danh bạ… lúc nào, đang nối tới đâu, có đặt tên giống hệ thống không. App chiếm trọn một nhân CPU được tô cam.
* **Phân vùng, Thông tin máy**: mở cổng root xong là đọc lại ngay, không phải thoát ra vào lại.
* RootGuardK không đổi: đang dùng 0.23.0 thì không phải Load lại.

**Chưa thử trên máy thật:** ghi phân vùng (đừng dùng trên máy chính nếu không có cách cứu máy).

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
