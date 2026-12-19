# App Root Guard (beta)

[← Về trang chính](../README.md)

App Android đi kèm module Root Guard: xem trạng thái, nhận thông báo, duyệt module và **terminal riêng** thay cho
Termux. Tải `RootGuard_app_<phiên bản>.apk` ở [Releases](https://github.com/kduyxqlc/rootguard/releases).

## Cài lần đầu

1. Cài module Root Guard **v2.17** trở lên và APK.
2. APatch › Siêu người dùng › bật **Root Guard**.
3. Mở bảo trì (Control: `maint`), mở cổng root, vào tab **Terminal** của app, gõ `rguard app link`, rồi `seal` + `dong`.
   App được thêm vào cổng root: **chỉ có root khi bạn mở cổng**, như Termux.

## Ba tab

* **Trạng thái**: kết quả `rguard check` mới nhất, phiên bản, cổng root đang mở/đóng. Nút nhanh: kiểm tra, nhật ký KPM,
  kiểm nhật ký, diễn tập, báo app có root, đóng cổng. Mỗi nút gõ lệnh vào terminal.
* **Terminal**: terminal đầy đủ (thư viện terminal của Termux, Apache-2.0), hàng phím ESC/TAB/CTRL/ALT/mũi tên.
  Cổng mở thì vào thẳng shell root (có sẵn lệnh `rguard`); cổng đóng thì vào shell thường và báo lý do. Mở cổng xong
  bấm **Phiên root mới**. Chụm/xoè hai ngón để đổi cỡ chữ.
* **Module**: module bị cách ly, nút **Xem báo cáo** và **Duyệt** (cần `maint`).

## Thông báo

Có app thì Root Guard gửi thông báo qua app (hiện dưới tên **Root Guard**), không qua Shell nữa. Chỉ tiến trình root
gửi được: bộ nhận đòi một quyền mà app thường không có.

## Riêng tư

App không xin quyền Internet. Trạng thái do `rguard` (root) chép vào thư mục riêng của app; app không tự đọc
`/data/adb`. Lệnh: `rguard app` (xem tình trạng), `rguard app sync` (gửi lại trạng thái).
