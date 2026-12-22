**app 0.19.1 · module v2.42.1 · RootGuardK 0.21.1** (thay đổi so với v0.36.0)

**Khám nhân: bấm một lần là đủ**
* Tự kiểm nhân, tự thử tấn công RootGuardK (vô hại), rồi ghi sẵn mọi thứ cần để sửa lỗi: nạp kiểu gì, từ lúc nào, đang bảo trì không, có KPM nào khác, máy root bằng gì, phiên bản nào, mã chẩn đoán. Bài hỗ trợ tự điền tất cả, bạn không phải chạy thêm lệnh.
* Bài hỗ trợ không còn dán nhầm kết quả thử của bản RootGuardK cũ.
* Máy dùng **Magisk, KernelSU** hoặc chưa nạp RootGuardK đều khám được; **Lấy nhân gốc** dùng được với Magisk.

**RootGuardK 0.21.1**
* Trên Red Magic 5G thật, chốt chống giả danh APatch mới thêm ở 0.21.0 đặt được nhưng nhân không đi qua. Chốt cũ vẫn đang chạy. Bản này thêm chốt thứ ba và dấu chẩn đoán để tìm nguyên nhân.

**Cập nhật app không còn giống văng app**
* Android luôn đóng app khi thay bản mới của chính nó. Nay app **báo trước**, tự mở lại (thử nhiều lần nếu chưa được) và báo đã lên bản mấy. Có tác dụng từ **lần cập nhật sau** bản này.

**Cập nhật theo thứ tự này**
1. `maint` › mở cổng root › nút cập nhật ở Trang chủ › **khởi động lại**.
2. RootGuardK › Điều khiển: `nghi` › **+** › **Tải** tệp `.kpm` (chạy ngay) › app › **Khám nhân**.
3. Ổn thì `maint` › **+** › **Cài đặt**. ⚠️ Đừng bấm **Dỡ bỏ**: nút đó xoá cả PIN cổng root.

**Đã thử:** RootGuardK 0.21.1 trong máy ảo với nhân thật của Red Magic 5G và nhân gốc 4.19 – 6.12, tất cả đạt. **Chưa thử trên máy thật.** Phần tự mở lại app và phần cho Magisk, KernelSU mới thử bằng giả lập.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
