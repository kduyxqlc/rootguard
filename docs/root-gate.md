# Cổng root có mật khẩu

[← Về trang chính](../README.md)

Khi bật, Termux và `adb shell` **không có root** cho tới khi bạn mở cổng. Các app khác đã được cấp root trong APatch
không bị ảnh hưởng. Mọi thao tác nằm trong **WebUI**: APatch › APModule › chạm vào thẻ Root Guard.

Muốn đổi cài đặt thì mở bảo trì trước: APatch › KPModule › RootGuardK › **Điều khiển** › gõ `maint`. Làm xong gõ `seal`.

> 🔒 **Khoá luôn app APatch** bằng tính năng khoá ứng dụng của máy (vân tay hoặc mật khẩu). App APatch lưu sẵn superkey,
> nên ai mở được nó là vượt được cổng PIN.

## Hai chế độ (chọn lúc cài module bằng phím âm lượng)

* **Đơn giản** (âm lượng +): mở cổng bằng PIN. Đủ để chống người cầm máy mở Termux gõ `su`.
* **Bảo mật cao** (âm lượng −): mở bằng PIN **+** mã 6 số của Aegis. Mã đổi sau 30 giây và không dùng lại được, nên
  bị quay màn hình cũng vô dụng.

Đổi chế độ sau này: WebUI › ⚙ › **Chế độ**.

## Đặt PIN

WebUI › ⚙ › **Đặt PIN** (6–64 số) › nhập lại › Lưu. PIN lưu dạng PBKDF2-SHA256 có salt. Sai 5 lần bị khoá 5 phút, sai
10 lần bị khoá tới lần khởi động sau.

## Thêm Aegis

Chưa có Aegis? Xem [hướng dẫn cài và thiết lập Aegis](aegis.md) trước.

1. Cài **Aegis Authenticator** (Beem Development, mã nguồn mở, tự chặn chụp màn hình), chỉ từ nguồn chính thức:
   [F-Droid](https://f-droid.org/packages/com.beemdevelopment.aegis/) ·
   [Google Play](https://play.google.com/store/apps/details?id=com.beemdevelopment.aegis) ·
   [GitHub](https://github.com/beemdevelopment/Aegis/releases).
2. Mở Aegis lần đầu: đặt **mật khẩu kho** (khác PIN Root Guard), bật vân tay nếu muốn, bật **Sao lưu tự động**.
3. Trong WebUI (đang mở bảo trì, **đừng chụp hay quay màn hình**): ⚙ › **Mã dùng một lần (Aegis)** › **Tạo khoá** ›
   **Mở Aegis** › Lưu. Hoặc bấm **Sao chép**, rồi trong Aegis chọn **+** › *Nhập thủ công* › dán vào ô Bí mật.
4. Quay lại WebUI, nhập mã 6 số Aegis đang hiện › **Xác nhận**. Chế độ chỉ được bật khi mã khớp, nên dán sai khoá
   cũng không khoá bạn ở ngoài. Xong gõ `seal`.

## Mở cổng hằng ngày

WebUI › nhập **PIN** › *Tiếp* › sang Aegis xem mã › mở lại thẻ Root Guard › nhập **mã 6 số**. KPM nhớ "PIN đúng" trong
2 phút, nên trang WebUI bị đóng giữa chừng cũng không sao. Cũng có thể gõ một lần trong ô Điều khiển:
`su <PIN> <mã> [phút]`. Đóng cổng: nút **Đóng cổng ngay**, hoặc gõ `dong`.

## Bảo vệ bộ nhớ app

WebUI › ⚙ › **Bảo vệ bộ nhớ app** › bật cho Aegis, app ngân hàng, ví… (cần bảo trì, tối đa 16 app). Mọi tiến
trình khác, kể cả app có root, không đọc/ghi được bộ nhớ của các app này. Lưu ý: module Zygisk chạy *bên trong* app
nên không bị lớp này chặn.

## Tự kiểm chứng

* `rguard test sugate`: diễn tập 8 đòn tấn công vào cổng, kiểm tra kho Aegis đã mã hoá chưa.
* `rguard test protect`: thử đọc trộm bộ nhớ các app được bảo vệ (mở app đó trước).

Quên PIN hay mất Aegis: xem [Khi mất mã](lost-codes.md).
