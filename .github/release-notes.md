**Terminal hiểu lệnh kiểu Termux** · app 0.29.3, module v2.53.10, RootGuardK 0.24.9 (thay đổi so với v0.48.0)

* **Bật lại là duyệt** (module 2.53.9 + RootGuardK 0.24.9): Root Guard tắt một mô-đun mà bạn bật lại trong SukiSU hoặc APatch thì từ lần khởi động sau nó để yên, không cần gõ lệnh.
* **Sửa lỗi tắt nhầm Zygisk Next** (module 2.53.9): sau vài lần khởi động lại, Root Guard tưởng nó bị sửa rồi tắt nó, dù chỉ tệp thông tin `module.prop` đổi còn mã y nguyên.
* **Sửa lỗi có thể làm máy treo** (RootGuardK 0.24.8): máy dùng Zygisk mà Android tự chạy lại giữa chừng (hệ thống bị sập, khởi động mềm) thì màn hình đứng luôn, phải giữ nút nguồn. Cần nạp bản KPM mới mới hết. Bấm "Khởi động mềm" trong SukiSU nay thành khởi động lại thật. Mới thử trong máy ảo.
* SukiSU: nạp RootGuardK bằng tay lúc máy đang chạy thì app nhận ra cổng vừa đóng và hiện nút **Mở cổng**; trang cứu hộ không còn đứng ở "…".
* **`sudo`, `pkg`, `apt` trong Terminal root**: dán lệnh từ hướng dẫn Termux là chạy. Phiên đã là root nên `sudo` chạy thẳng lệnh phía sau; `pkg install …` lấy gói từ kho của Root Guard.
* **RootGuardK 0.24.8** nạp được trên nhân SukiSU (đã chạy trên một máy thật, Red Magic 5G; phần gác NoMount mới thử trong máy ảo). Module và app đã nhận ra SukiSU (chữ hướng dẫn trong app vẫn viết theo APatch). Dùng APatch cũng nên Load lại vì lỗi treo ở trên.
