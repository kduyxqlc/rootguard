**app 0.20.0 · module v2.43.0 · RootGuardK 0.22.0** (thay đổi so với v0.36.0)

**RootGuardK 0.22.0: vá nhiều đường vòng (nên cập nhật)**
* Tự tấn công bản 0.21 trong máy ảo thì thấy app có root vẫn lách được khoá qua lối bên cạnh: thư mục cha, lớp phủ, lệnh su của KernelPatch, mượn tên dịch vụ của hãng, nhờ nhân chạy hộ, gửi hàng loạt PIN cùng lúc, đọc superkey trong boot rồi tự ra lệnh tắt RootGuardK… Tất cả đã vá, mỗi lối có một bài thử riêng.
* Nhân **4.4, 4.9**: PIN cổng root trước đây không có tác dụng, nay chạy đủ.
* Lệnh `kpatch … kpm ctl0` gõ trong Termux không còn điều khiển được RootGuardK; dùng app APatch.
* Dữ liệu hiệu chuẩn cảm biến, sóng (`persist`, `efs`) được khoá cả khi đang gắn.

**Máy nhẹ hơn**
* Giám sát camera/micro không còn đọc từng dòng nhật ký hệ thống và không hỏi dồn dịch vụ âm thanh mỗi lần mở app. Có báo cáo YouTube bị đơ: **chưa chắc** do Root Guard, nên **Test toàn bộ** nay ghi app bị đơ kẹt ở đâu, máy bận vì ai.

**App**
* Dưới mỗi chức năng ghi rõ **Cần: quyền root · mạng…**. Cổng đang đóng thì chạm vào dòng đó để mở.
* **Terminal hiện cả việc bạn bấm ở trang khác**, kể cả việc vừa xong. Cổng mở ở nơi khác thì Terminal tự vào shell root.
* Sửa lỗi app **luôn báo "chưa kết nối"** trên một số máy Android 8 – 10 dù module chạy tốt.
* Máy không dùng cổng root (Magisk, KernelSU…) bật được tường lửa.
* Cập nhật app: **báo trước** là app sẽ đóng, tự mở lại, báo đã lên bản mấy. Có tác dụng từ **lần cập nhật sau** bản này.

**Khám nhân: bấm một lần là đủ**
* Tự kiểm nhân, tự thử tấn công (vô hại), ghi máy root bằng gì, bản nào, và mọi chi tiết để sửa lỗi. Bài hỗ trợ tự điền tất cả.
* Máy Magisk, KernelSU hoặc chưa nạp RootGuardK đều khám được; **Lấy nhân gốc** dùng được với Magisk.

**Cập nhật theo thứ tự này**
1. RootGuardK › Điều khiển: `maint` › mở cổng root › nút cập nhật ở Trang chủ › **khởi động lại**.
2. RootGuardK › Điều khiển: `nghi` › **+** › **Tải** tệp `.kpm` (chạy ngay) › app › **Khám nhân**.
3. Ổn thì `maint` › **+** › **Cài đặt**. ⚠️ Đừng bấm **Dỡ bỏ**: nút đó xoá cả PIN cổng root.

**Đã thử:** RootGuardK 0.21.0 đạt trên Red Magic 5G thật. Bản 0.22.0 mới đạt **trong máy ảo**: nhân thật của Red Magic 5G, nhân gốc 4.19 – 6.12 và 44 máy khác (Redmi, Poco, OnePlus, realme, Vsmart, Pixel…); **chưa thử trên máy thật**. App và module thử trên Android ảo có root giả lập.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
