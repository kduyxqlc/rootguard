**app 0.15.0 · module v2.38.0 · RootGuardK 0.18.0** (thay đổi so với v0.30.1)

**Mới**
* **Chạy ngay tại trang, không nhảy sang Terminal**: quét virus, kiểm tra máy, cập nhật, Test toàn bộ… hiện tiến độ %, đang làm gì, còn bao lâu và log ngắn ngay trong thẻ vừa bấm.
* Người rành: **Xem chi tiết** có lệnh thật và log đầy đủ, sao chép được. Terminal vẫn như cũ.
* Sang trang khác vẫn còn thanh tiến độ nhỏ. Xong thì có nút xử lý: gỡ app, cách ly, khởi động lại, gửi log.
* Cổng root đang đóng: mở bằng PIN xong là việc tự chạy tiếp.
* Cài đặt › Báo lỗi › **Gửi tệp log**: gửi kết quả Test toàn bộ qua Messenger, Zalo, email… không cần tìm tệp. Nên gửi riêng, đừng đăng công khai.
* Cài đặt › Giới thiệu › **Liên hệ tác giả qua Facebook**, cho người chưa dùng GitHub.

**Sửa lỗi**
* Test toàn bộ đo đúng chi phí móc nhân (trước đây luôn ra 0.0 µs).

**RootGuardK không đổi (0.18.0)**: đã chạy ổn trên Red Magic 5G (Android 11), qua 8/8 bài diễn tập nhân. Riêng bài thử bảo vệ bộ nhớ app chưa chạy trên máy thật. Máy khác: hãy **Load** thử trong APatch trước khi **Install**.

Phần chạy tại trang cần cả **app 0.15.0 và module v2.38.0**; hãy cập nhật cả hai.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › khởi động lại.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt). Lên từ bản cũ hơn: xem thêm [thay đổi của v0.30.1](https://github.com/kduyxqlc/rootguard/releases/tag/v0.30.1).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
