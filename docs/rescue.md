# Lối thoát khi máy không khởi động được

[← Về trang chính](../README.md)

1. Giữ **nút nguồn** tới khi màn hình sáng, rồi **thả ra**.
2. **Sau đó** mới **bấm rồi thả** nút **giảm âm lượng** nhiều lần liên tiếp (không giữ), cho tới khi qua logo đầu tiên.
   Máy sẽ vào chế độ an toàn của APatch: KPM và module không được nạp.
3. Vào máy, mở APatch › KPModule, gỡ RootGuardK hoặc module gây lỗi, rồi khởi động lại.

> ⚠️ **Đừng giữ giảm âm lượng cùng lúc với nút nguồn.** Trên nhiều máy, kể cả Red Magic, tổ hợp đó đưa máy vào
> **fastboot**. Lỡ vào fastboot thì không hỏng gì: giữ nguồn khoảng 10 giây (hoặc dùng phím âm lượng chọn *Start*
> rồi bấm nguồn) để khởi động lại, sau đó làm lại từ bước 1.

* Chế độ an toàn của **Android** (chữ "Safe mode" ở góc màn hình) là thứ khác: nó chỉ tắt app, không tắt module.
* Root Guard cũng **tự cất KPM** sau 2 lần khởi động hỏng liên tiếp, hoặc khi APatch đổi phiên bản.
* Phòng trước: luôn **Load** (nạp thử) KPM trước khi Install. KPM nạp bằng Load sẽ mất khi khởi động lại.
