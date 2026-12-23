**Nhẹ máy** · app 0.24.0, Root Guard Tools 0.5.0, module v2.47.0, RootGuardK 0.22.0 (không đổi) (thay đổi so với v0.42.0)

**Mức giám sát giờ quyết định máy làm bao nhiêu việc nền** (Cài đặt › Mức giám sát)
* **Nhẹ** (mặc định): không theo dõi liên tục, chỉ soát một lần sau khi khởi động.
* **Cân bằng**: thêm báo app dùng root khi cổng mở, soát lại lúc tắt màn hình, tối đa 12 giờ một lần.
* **Nghiêm ngặt**: thêm báo ngay khi app dùng camera, micro. Phần này tốn CPU liên tục.
* Ở mọi mức, RootGuardK vẫn chặn và bạn vẫn được báo khi có app mới được cấp root.

**App tin tưởng:** app trong danh sách này không bị theo dõi. App mới cài vẫn được quét virus.

**Bớt giật**
* Lượt soát sau khởi động đợi lúc bạn tắt màn hình, lâu nhất 10 phút.
* Giữ độ sáng lúc tắt máy và khởi động giờ tắt mặc định, vì nó phải nghe nhật ký suốt ngày. Cần thì bật lại trong Nâng cao.
* Mở cổng hay bấm nút trong app không còn bắt hệ thống liệt kê mọi app mỗi lần.

**Lưu ý:** mức Nhẹ và Cân bằng không báo ngay khi app dùng camera/micro. Cần thì chọn Nghiêm ngặt, hoặc bật riêng ở Camera & mic.

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › Cài đặt › Cập nhật, xong khởi động lại máy. Mức giám sát bạn đã chọn được giữ; chưa từng chọn thì là Nhẹ. Đang ở bản cũ hơn v0.39.0 thì làm theo [v0.39.0](https://github.com/kduyxqlc/rootguard/releases/tag/v0.39.0) trước.

**Đã thử** trên Android ảo 8.0 – 17. **Chưa thử trên máy thật**, nên chưa biết đỡ giật bao nhiêu.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
