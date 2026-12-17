# Lệnh

[← Về trang chính](../README.md)

Tạo lệnh tắt trong Termux một lần (vì `sudo` của Termux không tìm thấy `rguard`):

```sh
echo "alias rguard='sudo /system/bin/sh /data/adb/modules/root_guard/bin/rg'" >> ~/.bashrc && source ~/.bashrc
```

Các lệnh chạy được khi cổng root đang mở. Gộp nhiều lệnh trên một dòng bằng dấu `;`, ví dụ
`rguard baseline; rguard check`.

## Hằng ngày

* `rguard check`: kiểm tra toàn máy và cảnh báo sớm.
* `rguard baseline`: ghi mốc mới. Chạy lần đầu, và sau mỗi lần bạn cập nhật APatch, cấp quyền hay cài app hợp lệ.
* `rguard status`: module bị cách ly và lý do.
* `rguard kpm log`: RootGuardK đã chặn gì, ai làm.

## Cài module và chạy script

* `rguard scan <file.zip>`: quét module trước khi cài.
* `rguard scan <file.sh>`: quét một script trước khi chạy.
* `rguard run <file.sh> [tham số]`: quét rồi mới chạy. Có dấu hiệu nguy hiểm thì dừng lại, phải gõ `chay` mới chạy. Luôn
  chạy đúng bản đã quét. **Thay cho `sudo sh file.sh`.**
* `rguard approve <id|all>`: duyệt module bị giữ lại.
* `rguard strict on|off`: giữ lại mọi bản cập nhật module chờ bạn duyệt.

## Cổng root và bảo vệ bộ nhớ (cần `maint`)

* `rguard sugate`: trạng thái. `rguard sugate setup`: đặt PIN. `rguard sugate mode pin|totp|pin+totp`: đổi chế độ.
* `rguard protect`: danh sách app được bảo vệ. `rguard protect add|del <gói>`: thêm/bớt.

## Diễn tập (vô hại)

* `rguard test kpm`: các lớp chặn của KPM.
* `rguard test su`: đóng vai từng app có root để chắc không app nào bị mất root.
* `rguard test sugate`: 8 đòn tấn công vào cổng root.
* `rguard test protect`: đọc trộm bộ nhớ app được bảo vệ.
* `rguard test canhbao`: cảnh báo sớm (chỉ đọc).

## Thông báo

* Sau mỗi lần khởi động, Root Guard tự kiểm tra và **bật thông báo cho mọi cảnh báo mới** (kể cả mức CHÚ Ý). Cảnh báo
  đã báo rồi thì không báo lại.
* `rguard notify test`: gửi một thông báo thử. Không thấy gì thì vào Cài đặt › Ứng dụng › **Shell** › bật thông báo
  (Root Guard gửi thông báo dưới tên app Shell).
* `rguard watch on|off`: kiểm tra lại khi bạn **mở màn hình**, tối đa mỗi 3 giờ một lần (mặc định **tắt**). Chỉ chờ sự
  kiện bật màn hình, không quét liên tục. `rguard watch every <giờ>` để đổi khoảng cách.

## Cập nhật

* APatch hiện nút **Cập nhật** khi có bản mới. Không bao giờ tự cài; muốn cài thì `maint` trước.
* `rguard update off|on`: tắt/bật nút nhắc này (lựa chọn được giữ qua các lần cập nhật).

## Logo trạng thái (beta, chỉ Red Magic 5G/5S)

* `rguard splash tao`: tạo nền từ splash gốc của máy và bật.
* `rguard splash restore`: trả logo gốc và tắt tự cập nhật. `rguard splash off|on`: tắt/bật.

## Ô Điều khiển của RootGuardK (APatch › KPModule › RootGuardK)

* `maint`: mở bảo trì 15 phút. `seal`: đóng bảo trì.
* `su <PIN> [mã] [phút]`: mở cổng root. `dong`: đóng cổng.
* `lock` / `unlock`: bật/tắt các lớp chặn. `reset`: đặt lại bộ đếm. Để trống: xem trạng thái.

Toàn bộ lệnh: `rguard help` và `rguard help kpm`.
