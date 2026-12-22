**app 0.18.1 · module v2.41.1 · RootGuardK 0.20.1** (thay đổi so với v0.35.0)

⚠️ **Đừng bấm Dỡ bỏ RootGuardK trong APatch để lên bản mới.** Hướng dẫn trong app 0.17.1 và 0.18.0 bảo "gỡ nạp bản đang chạy", nhưng nút đó của APatch xoá luôn bản đã cài **và PIN cổng root**. Bản này sửa lại.

**Sửa lỗi**
* **App tự báo có bản mới**: hỏi GitHub khi bạn mở app (tối đa mỗi giờ, không cần root, không chạy nền, tắt được trong Nâng cao). Trước đây nút cập nhật im lặng cho tới khi bạn bấm.
* **"Tải không thành công: -5"** khi Cài đặt KPM: do RootGuardK đang khoá. App có nút **Vì sao APatch báo lỗi?** giải thích lỗi này và các lỗi cùng kiểu; [bảng tra](https://github.com/kduyxqlc/rootguard/blob/main/docs/rescue.md#apatch-báo-lỗi-khó-hiểu).
* Trình duyệt: đóng chế độ riêng tư mà trang còn đang ghi dở thì dữ liệu có thể sót lại tới lần mở app sau. Nay xoá ngay.
* Bấm liên tục không còn làm thông báo nhỏ dưới màn hình hiện nối đuôi nhau (trong app Root Guard; thông báo của APatch thì do APatch).
* Dỡ RootGuardK không còn làm hỏng móc của KPM khác trên cùng hàm (vd NoMount).

**Mới:** gõ `nghi` ở ô Điều khiển để RootGuardK nhường chỗ, Load thử bản mới, khởi động lại là về bản cũ. Có từ 0.20.1 nên dùng được cho **lần lên bản sau**.

**Lên RootGuardK 0.20.1 từ bản cũ hơn** (APatch › KPModule): RootGuardK › Điều khiển: `maint` › **+** › **Cài đặt** tệp `.kpm` › khởi động lại › `rguard test kpm`.

**Đã thử:** RootGuardK 0.20.1 trong máy ảo với nhân thật của Red Magic 5G và nhân gốc 4.19 – 6.12, tất cả đạt. **Chưa thử trên máy thật.** App chạy trên Android 8.0 – 17 ảo. Các bản lớn trước đó: [v0.35.0](https://github.com/kduyxqlc/rootguard/releases/tag/v0.35.0).

**Cập nhật module và app:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › chờ app tự mở lại › khởi động lại.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
