# Quét virus (tuỳ chọn)

Bộ quét **không có sẵn trong app** (để app nhẹ). Người cần thì tự tải; tệp lấy từ release `av-v*` của Root Guard và được kiểm
mã băm trước khi cài. Đây là tính năng **thử nghiệm**, không thay phần mềm diệt virus chuyên dụng.

## Cần gì

* **Module Root Guard** và **quyền root**. **Không cần KPM (RootGuardK)**.
* Có KPM: mở cổng root bằng PIN trước. Không có KPM: cấp root cho app Root Guard (hoặc Termux) trong APatch › Siêu người dùng.

## Tải và dùng trong app

Vào tab **Kiểm tra**, thẻ **Virus** (các mục phụ ở nút **Thêm…**):

1. **Tải bộ quét virus**: YARA + luật + mã băm mã độc công khai (khoảng 1 MB).
2. *(Tuỳ chọn)* **ClamAV: tải bộ quét lớn**: khoảng 120 MB (nên dùng Wi-Fi); khi quét dùng khoảng 1 GB RAM.
   Kho mẫu ClamAV tải thẳng từ máy chủ ClamAV, không qua GitHub.
3. **Quét mọi app**. Lần đầu có thể mất vài phút; terminal hiện tiến độ `ClamAV 12/47`.
   Có ClamAV thì lượt quét **chạy nền**: cổng root đóng hay thoát terminal vẫn quét tiếp, xong có thông báo;
   xem lại kết quả bằng `rguard av last`.

**Chỉ quét thứ cần quét** (nhanh hơn nhiều):

* **Chọn app**: đánh dấu một hoặc nhiều app rồi bấm **Quét**.
* **Chọn tệp**: mở tab Tệp, chạm vào tệp › **Quét virus**. Nhiều tệp/thư mục: giữ để chọn › Thêm › **Quét virus**.

Trong **Thêm…**: quét thư mục Download, quét cả app hệ thống, xem kết quả gần nhất, dừng quét, thử bộ
quét, bật/tắt tự quét app mới cài, cập nhật hoặc xoá ClamAV. Mỗi lúc chỉ chạy một lượt quét.

## Lệnh (terminal)

| Việc | Lệnh |
|---|---|
| Tải / cập nhật bộ quét | `rguard av update` |
| Tải ClamAV (tuỳ chọn) | `rguard av clamav install` |
| Quét app đã cài / cả hệ thống / Download | `rguard av scan` · `scan all` · `scan files` |
| Quét app, tệp, thư mục tự chọn | `rguard av scan <gói> <tệp> <thư mục>…` |
| Tự quét app mới cài | `rguard av watch on` / `off` |
| Cập nhật kho mẫu / xoá ClamAV | `rguard av clamav update` / `remove` |
| Xem kết quả gần nhất / dừng quét | `rguard av last` / `rguard av stop` |
| Thử bộ quét bằng mẫu vô hại | `rguard av test` |

## Thử xem bộ quét có hoạt động

Nhanh nhất: **Thêm… › Thử xem bộ quét có hoạt động** (hoặc `rguard av test`). Muốn tự thử với ClamAV:

Tệp thử EICAR là tệp chuẩn, **vô hại**, mọi phần mềm diệt virus đều nhận ra:

```
printf '%s' 'X5O!P%@AP[4\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*' > /sdcard/Download/eicar.txt
rguard av scan /sdcard/Download/eicar.txt
rm /sdcard/Download/eicar.txt
```

Có ClamAV thì phải thấy `[NGUY HIỂM] eicar.txt: ClamAV:Eicar-Test-Signature`.

## Bộ quét có bị mã độc tráo được không?

Bộ quét nằm trong `/data/adb/root_guard/av`. App không có root không đụng tới được. App **có root** thì được: RootGuardK không khoá thư
mục này vì bộ quét cập nhật hằng ngày. Từ module v2.39.0, trước mỗi lượt quét Root Guard so mã băm với bản trên GitHub: khác thì tải lại
bản chính thức, xoá tệp lạ trong kho mẫu ClamAV; tải lại không được thì dừng chứ không báo sạch. Không có mạng thì vẫn quét nhưng ghi rõ
chưa đối chiếu. Mã độc đang có root vẫn còn cách khác để đánh lừa (sửa kết quả, chặn mạng), nên cách chắc nhất là **đừng cấp root cho app lạ**.

ClamAV nằm trong `/data/adb/root_guard/av/clamav` (khoảng 300 MB cùng kho mẫu), không tính vào dung lượng của app
trong Cài đặt › Ứng dụng.

## Đọc kết quả

* **NGUY HIỂM**: mã băm trùng mã độc đã biết, luật của Root Guard, hoặc ClamAV nhận ra.
* **CHÚ Ý (nghi vấn)**: luật cộng đồng thấy hành vi giống mã độc; app thật cũng có thể làm vậy. Xem lại nguồn cài app
  trước khi gỡ, đừng gỡ vội.

Nguồn dữ liệu: YARA (BSD), luật Yara-Rules (GPLv2), mã băm MalwareBazaar (abuse.ch), ClamAV (GPLv2, không UnRAR).
