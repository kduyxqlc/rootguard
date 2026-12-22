**app 0.17.1 · module v2.40.0 · RootGuardK 0.19.0** (thay đổi so với v0.33.0)

Bản vá bảo mật: rà lại mọi thứ mà một app **đã có root** có thể sửa hoặc lách trong Root Guard.

**Khoá thêm trong nhân (cần RootGuardK 0.19)**
* **Bộ quét virus**: bộ gốc (YARA, luật, mã băm, chương trình ClamAV) không sửa được nữa ngoài giờ bảo trì. Bản tải mỗi ngày chỉ cộng thêm luật, nên bị sửa cũng không làm bộ gốc bỏ sót. Tự khoá ở lần quét có mạng đầu tiên, không cần mở bảo trì.
* Không gắn đè được (`mount --bind`) lên các thư mục đang khoá.
* Phân vùng `abl`, `xbl`; ghi vòng vào boot qua cả ổ đĩa hoặc ổ ảo device-mapper.
* Tệp cài đặt của app Root Guard và app APatch.

**Cập nhật an toàn hơn**
* Nút Cập nhật **không tự cài RootGuardK** lên máy chưa ai thử nữa, vì bản không hợp nhân có thể treo máy lúc khởi động. App để sẵn tệp trong Download và chỉ cách nạp thử (Load); chạy ổn thì bấm Cập nhật lần nữa để lưu.
* Máy khởi động hỏng hai lần thì Root Guard tắt mọi module chưa duyệt, ngoài việc tự cất RootGuardK như trước. Trên nhân chưa thử, RootGuardK không còn chặn dịch vụ của hãng nạp module cảm ứng, Wi-Fi. Logo trạng thái chỉ ghi trên Red Magic 5G/5S.

**Máy khác Red Magic 5G**
* Nhân chưa được thử với RootGuardK thì app và lúc cài module đều nhắc, kèm nút **Gửi thông tin máy** để nhờ hỗ trợ (Cài đặt › RootGuardK, hoặc `rguard device`).

**Lỗ hổng đã vá**
* Con số trong tệp trạng thái có thể giấu lệnh, và Root Guard chạy lệnh đó bằng root; với vài tệp là ngay lúc khởi động. App từng có root có thể lợi dụng để giữ root sau khi bị thu hồi quyền, hoặc làm chốt chặn dừng trước khi cách ly module độc. **Nên cập nhật vì lỗi này.**
* Đặt tên tệp thật dài thì lách được khoá thư mục KPM và script khởi động.
* Module đặt tên theo mẫu của bài diễn tập tự nhận là "đã duyệt" được.
* ClamAV lặng lẽ bỏ kho mẫu thật nếu có tệp kho giả bên cạnh. Nay chỉ nạp kho có chữ ký và đếm số mẫu đã nạp.
* **Nhân 6.0 trở lên**: RootGuardK đọc nhầm dữ liệu của nhân, có thể làm treo máy. Từ nhân 6.5 phần khoá tệp nay tự tắt và báo rõ (chưa hỗ trợ).
* Trình duyệt trên Android 8 không hiện địa chỉ thật của trang đang xem.
* Lệnh tắt `rguard` bị thay thì không bị phát hiện; công cụ của terminal root bị sửa vẫn sống qua khởi động lại.

**Chưa chặn được** (ghi rõ trong [THREAT_MODEL](https://github.com/kduyxqlc/rootguard/blob/main/THREAT_MODEL.md), mục 26): app đang có root ngay lúc quét vẫn giết được lượt quét hoặc sửa kết quả hiển thị. Đừng cấp root cho app lạ.

**Đã thử:** bài thử tự động với `mksh` và `dash`; app chạy trên máy ảo Android 8.0, 8.1, 9, 10, 11, 14, 15, 16, 17. Riêng bước tải tệp xong chưa thử được trên 8.1 và 17 (máy ảo không tới được máy chủ thử). **RootGuardK 0.19 CHƯA thử trên máy thật:** bấm **Load** để thử trước, chạy `rguard test kpm`, ổn rồi mới **Install**.

**Cập nhật:** mở `maint` › mở cổng root › nút cập nhật ở góc trên phải Trang chủ › chờ app tự mở lại › khởi động lại. Lần này chỉ module và app được cài.
**RootGuardK 0.19:** sau đó bấm Cập nhật lần nữa và làm theo hướng dẫn nạp thử. Lưu xong, khởi động lại, rồi quét virus một lần khi có mạng để khoá bộ quét.
**Cài mới:** xem [README](https://github.com/kduyxqlc/rootguard#cài-đặt).

Tệp do GitHub Actions dựng từ mã nguồn; kiểm tra bằng `SHA256SUMS.txt` hoặc `gh attestation verify <tệp> -R kduyxqlc/rootguard`.
