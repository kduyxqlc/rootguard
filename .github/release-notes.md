**app 0.16.1 · module v2.38.3 · RootGuardK 0.18.0** (thay đổi so với v0.31.1)

**Mới: trình duyệt trong app được làm lại**
* **Chặn quảng cáo, theo dõi**: công tắc trong Menu, bật sẵn; tắt riêng được cho từng trang. Danh sách đi kèm app.
* **Chế độ riêng tư**: công tắc trong Menu (Android 9+). Cửa sổ viền tím, đóng là xoá cookie, lịch sử, bộ nhớ đệm.
* **Tự quét tệp vừa tải**: module, script, app được quét ngay khi tải xong nếu cổng root đang mở; tệp nguy hiểm hiện khung đỏ và nút Xoá.
* **Cảnh báo tên miền giả** trước khi trang kịp tải (vd `githud.com`).
* **Chạm ổ khoá** mở bảng "Trang này": đã chặn gì, bật/tắt JavaScript và cookie riêng từng trang, xoá cookie của trang.
* Menu, danh sách thẻ, bảng tải về, trang chào thiết kế lại; thêm tìm trong trang, cỡ chữ, bản máy tính.

**Sửa lỗi**
* Android 8 và 9: tải tệp trong trình duyệt bị lỗi vì thiếu quyền Bộ nhớ, nay app hỏi quyền khi cần.
* Thẻ quét virus ghi rõ ClamAV chiếm bao nhiêu và nằm ở đâu.
* Test toàn bộ không còn báo thiếu bộ công cụ oan sau khi cập nhật app.
* Trang chào không còn hiện `about:blank` trên thanh địa chỉ.
* Nút Khởi động lại sau cập nhật có thể cắt ngang lúc app đang cài: nay chờ app cài xong.
* Bản trước ghi app Root Guard tự được bảo vệ bộ nhớ "sau khi khởi động lại" là **sai**: chỉ bật khi mở `maint`. Đã bật rồi thì vẫn giữ. Đã sửa lời ghi và bỏ lần thử vô ích lúc khởi động.

**Chưa thử trên máy thật:** toàn bộ phần trình duyệt mới và phần chờ khi khởi động lại mới qua bài thử tự động. RootGuardK không đổi (đã qua 8/8 bài diễn tập trên Red Magic 5G). Máy khác: **Load** thử RootGuardK trước khi **Install**.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › chờ app tự mở lại › khởi động lại.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
