**app 0.17.0 · module v2.39.0 · RootGuardK 0.18.0** (thay đổi so với v0.32.0)

**Mới**
* **Trình duyệt tự mở lại các thẻ** khi bị Android đóng đột ngột (thiếu RAM, Google Play Services khởi động lại). Chế độ riêng tư không bao giờ ghi lại; tự đóng trình duyệt thì quên.
* **Chống tráo bộ quét virus**: trước mỗi lượt quét, bộ quét và ClamAV được đối chiếu mã băm với bản chính thức trên GitHub; khác thì tải lại, không tải được thì dừng chứ không báo sạch. Cần mạng để đối chiếu; không có mạng vẫn quét và ghi rõ chưa đối chiếu.
* Thẻ quét virus ghi ClamAV chiếm bao nhiêu và nằm ở đâu.

**Sửa lỗi**
* Android 8 và 9: tải tệp trong trình duyệt bị lỗi vì thiếu quyền Bộ nhớ, nay app hỏi quyền khi cần.
* WebView cũ: bấm liên kết tải tệp làm thẻ kẹt ở trạng thái đang tải.
* Trang chào của trình duyệt hiện `about:blank` trên thanh địa chỉ.
* Test toàn bộ báo thiếu bộ công cụ oan khi app vừa cập nhật.

**Đã thử:** app và trình duyệt chạy tự động trên máy ảo Android 9, 10, 11, 14, 15, 16. RootGuardK không đổi (8/8 bài diễn tập trên Red Magic 5G). **Chưa thử trên máy thật:** mở lại thẻ, đối chiếu bộ quét, tự quét tệp tải về khi cổng root mở. Máy khác: **Load** thử RootGuardK trước khi **Install**.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › chờ app tự mở lại › khởi động lại.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
