**Đỡ giật máy** · app 0.23.0, Root Guard Tools 0.5.0, module v2.46.0, RootGuardK 0.22.0 (không đổi) (thay đổi so với v0.41.1)

**Root Guard nhẹ hơn**
* Kiểm tra tự động (nếu bật) chạy lúc bạn **tắt** màn hình. Trước đây nó chạy 5 giây sau khi mở màn hình, đúng lúc bạn bấm vào app, và kéo dài hơn 10 giây.
* Lượt soát sau khởi động và mọi việc chạy nền chỉ dùng nhân nhỏ, nhường CPU mạnh và ổ đĩa cho app đang mở.

**Root Guard Tools: nút "Vì sao app này giật?"** (trang Máy)
* Chọn app, dùng 30 giây, quay lại xem: bao nhiêu khung hình trễ, app nào ăn CPU, máy nóng hay bị hãm xung.
* Có dòng riêng cho Root Guard, để bạn tự kiểm nó có làm nặng máy không.

**Cổng root**
* Trang chủ báo khi app Root Guard vẫn có root lúc cổng đóng, kèm nút **Đưa vào cổng**.

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › Cài đặt › Cập nhật, xong khởi động lại máy. Đang ở bản cũ hơn v0.39.0 thì làm theo [v0.39.0](https://github.com/kduyxqlc/rootguard/releases/tag/v0.39.0) trước.

**Đã thử** trên Android ảo 8.0 – 17. **Chưa thử trên máy thật**, nên chưa biết đỡ giật bao nhiêu.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
