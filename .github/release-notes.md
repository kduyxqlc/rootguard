**Sửa lỗi có thể làm máy treo** · app 0.31.0, module v2.56.0, RootGuardK 0.24.12 (thay đổi so với v0.48.0)

**Dùng được với trình quản lý root nào**

* **SukiSU Nova** 3.0.0 (nhân có KPM): hỗ trợ từ bản này, **v0.48.0 trở về trước thì chưa**.
* **APatch** 11307: như trước.
* **SukiSU-Ultra, ReSukiSU**: cùng cách làm, chưa ai thử.
* **KernelSU gốc, KernelSU Next, Magisk**: chỉ có phần quét và cảnh báo, không có khoá trong nhân và cổng PIN.

**Thay đổi**

* **App tự động hoá** (mặc định tắt): đăng ký một app đã có root để nó chạy mà không bị báo động, thu hồi bằng một nút. Ghi boot, phân vùng, tắt Root Guard vẫn bị chặn. App đó bị chiếm thì kẻ chiếm có root, nên chỉ đăng ký app bạn thật sự tin.
* **Sửa lỗi treo máy** (RootGuardK): máy dùng Zygisk mà Android tự chạy lại giữa chừng (hệ thống bị sập, khởi động mềm) thì màn hình đứng luôn, phải giữ nút nguồn. **Phải nạp bản KPM mới mới hết**, dùng APatch hay SukiSU cũng vậy. Bấm "Khởi động mềm" trong SukiSU nay thành khởi động lại thật.
* **Hết tắt nhầm Zygisk Next** (module): sau vài lần khởi động lại, Root Guard tưởng nó bị sửa rồi tắt nó, dù chỉ tệp thông tin `module.prop` đổi còn mã y nguyên.
* **Trang Mô-đun trong app** (Kiểm tra › Quản lý mô-đun): cùng danh sách với SukiSU hoặc APatch, bật, tắt, gỡ ngay tại đó. Mô-đun nào đang tắt thì ghi rõ do ai và vì sao; do Root Guard tắt thì xem lý do rồi bấm "Tin và bật lại".
* **Bật lại là duyệt** (module + RootGuardK): Root Guard tắt một mô-đun mà bạn bật lại trong SukiSU hoặc APatch thì từ lần khởi động sau nó để yên, không cần gõ lệnh.
* **Chạy được với SukiSU Nova**: RootGuardK nạp được, module và app nhận ra SukiSU, có nút **Mở cổng** khi nạp KPM lúc máy đang chạy. Hướng dẫn trong app ghi cho cả SukiSU Nova và APatch.
* **`sudo`, `pkg`, `apt` trong Terminal root**: dán lệnh từ hướng dẫn Termux là chạy. Phiên đã là root nên `sudo` chạy thẳng lệnh phía sau; `pkg install …` lấy gói từ kho của Root Guard.
* **RootGuardK trả lời bằng chữ trên SukiSU**: gõ lệnh trong ô Thực thi thì câu trả lời hiện thành thông báo ("Đã mở bảo trì 15 phút", "Sai PIN"…). Gõ sai thì báo mã lỗi, không còn "Thành công" cho mọi thứ. App có nút mở, đóng bảo trì.
* **Gõ `nghi` không còn bỏ trống lớp gác**: gõ `thuc` để gác tiếp, hoặc 10 phút sau nó tự gác tiếp nếu chưa nạp bản mới.
* **Cảnh báo nói rõ app nào** đứng sau lần bị chặn, và không còn báo nhầm "ghi phân vùng boot" do chính bài thử của Root Guard. Máy SukiSU hiện đúng chữ SukiSU thay cho APatch.
* **Khoá địa chỉ cập nhật** của module Root Guard sau khi khởi động xong (cần RootGuardK mới).
* Thông báo gọn hơn: bỏ dòng trống và mã băm dài.

**Cập nhật**: cài app và module → khởi động lại → nạp RootGuardK mới:
* SukiSU Nova › KPM: RootGuardK › Thực thi `nghi` → Cài KPM, chọn kiểu lưu lại (Embed) → thử. Đừng bấm Gỡ cài đặt.
* APatch › KPModule: Điều khiển `nghi` → Load → thử → `maint` → Install. Đừng bấm Dỡ bỏ.

**Đã thử tới đâu**: RootGuardK 0.24.11, module 2.55.1 và app 0.31.0, gồm cả app tự động hoá, đạt mọi bài thử trên một máy thật (Red Magic 5G, Android 11, SukiSU Nova 3.0.0). Phần thêm ở 0.24.12 và module 2.56.0 mới thử trong máy ảo. Trên APatch, bản này mới thử trong máy ảo. App 0.31.0 thử trên Android ảo 8 đến 17.
