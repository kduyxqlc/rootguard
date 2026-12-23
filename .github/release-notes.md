**app 0.21.0 · Root Guard Tools 0.1.0 (mới) · module v2.44.0 · RootGuardK 0.22.0 (không đổi, không cần nạp lại)** (thay đổi so với v0.37.0)

**Tách thành hai app**
* **Root Guard**: giữ PIN, canh cổng root, cảnh báo.
* **Root Guard Tools** (mới, tuỳ chọn): để làm việc. Nơi nhập PIN không còn chung chỗ với nơi chạy lệnh lạ.

**Root Guard Tools 0.1.0**
* Tối đa 12 phiên terminal, đặt tên được. **Cổng root đóng thì phiên bị khoá, lệnh vẫn chạy**; nhập PIN là làm tiếp đúng chỗ cũ.
* Rời app: lệnh đang chạy không bị Android tắt, xong thì báo được hay lỗi. Lúc rảnh không chạy nền.
* Xem **log Android và log nhân** trực tiếp, lọc theo app, nhảy tới lỗi.
* Xem app nào **ngốn CPU, bộ nhớ**, app nào **đang nối tới đâu**, app nào giữ máy thức.
* Quản lý tệp, kể cả bằng root.

**App Root Guard 0.21.0**
* **Bỏ trình duyệt trong app.** Dấu trang cũ được lưu ra `Download/RootGuard/dau-trang.html`.
* Cài đặt có thẻ Tools: tải, cập nhật, đưa vào cổng. Trang chủ nhắc nếu Tools có root mà chưa nằm sau cổng.
* Terminal và tab Tệp **vẫn còn** ở bản này.

**Module v2.44.0**
* `rguard sugate add <gói>`: đưa bất kỳ app root nào vào sau cổng PIN.
* Hết báo động nhầm "tiến trình lạ busybox" khi Root Guard tự cập nhật.

**Cập nhật theo thứ tự này**
1. RootGuardK › Điều khiển: `maint` › mở cổng root › nút cập nhật ở Trang chủ › **khởi động lại**.
2. App Root Guard › Cài đặt › **Tải và cài Root Guard Tools**.
3. APatch › Siêu người dùng › bật Root Guard Tools.
4. `maint` lần nữa › app Root Guard › **Đưa Tools vào cổng**.

**Đã thử:** trên Android ảo có root giả lập. **Chưa thử trên máy thật**, và phần cổng PIN thật với Tools chưa thử được trong máy ảo.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
