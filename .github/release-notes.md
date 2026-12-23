**app 0.22.0 · Root Guard Tools 0.2.0 · module v2.45.0 · RootGuardK 0.22.0 (không đổi, không cần nạp lại)** (thay đổi so với v0.38.0)

**Sửa lỗi: đã mở `maint` mà app vẫn báo khoá**
* Nút **Cập nhật**, **Đưa Tools vào cổng**, ghi mốc… bấm trong app đều bị từ chối trên máy thật dù đã mở bảo trì. Lỗi nằm ở Root Guard: việc chạy nền và Terminal của app bị RootGuardK coi là tiến trình lạ. Khoá chỉ từ chối nhầm, không mở nhầm cho ai.
* Khi bị khoá, app nói rõ lý do: chưa mở bảo trì, hay lệnh gõ sai chỗ.
* Hết hai cảnh báo nhầm lúc cài bản mới và lúc vừa cấp root cho app.

**Hai app hết trùng nhau**
* Đã cài Root Guard Tools thì app Root Guard chỉ còn **Trang chủ, Kiểm tra, Cài đặt**. Terminal và Tệp dùng ở Tools. Gỡ Tools thì hai mục hiện lại.
* Lệnh cần bảo trì: app Root Guard › Cài đặt › Nâng cao › **Terminal bảo trì**.

**Root Guard Tools 0.2.0**
* Nút **Vì sao app này không chạy?** (trang Máy): so app với máy, chỉ ra app đòi gì mà máy thiếu, kèm cách sửa. Mở được cả tệp APK chưa cài.

**Cập nhật từ v0.38.0: lần này dùng nút của APatch** (nút trong app bị đúng lỗi trên)
1. RootGuardK › Điều khiển: `maint`.
2. APatch › APModule › Root Guard › **Cập nhật** › **khởi động lại**.
3. Mở app Root Guard › nút cập nhật ở Trang chủ (app), rồi Cài đặt › cập nhật Tools.
4. `maint` › app Root Guard › **Đưa Tools vào cổng** › `seal`.

**Đã thử:** dựng lại được lỗi của việc chạy nền trên máy dựng rồi sửa; hai app thử trên Android ảo. **Chưa thử trên máy thật**, nhất là Terminal bảo trì.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
