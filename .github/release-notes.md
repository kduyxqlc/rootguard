**Sửa lỗi có thể làm máy treo** · app 0.31.0, module v2.55.0, RootGuardK 0.24.11 (thay đổi so với v0.48.0)

* **App tự động hoá** (module 2.55 + app 0.31, mặc định tắt): đăng ký một app đã có root để nó chạy mà không bị báo động, thu hồi bằng một nút. Ghi boot, phân vùng, tắt Root Guard vẫn bị chặn. App đó bị chiếm thì kẻ chiếm có root, nên chỉ đăng ký app bạn thật sự tin. Chưa thử trên máy thật.
* **Sửa lỗi treo máy** (RootGuardK): máy dùng Zygisk mà Android tự chạy lại giữa chừng (hệ thống bị sập, khởi động mềm) thì màn hình đứng luôn, phải giữ nút nguồn. **Phải nạp bản KPM mới mới hết**, dùng APatch hay SukiSU cũng vậy. Bấm "Khởi động mềm" trong SukiSU nay thành khởi động lại thật.
* **Hết tắt nhầm Zygisk Next** (module): sau vài lần khởi động lại, Root Guard tưởng nó bị sửa rồi tắt nó, dù chỉ tệp thông tin `module.prop` đổi còn mã y nguyên.
* **Trang Mô-đun trong app** (Kiểm tra › Quản lý mô-đun): cùng danh sách với SukiSU hoặc APatch, bật, tắt, gỡ ngay tại đó. Mô-đun nào đang tắt thì ghi rõ do ai và vì sao; do Root Guard tắt thì xem lý do rồi bấm "Tin và bật lại".
* **Bật lại là duyệt** (module + RootGuardK): Root Guard tắt một mô-đun mà bạn bật lại trong SukiSU hoặc APatch thì từ lần khởi động sau nó để yên, không cần gõ lệnh.
* **Chạy được với SukiSU**: RootGuardK nạp được, module và app nhận ra SukiSU, có nút **Mở cổng** khi nạp KPM lúc máy đang chạy. Chữ hướng dẫn trong app vẫn viết theo APatch.
* **`sudo`, `pkg`, `apt` trong Terminal root**: dán lệnh từ hướng dẫn Termux là chạy. Phiên đã là root nên `sudo` chạy thẳng lệnh phía sau; `pkg install …` lấy gói từ kho của Root Guard.
* **RootGuardK trả lời bằng chữ trên SukiSU**: gõ lệnh trong ô Thực thi thì câu trả lời hiện thành thông báo ("Đã mở bảo trì 15 phút", "Sai PIN"…). Gõ sai thì báo mã lỗi, không còn "Thành công" cho mọi thứ. App có nút mở, đóng bảo trì.
* **Gõ `nghi` không còn bỏ trống lớp gác**: gõ `thuc` để gác tiếp, hoặc 10 phút sau nó tự gác tiếp nếu chưa nạp bản mới.
* Thông báo gọn hơn: bỏ dòng trống và mã băm dài.

**Cập nhật**: cài app và module → khởi động lại → Load RootGuardK mới → thử → Install.

**Đã thử tới đâu**: RootGuardK 0.24.9 chạy trên một máy thật (Red Magic 5G, Android 11, SukiSU); 0.24.11 mới thử trong máy ảo. Bản này trên APatch mới thử trong máy ảo. App 0.30.0 thử trên Android ảo 8 đến 17.
