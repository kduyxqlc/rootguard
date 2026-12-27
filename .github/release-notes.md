**Terminal hiểu lệnh kiểu Termux** · app 0.29.1, module v2.53.2, RootGuardK 0.24.2 (thay đổi so với v0.48.0)

* **`sudo`, `pkg`, `apt` trong Terminal root**: dán lệnh từ hướng dẫn Termux là chạy. Phiên đã là root nên `sudo` chạy thẳng lệnh phía sau; `pkg install …` lấy gói từ kho của Root Guard.
* **RootGuardK 0.24.2** nạp được trên nhân SukiSU. Mới thử trong máy ảo, chưa chạy máy thật. Module và app đã nhận ra SukiSU (chữ hướng dẫn trong app vẫn viết theo APatch). Dùng APatch thì bản này không thêm gì: không cần Load lại.
