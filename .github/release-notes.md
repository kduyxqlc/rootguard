**Terminal hiểu lệnh kiểu Termux** · app 0.29.3, module v2.53.4, RootGuardK 0.24.7 (thay đổi so với v0.48.0)

* SukiSU: nạp RootGuardK bằng tay lúc máy đang chạy thì app nhận ra cổng vừa đóng và hiện nút **Mở cổng**; trang cứu hộ không còn đứng ở "…".
* **`sudo`, `pkg`, `apt` trong Terminal root**: dán lệnh từ hướng dẫn Termux là chạy. Phiên đã là root nên `sudo` chạy thẳng lệnh phía sau; `pkg install …` lấy gói từ kho của Root Guard.
* **RootGuardK 0.24.7** nạp được trên nhân SukiSU (đã chạy trên một máy thật, Red Magic 5G; phần gác NoMount mới thử trong máy ảo). Module và app đã nhận ra SukiSU (chữ hướng dẫn trong app vẫn viết theo APatch). Dùng APatch thì bản này không thêm gì: không cần Load lại.
