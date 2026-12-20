# Khi mất mã: quên PIN, mất app xác thực, mất dữ liệu

[← Về trang chính](../README.md)

> **Không ai lấy lại mật khẩu giúp bạn được, kể cả tác giả.** Root Guard không có mật khẩu chủ, không có cửa sau, không
> gửi gì lên mạng. **Đừng đưa PIN, mã hay superkey cho ai** tự xưng là "hỗ trợ". Mọi trường hợp dưới đây bạn đều tự làm
> được, vì ô **Điều khiển** của APatch luôn mở được cổng mà không cần PIN hay mã 6 số.

## Quên PIN

1. APatch › KPModule › RootGuardK › **Điều khiển** › gõ `maint`.
2. Nếu đang bị khoá vì nhập sai: gõ thêm `unlock` (khoá do 10 lần sai thì khởi động lại máy là hết).
3. WebUI › ⚙ › **Đổi PIN**: đặt PIN mới, không cần PIN cũ.
4. Gõ `seal`.

## Mất app xác thực (gỡ app, reset máy, đổi điện thoại)

* **Có file sao lưu**: cài lại app xác thực › nhập file sao lưu › nhập mật khẩu kho. Mã Root Guard trở lại như cũ.
* **Không có sao lưu**: `maint` › WebUI › ⚙ › **Tạo khoá** mới và thêm vào app xác thực (hoặc tạm chọn chế độ *Đơn giản*) ›
  `seal`.

## Mất toàn bộ dữ liệu (khôi phục cài đặt gốc)

Cấu hình Root Guard nằm trong `/data/adb` nên mất theo, **không còn gì khoá bạn**. APatch nằm trong phân vùng boot nên
vẫn còn: cài lại app APatch, nhập superkey, rồi cài lại KPM (Load thử trước) và module, đặt PIN mới.

## Thứ duy nhất không ai cứu được: superkey

Ghi superkey ra giấy, cất cùng mật khẩu kho của app xác thực. Có hai thứ đó, cộng với bản sao lưu của app xác thực, là
khôi phục được mọi thứ còn lại.
