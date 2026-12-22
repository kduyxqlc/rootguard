**app 0.19.0 · module v2.42.0 · RootGuardK 0.21.0** (thay đổi so với v0.35.1)

**Bảo mật: mở bảo trì không còn là mở hết**
* Trước đây gõ `maint` là mọi tiến trình có root sửa được mọi thứ trong 15 phút; mã độc chỉ cần nằm chờ. Nay `maint` **chỉ mở đúng phần cần**, và **chỉ cho app APatch, app Root Guard**. Root khác vẫn bị chặn.
* Kẻ nào thò tay lúc đó bị chặn và **bạn được báo ngay kèm tên**. Đóng bảo trì xong, Root Guard tự soi lại máy một lần.
* `maint` không bao giờ mở: SELinux, ghi cả ổ đĩa, lệnh thô xuống ổ.
* Dùng **Termux**, app flash kernel, hoặc module có script khởi động: gõ `maint het` (mở hết, 5 phút).
* Bộ nhớ app Root Guard luôn được bảo vệ, không tắt được.

**Mới: Khám nhân** (Cài đặt › RootGuardK, hoặc `rguard kernel`)
* Cho biết nhân của máy thiếu gì, lớp bảo vệ nào không chạy, người tự dựng nhân cần bật mục nào. Chỉ đọc, **chưa nạp RootGuardK cũng dùng được**.
* **Lấy nhân gốc**: app tự kiểm boot đã vá APatch chưa, gỡ phần vá (nơi có superkey), lưu riêng phần nhân sạch.
* **Tạo bài hỗ trợ** trên GitHub với nội dung soạn sẵn, bạn đính kèm tệp nhân vào. Việc này giúp chúng tôi hoàn thiện Root Guard cho dòng máy của bạn mà bạn không phải liều nạp thử.

**Vá lỗ hổng cũ**
* Nhân 5.10 (nhiều máy Android 12, 13): lớp chống giả danh APatch và mốc tự khoá sau khi máy lên không chạy.
* Nhân không PREEMPT: lớp bảo vệ bộ nhớ app im lặng tắt.
* Mã có root đọc được bộ nhớ app bằng cách đổi sang miền `crash_dump`, hoặc chèn lệnh vào shell root đang mở của APatch.

**Sửa lỗi app**
* **Văng khi mở cổng root** lần thứ hai mà chưa ghé tab Terminal.
* Nút **Kiểm app** hiện kết quả ngay tại chỗ.
* Quét virus, kiểm tra, diễn tập: **Terminal và trang app hiện cùng lúc**, lệnh chỉ chạy một bản nên không nặng thêm.

**Cập nhật theo thứ tự này**
1. Mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › **khởi động lại** (module chỉ có hiệu lực sau khi khởi động lại).
2. RootGuardK › Điều khiển: `nghi` › **+** › **Tải** tệp `.kpm` (chạy ngay) › app › **Thử RootGuardK**. Bản cũ hơn 0.20.1 thì gõ `maint` › **Cài đặt** › khởi động lại.
3. Ổn thì `maint` › **+** › **Cài đặt** để lần khởi động sau tự nạp. ⚠️ Đừng bấm **Dỡ bỏ**: nút đó xoá cả PIN cổng root.

**Đã thử:** RootGuardK 0.21.0 trong máy ảo với nhân thật của Red Magic 5G và nhân gốc 4.19 – 6.12, khoảng 145 phép thử mỗi nhân, cùng nhân của 17 máy khác (Red Magic, Redmi, Poco, realme, ROG); tất cả đạt. **Chưa thử trên máy thật** (bản 0.20.1 đã đạt trên Red Magic 5G). App chạy trên Android 8.0 – 17 ảo.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
