# App Root Guard (beta)

[← Về trang chính](../README.md)

App Android đi kèm module Root Guard: xem trạng thái, nhận thông báo, duyệt module và **terminal riêng** thay cho
Termux. Tải `RootGuard_app_<phiên bản>.apk` ở [Releases](https://github.com/kduyxqlc/rootguard/releases).

## Cài lần đầu

1. Cài module Root Guard **v2.18** trở lên, nạp RootGuardK **0.15** trở lên, cài APK.
2. APatch › Siêu người dùng › bật **Root Guard**.
3. Mở bảo trì (Control: `maint`), mở cổng root (lần cuối bằng WebUI), vào tab **Terminal** của app, gõ
   `rguard app link`, rồi `seal` + `dong`. App vào cổng root: **chỉ có root khi bạn mở cổng**, như Termux.
4. Từ giờ mở cổng ngay trong app: **Trang chủ › Mở bằng PIN**.

## Bốn tab (thanh dưới)

* **Trang chủ**: thẻ trạng thái (AN TOÀN / CẦN XEM / NGUY HIỂM), thẻ cổng root (**Mở bằng PIN**, **Đóng cổng**),
  danh sách cần chú ý, báo cáo đầy đủ. Nút **Kiểm tra ngay** và **Diễn tập** ở cuối, sát ngón tay.
* **Terminal**: terminal đầy đủ (thư viện terminal của Termux, Apache-2.0). Dấu nhắc nằm sát hàng phím. Hàng lệnh
  nhanh (check, kpm log, log verify, redteam…) và hàng phím phụ 2 dòng như Termux. Cổng mở thì vào thẳng shell root;
  cổng đóng thì vào shell thường và báo lý do. Chụm/xoè hai ngón để đổi cỡ chữ.
* **Module**: module bị cách ly, nút **Xem báo cáo** và **Duyệt** (cần `maint`).
* **Nhật ký**: nhật ký Root Guard và sự kiện RootGuardK, nút **Kiểm nhật ký**.

## Mở cổng bằng PIN trong app

App gửi PIN tới RootGuardK như WebUI; nhân chỉ nhận từ đúng uid của app đã `link` (dòng `app=` trong cấu hình cổng)
và vẫn giới hạn 5/10 lần sai. Kết quả trả về bằng mã lỗi, app không đọc được dmesg hay tệp cấu hình cổng. Bản beta
**chưa chặn chụp/quay màn hình** để tiện góp ý giao diện.

## Bộ công cụ trong terminal

bash, nano, less, curl, jq, git, vim, htop và busybox, dựng từ mã nguồn trong CI của dự án (ghim phiên bản và mã băm,
có attestation), không dùng apt hay kho gói bên ngoài. Applet nguy hiểm của busybox (mount, insmod, su…) bị tắt.

* **Shell thường** (cổng đóng): dùng thư mục của app.
* **Shell root** (cổng mở): `rguard` dựng môi trường riêng trong `/data/adb/root_guard/term`, lấy công cụ thẳng từ APK
  đã ký. Không đọc `.bashrc`, PATH hay cấu hình trong thư mục app, nên mã độc chạy dưới quyền app không cài sẵn được gì
  để chờ bạn mở cổng.
* **Mạng**: app không có quyền Internet, nên `curl`/`git` qua mạng chỉ chạy trong shell root.

## Bản test

`RootGuard_app_<phiên bản>_test.apk` giống bản thường (cùng tên gói, cài đè được) và có thêm hai nút ở Trang chủ:
**Test toàn bộ** chạy `rguard selftest` (mọi bài diễn tập, kiểm môi trường, bộ công cụ, `rguard check`; cần cổng root
đang mở), ghi log vào `/sdcard/Download/RootGuard_test_<giờ>.txt`; **Sao chép log** chép log vào bộ nhớ tạm để dán gửi.
Log đã lọc các dòng PIN/mã/khoá.

## Thông báo

Có app thì Root Guard gửi thông báo qua app (hiện dưới tên **Root Guard**), không qua Shell nữa. Chỉ tiến trình root
gửi được: bộ nhận đòi một quyền mà app thường không có.

## Riêng tư

App không xin quyền Internet. Trạng thái do `rguard` (root) chép vào thư mục riêng của app; app không tự đọc
`/data/adb`. Lệnh: `rguard app` (xem tình trạng), `rguard app sync` (gửi lại trạng thái).
