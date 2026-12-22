**app 0.17.1 · module v2.40.0 · RootGuardK 0.19.0** (thay đổi so với v0.33.0)

Bản vá bảo mật: rà lại mọi thứ mà một app **đã có root** có thể sửa hoặc lách trong Root Guard.

**Khoá thêm trong nhân (cần RootGuardK 0.19)**
* **Bộ quét virus**: bộ gốc (YARA, luật, mã băm, chương trình ClamAV) không sửa được nữa ngoài giờ bảo trì. Bản tải mỗi ngày chỉ cộng thêm luật, nên bị sửa cũng không làm bộ gốc bỏ sót. Tự khoá ở lần quét có mạng đầu tiên, không cần mở bảo trì.
* Không gắn đè được (`mount --bind`) lên các thư mục đang khoá.
* Phân vùng `abl`, `xbl`; ghi vòng vào boot qua cả ổ đĩa hoặc ổ ảo device-mapper.
* Tệp cài đặt của app Root Guard và app APatch.

**Lỗ hổng đã vá**
* Con số trong tệp trạng thái có thể giấu lệnh, và Root Guard chạy lệnh đó bằng root; với vài tệp là ngay lúc khởi động. App từng có root có thể lợi dụng để giữ root sau khi bị thu hồi quyền, hoặc làm chốt chặn dừng trước khi cách ly module độc. **Nên cập nhật vì lỗi này.**
* Đặt tên tệp thật dài thì lách được khoá thư mục KPM và script khởi động.
* Module đặt tên theo mẫu của bài diễn tập tự nhận là "đã duyệt" được.
* ClamAV lặng lẽ bỏ kho mẫu thật nếu có tệp kho giả bên cạnh. Nay chỉ nạp kho có chữ ký và đếm số mẫu đã nạp.
* **Nhân 6.0 trở lên**: RootGuardK đọc nhầm dữ liệu của nhân, có thể làm treo máy. Từ nhân 6.5 phần khoá tệp nay tự tắt và báo rõ (chưa hỗ trợ).
* Lệnh tắt `rguard` bị thay thì không bị phát hiện; công cụ của terminal root bị sửa vẫn sống qua khởi động lại.

**Chưa chặn được** (ghi rõ trong [THREAT_MODEL](https://github.com/kduyxqlc/rootguard/blob/main/THREAT_MODEL.md), mục 26): app đang có root ngay lúc quét vẫn giết được lượt quét hoặc sửa kết quả hiển thị. Đừng cấp root cho app lạ.

**Đã thử:** bài thử tự động với `mksh` và `dash`; app chạy trên máy ảo Android 8.0, 8.1, 9, 10, 11, 14, 15, 16, 17. **RootGuardK 0.19 CHƯA thử trên máy thật:** bấm **Load** để thử trước, chạy `rguard test kpm`, ổn rồi mới **Install**.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › chờ app tự mở lại › khởi động lại › quét virus một lần khi có mạng.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
