**Sửa lỗi có thể làm máy treo** · app 0.29.4, module v2.53.11, RootGuardK 0.24.11 (thay đổi so với v0.48.0)

* **Sửa lỗi treo máy** (RootGuardK): máy dùng Zygisk mà Android tự chạy lại giữa chừng (hệ thống bị sập, khởi động mềm) thì màn hình đứng luôn, phải giữ nút nguồn. **Phải nạp bản KPM mới mới hết**, dùng APatch hay SukiSU cũng vậy. Bấm "Khởi động mềm" trong SukiSU nay thành khởi động lại thật.
* **Hết tắt nhầm Zygisk Next** (module): sau vài lần khởi động lại, Root Guard tưởng nó bị sửa rồi tắt nó, dù chỉ tệp thông tin `module.prop` đổi còn mã y nguyên.
* **Bật lại là duyệt** (module + RootGuardK): Root Guard tắt một mô-đun mà bạn bật lại trong SukiSU hoặc APatch thì từ lần khởi động sau nó để yên, không cần gõ lệnh.
* **Chạy được với SukiSU**: RootGuardK nạp được, module và app nhận ra SukiSU, có nút **Mở cổng** khi nạp KPM lúc máy đang chạy. Chữ hướng dẫn trong app vẫn viết theo APatch.
* **`sudo`, `pkg`, `apt` trong Terminal root**: dán lệnh từ hướng dẫn Termux là chạy. Phiên đã là root nên `sudo` chạy thẳng lệnh phía sau; `pkg install …` lấy gói từ kho của Root Guard.
* **Gõ sai là báo lỗi** (RootGuardK): ô Thực thi của SukiSU trước đây báo "Thành công" cho mọi thứ gõ vào; nay chỉ lệnh đúng, PIN đúng mới báo vậy.
* **Gõ `nghi` không còn bỏ trống lớp gác**: gõ `thuc` để gác tiếp, hoặc 10 phút sau nó tự gác tiếp nếu chưa nạp bản mới.
* Thông báo gọn hơn: bỏ dòng trống và mã băm dài.

**Cập nhật**: cài app và module → khởi động lại → Load RootGuardK mới → thử → Install.

**Đã thử tới đâu**: RootGuardK 0.24.9 chạy trên một máy thật (Red Magic 5G, Android 11, SukiSU); 0.24.11 mới thử trong máy ảo. Bản này trên APatch mới thử trong máy ảo. App 0.29.4 thử trên Android ảo 8 đến 17.
