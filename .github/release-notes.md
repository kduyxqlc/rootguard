**app 0.15.1 · module v2.38.1 · RootGuardK 0.18.0** (thay đổi so với v0.31.0)

**Mới**
* App Root Guard **tự được bảo vệ bộ nhớ** (nơi bạn gõ PIN), không cần bấm gì: có hiệu lực sau khi khởi động lại, hoặc ngay khi mở `maint`. Không cần đặt cổng root; cần RootGuardK.

**Sửa lỗi**
* Đã gõ `maint` nhưng app vẫn báo cần bảo trì, không bật được bảo vệ bộ nhớ app.
* Gửi tệp log: app nhắc khi log là của bản cũ, tên tệp đúng giờ chạy.
* Chữ ký app Root Guard không còn bị báo nhầm là "MỚI so với mốc".

**Đã thử trên Red Magic 5G:** RootGuardK 0.18.0 qua 8/8 bài diễn tập nhân; các việc chạy tại trang của v0.31.0 chạy tốt. Phần tự bảo vệ bộ nhớ mới chỉ qua bài thử tự động. Máy khác: **Load** thử RootGuardK trước khi **Install**.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › khởi động lại.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt). Lên từ bản cũ hơn: xem thêm [v0.31.0](https://github.com/kduyxqlc/rootguard/releases/tag/v0.31.0).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
