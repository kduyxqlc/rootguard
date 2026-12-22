**app 0.18.0 · module v2.41.0 · RootGuardK 0.20.0** (thay đổi so với v0.34.0)

Bản mở rộng cho nhiều loại máy. **Hãy cân nhắc trước khi cài lên máy khác Red Magic 5G**, và gửi kết quả giúp dự án.

**Lỗ hổng đã vá (nên cập nhật nếu máy bạn dùng nhân 5.10 hoặc 5.15, tức Android 12 – 14)**
* RootGuardK 0.19 trở về trước báo "đã khoá" trên các nhân này nhưng gần như **không chặn** xoá, đổi tên, gắn đè, can thiệp bộ nhớ và tự đổi miền. Lý do: trình biên dịch của Google đã nhúng các hàm mà RootGuardK móc vào. Nhân 4.19 (Red Magic 5G) không bị.

**Lớp bảo vệ mới (RootGuardK 0.20)**
* App hay module có root **không ghi được phân vùng phần cứng nào** (sóng/IMEI, `persist`, bootloader, system…) khi bạn chưa mở bảo trì. Trước đây chỉ khoá boot, vbmeta, dtbo, abl, xbl.
* Chặn thêm lệnh thô gửi thẳng xuống ổ, sửa bảng phân vùng, gắn phân vùng kiểu ghi được.
* Khoá tệp chạy trên **nhân 6.6 và 6.12** (Android 15, 16), trước đây tự tắt.

**RootGuardK không bao giờ tự cài nữa**
* Trang chủ có thẻ báo bản mới: app chỉ tải về, bạn tự **Load** trong APatch, thử đạt rồi mới lưu.
* Bạn tự lưu bản mới mà lần khởi động đầu bị hỏng thì lần sau nó tự được cất.

**Giúp dự án chạy ổn trên máy của bạn**
* Bấm **Thử RootGuardK** rồi **Gửi kết quả**: app soạn sẵn đời máy, đời nhân, từng dòng đạt/trượt, và đoạn lỗi nhân nếu máy từng treo. Bạn xem trước rồi mới gửi, không gửi ngầm. Bảng máy đã thử: [Máy nào chạy được](https://github.com/kduyxqlc/rootguard/blob/main/docs/compat.md).

**Khác:** `rguard test canhbao` luôn gửi một thông báo thật và kiểm nó có hiện. App hoặc terminal đang dùng thì tự hỏi GitHub có bản mới không, tối đa 12 giờ một lần.

**Đã thử trong máy ảo, với nhân thật của từng máy** (khoảng 70 phép thử mỗi nhân, tất cả đạt): Red Magic 5G, 6, 7, 8 Pro, 9 Pro, 10 Pro; Redmi Note 10, 11, 12, 13, 13 Pro 5G; Redmi 13C; Poco F3, X6 Pro; và nhân gốc của Google 5.10 – 6.12. App chạy trên Android 8.0 – 17 ảo.

**RootGuardK 0.20 CHƯA thử trên máy thật nào.** Máy ảo không có driver, dịch vụ và lớp bảo vệ của hãng. Samsung (RKP/KDP), Huawei (HKIP), MediaTek đời cũ: chưa thử được, dễ không chạy.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › chờ app tự mở lại › khởi động lại. Sau đó làm theo thẻ **RootGuardK mới**.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
