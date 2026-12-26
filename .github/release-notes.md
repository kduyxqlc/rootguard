**Terminal mới, đủ giao diện NewTerm** · app 0.29.0, module v2.52.0, RootGuardK 0.23.0 (thay đổi so với v0.47.0)

* **12 giao diện của NewTerm** (terminal trên iOS jailbreak), kèm hàng phím kiểu iOS. Chọn ở Cài đặt › Terminal › **Giao diện**.
* **Phông**: 7 kiểu có sẵn, đều đủ chữ tiếng Việt, hoặc **cài phông từ tệp** `.ttf`, `.otf`. Thêm chuông rung, bíp.
* **Mượt và dễ dùng hơn**: cuộn theo điểm ảnh, đang xem phía trên thì đứng yên, **Tìm** chữ, chạm liên kết, chạm hai lần chọn từ, giữ mũi tên thì lặp, chụm hai ngón đổi cỡ chữ và nhớ lại.
* **Gõ tiếng Việt** trong terminal: bật ở Cài đặt nếu bàn phím không cho gõ Telex/VNI.
* **An toàn hơn**: lõi Termux nay dựng từ mã nguồn trong kho và vá 9 lỗi (chuỗi lạ làm văng app, đứng máy, chép chữ lạ vào shell). Chương trình không tự ghi được bộ nhớ tạm; dán nhiều dòng thì hỏi trước.
* Đóng thẻ thì việc nền của thẻ đó dừng theo. Muốn chạy tiếp: `nohup` hoặc `setsid`.
* Module và RootGuardK không đổi: không phải Load lại.

**Đã thử:** Red Magic 5G (Android 11) và Android ảo 8 – 17. **Chưa thử trên máy thật:** ghi phân vùng (đừng dùng trên máy chính nếu không có cách cứu máy).

**Cập nhật:** mở `maint` nếu đang dùng RootGuardK, rồi app Root Guard › nút cập nhật, xong **khởi động lại máy**.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
