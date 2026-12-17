# Cài và thiết lập Aegis

[← Về trang chính](../README.md) · [Cổng root & Aegis](root-gate.md)

**Aegis Authenticator** là app tạo mã 6 số (TOTP) miễn phí, mã nguồn mở, không quảng cáo. Root Guard dùng nó ở chế độ
**Bảo mật cao** (PIN + mã Aegis). Aegis cũng dùng được cho GitHub, Google, Facebook… thay cho Google Authenticator.

Tên mục trong app có thể hơi khác tuỳ ngôn ngữ (Tiếng Việt / English); bên dưới ghi cả hai.

## 1. Cài đặt

Chỉ tải từ nguồn chính thức (nhà phát triển **Beem Development**), không dùng bản "mod":
[F-Droid](https://f-droid.org/packages/com.beemdevelopment.aegis/) ·
[Google Play](https://play.google.com/store/apps/details?id=com.beemdevelopment.aegis) ·
[GitHub](https://github.com/beemdevelopment/Aegis/releases).

## 2. Mở lần đầu

1. Màn hình chào › **Tiếp** (*Next*).
2. Chọn bảo mật kho: **Mật khẩu** (*Password*). **Đừng chọn "Không"** (*None*): kho không mã hoá thì app có root đọc
   được hết mã của bạn (`rguard test sugate` sẽ báo).
3. Đặt **mật khẩu kho**: dài, **khác PIN Root Guard** và khác superkey. Ghi ra giấy, cất cùng superkey.
4. Bật **mở khoá bằng vân tay** (*Biometric unlock*) nếu muốn, để mở nhanh hằng ngày. Thỉnh thoảng Aegis vẫn hỏi lại
   mật khẩu để bạn khỏi quên.

## 3. Cài đặt nên bật

Vào **⋮ › Cài đặt** (*Settings*):

* **Bảo mật** (*Security*):
  * **Bảo vệ màn hình** (*Screen security*): **bật** – chặn chụp/quay màn hình Aegis (mặc định đã bật).
  * **Chạm để hiện mã** (*Tap to reveal*): bật nếu hay dùng máy chỗ đông người.
  * **Tự khoá** (*Auto lock*): khoá khi thoát app, khi tắt màn hình.
* **Sao lưu** (*Backups*):
  * **Tự động sao lưu kho** (*Automatically back up the vault*): **bật**, chọn một thư mục được đồng bộ lên Google Drive
    (hoặc chép thủ công lên Drive định kỳ). File sao lưu đã mã hoá bằng mật khẩu kho, để trên Drive vẫn an toàn.
  * Reset máy: cài lại Aegis › **Nhập** (*Import*) › chọn file sao lưu › nhập mật khẩu kho.

## 4. Thêm mã Root Guard

Làm theo [Cổng root › Thêm Aegis](root-gate.md#thêm-aegis): WebUI Root Guard › ⚙ › **Mã dùng một lần (Aegis)** ›
**Tạo khoá** › **Mở Aegis** › **Lưu**. Mục "Root Guard" hiện mã mới mỗi 30 giây.

Thêm thủ công (khi nút Mở Aegis không chạy): **+** › **Nhập thủ công** (*Enter manually*) › Tên `Root Guard` › dán khoá
vào ô **Bí mật** (*Secret*) › giữ mặc định **TOTP · SHA1 · 6 chữ số · 30 giây** › Lưu.

## 5. Bảo vệ Aegis bằng Root Guard

WebUI › ⚙ › **Bảo vệ bộ nhớ app** › bật cho **Aegis**. Từ đó không tiến trình nào khác, kể cả app có root, đọc được
bộ nhớ của Aegis (kiểm bằng `rguard test protect` khi Aegis đang mở). `rguard check` cũng báo nếu chữ ký của Aegis bị
đổi (dấu hiệu bị thay bằng bản giả).

## Lưu ý an toàn

* **Không chụp/quay màn hình** khi đang thêm khoá, và không gửi khoá hay mã cho ai, kể cả người tự xưng "hỗ trợ".
* Giờ của máy phải đúng (bật **giờ tự động**), lệch giờ thì mã sẽ sai.
* Mất Aegis hay quên mật khẩu kho: xem [Khi mất mã](lost-codes.md).
