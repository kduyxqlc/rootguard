**app 0.14.0 · module v2.37.0 · RootGuardK 0.18.0** (thay đổi so với v0.29.1)

**Mới**
* Giao diện xếp lại: **Trang chủ** chỉ có thông tin, **Kiểm tra** gom mọi việc quét, **Cài đặt** gom chức năng, mục **Nâng cao** cho người rành. Mỗi nút chỉ có ở một nơi.
* Quét virus: chọn từng app, từng tệp hoặc thư mục; quét chạy nền, cổng root đóng vẫn quét tới cùng rồi thông báo.
* Quét module và script nhanh hơn nhiều.
* Đang chạy lệnh mà bấm nút khác: app hỏi dừng, chờ hay huỷ, không gõ chồng lên nhau.

**Vá bảo mật**
* RootGuardK: bảo vệ bộ nhớ app chặn thêm các đường vòng (`/proc/<pid>/task/…/mem`, đường tương đối, tiến trình 32-bit).
* Quét: không còn bỏ sót tệp có dấu cách trong tên, script giả đuôi ảnh/zip, script quá lớn.
* Phát hiện: móc khởi động của Root Guard bị sửa, địa chỉ cập nhật bị đổi, thư mục Root Guard bị gắn đè.
* Trình duyệt: chỉ gửi cookie đăng nhập khi tải tệp nếu bạn chọn.

**Sửa lỗi**
* Tab Tệp: không còn cắt mất nội dung khi sửa tệp lớn hoặc tệp không phải UTF-8; nén trùng tên không xoá tệp cũ.
* PIN có dấu tiếng Việt (không bao giờ mở được cổng) bị từ chối ngay lúc đặt; PIN 64 ký tự dùng được.
* Rời mức giám sát Nghiêm ngặt thì tắt hết phần của mức đó. Lệnh gõ sai báo lỗi rõ.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › khởi động lại. **RootGuardK 0.18.0 chưa được thử trên máy thật**: hãy **Load** thử trong APatch trước, ổn rồi mới **Install**. Chưa muốn thử thì cập nhật riêng app và module: `rguard update install app`, `rguard update install module`.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt). Chi tiết từng bản: [Lịch sử vá](https://github.com/kduyxqlc/rootguard/blob/main/docs/changelog.md).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
