# Lối thoát khi máy không khởi động được

[← Về trang chính](../README.md)

> ⚠️ **Bạn tự chịu trách nhiệm với máy và dữ liệu của mình.** Root, KPM và module có thể làm máy treo khi khởi động
> (bootloop). Phần mềm phát hành theo GPL-3.0, **không kèm bảo hành**. Hãy sao lưu dữ liệu quan trọng (ảnh, danh bạ,
> app xác thực, tài khoản quan trọng đăng nhập lại được) **trước khi cài**.

1. Giữ **nút nguồn** tới khi màn hình sáng, rồi **thả ra**.
2. **Sau đó** mới **bấm rồi thả** nút **giảm âm lượng** nhiều lần liên tiếp (không giữ), cho tới khi qua logo đầu tiên.
   Máy sẽ vào chế độ an toàn của APatch: KPM và module không được nạp.
3. Vào máy, mở APatch › KPModule, gỡ RootGuardK hoặc module gây lỗi, rồi khởi động lại.

> ⚠️ **Đừng giữ giảm âm lượng cùng lúc với nút nguồn.** Trên nhiều máy, kể cả Red Magic, tổ hợp đó đưa máy vào
> **fastboot**. Lỡ vào fastboot thì không hỏng gì: giữ nguồn khoảng 10 giây (hoặc dùng phím âm lượng chọn *Start*
> rồi bấm nguồn) để khởi động lại, sau đó làm lại từ bước 1.

* Chế độ an toàn của **Android** (chữ "Safe mode" ở góc màn hình) là thứ khác: nó chỉ tắt app, không tắt module.
* Root Guard cũng **tự cất KPM** và tắt mọi module chưa duyệt sau 2 lần khởi động hỏng liên tiếp (lần đầu với RootGuardK vừa cập nhật:
  chỉ 1 lần), hoặc cất KPM khi APatch đổi phiên bản.
* Phòng trước: luôn **Load** (nạp thử) KPM trước khi Install. KPM nạp bằng Load sẽ mất khi khởi động lại.

## APatch báo lỗi khó hiểu

RootGuardK khoá các chỗ APatch cần ghi, nên khi chưa mở bảo trì APatch chỉ báo một con số. Bấm **Vì sao APatch báo lỗi?** trong app, hoặc `rguard kpm why`.

| Bạn thấy | Nghĩa là | Cách làm |
|---|---|---|
| Cài đặt KPM: **-5** | thư mục KPM đang khoá | `maint` rồi làm lại |
| Cài đặt KPM: -1, -2, -3, -4 | không đọc được tệp, hoặc không phải tệp KPM | tải lại tệp `.kpm` |
| Tải (Load) KPM: **-1** hoặc số âm khác | bản cũ còn chạy, hoặc KernelPatch khác 0.14.0 | gõ `nghi` rồi Tải lại; `rguard kpm why` |
| Công tắc KPM tự bật lại, KPM đã dỡ vẫn còn | thư mục KPM đang khoá | `maint` rồi làm lại |
| APatch cập nhật xong vẫn đòi cập nhật | `apd`, `busybox`, `kptools` đang khoá | `maint` rồi cập nhật lại |
| Vá, khôi phục boot, flash kernel, logo thất bại | phân vùng đang khoá | trong APatch: `maint`; bằng app khác: `maint het` |
| Không tắt, gỡ, cập nhật được module Root Guard | module tự bảo vệ | `maint` rồi làm lại |

`maint`, `seal`, `nghi` gõ ở APatch › KPModule › RootGuardK › **Điều khiển**, hoặc SukiSU Nova › KPM › RootGuardK › **Thực thi**. `maint` mở 15 phút cho riêng trình quản lý root và app Root Guard; `maint het` mở 5 phút cho mọi tiến trình root (Termux, app flash,
module có script khởi động). Xong gõ `seal`.

⚠️ **Dỡ bỏ** RootGuardK trong APatch xoá luôn bản đã cài **và tệp PIN cổng root**. Muốn thử bản mới thì gõ `nghi` *(RootGuardK 0.20.1)*: bản cũ nhường chỗ, khởi động lại là trở về.

## Có máy tính (PC)

Luôn thử chế độ an toàn ở trên trước. Dùng PC khi chế độ an toàn không cứu được, ví dụ boot bị hỏng hoặc KPM nằm sẵn
trong ảnh boot.

**Chuẩn bị từ trước** (khi máy còn chạy tốt):
1. Cài [Platform-tools](https://developer.android.com/tools/releases/platform-tools) (`adb`, `fastboot`) trên PC.
2. Sao lưu ảnh boot **đang chạy tốt** (đã vá APatch) rồi chép sang PC:
   `su -c 'dd if=/dev/block/by-name/boot of=/sdcard/boot_tot.img'`. Máy A/B thì thay `boot` bằng `boot_a` hoặc `boot_b`.
3. Giữ thêm **ảnh boot gốc** của đúng bản ROM đang dùng (lấy từ firmware của hãng).

**Khi máy treo:**
1. Tắt máy, giữ **Nguồn + Giảm âm lượng** để vào fastboot (lúc này thì đúng là cần fastboot). Cắm cáp vào PC.
2. Kiểm tra máy đã nhận: `fastboot devices`. Máy A/B thì xem slot đang dùng: `fastboot getvar current-slot`.
3. Chọn một trong ba cách, từ nhẹ đến nặng:
   * `fastboot boot boot_tot.img`: khởi động **tạm** từ ảnh tốt, không ghi gì vào máy. Vào được thì gỡ KPM/module gây
     lỗi rồi khởi động lại.
   * `fastboot flash boot boot_tot.img`: ghi lại ảnh boot đang chạy tốt.
   * `fastboot flash boot boot_goc.img`: trả boot gốc, **gỡ hẳn APatch**. Dữ liệu vẫn còn; vá lại APatch sau.
4. `fastboot reboot`.

> ⚠️ **Không** chạy `fastboot erase`, `fastboot format` hay `fastboot -w`: các lệnh này xoá dữ liệu. Không flash ảnh
> boot của máy hoặc bản ROM khác. Chỉ dùng EDL khi thật sự cần và có hướng dẫn đúng cho máy của bạn.

## Hết cách: nạp lại ROM

Khi cả chế độ an toàn lẫn fastboot đều không cứu được, cách cuối cùng là **nạp lại toàn bộ ROM gốc**. Việc này **thường
xoá sạch dữ liệu**, nên chỉ làm khi đã chấp nhận mất dữ liệu.

Mỗi hãng một cách, hãy tìm hướng dẫn **cho đúng mã máy của bạn**:
* **Qualcomm** (Red Magic, nhiều máy Xiaomi, OnePlus…): chế độ **EDL (9008)** với công cụ của hãng hoặc QFIL và đúng tệp
  firehose. Một số hãng khoá EDL, chỉ trung tâm bảo hành mới nạp được.
* **MediaTek**: **SP Flash Tool** với ROM scatter của hãng.
* **Samsung**: **Odin** với ROM chính hãng.
* **Xiaomi**: **Mi Flash** với ROM fastboot.
* **Pixel và nhiều máy khác**: ROM nạp bằng `fastboot` của hãng.

Lưu ý quan trọng:
* **Đừng khoá lại bootloader** khi máy còn ảnh boot đã vá hoặc ROM không chính hãng. Khoá lúc đó có thể làm máy **không
  khởi động được nữa**. Chỉ khoá lại sau khi đã nạp đúng ROM gốc, nếu bạn thật sự cần.
* Mở hay khoá bootloader đều **xoá sạch dữ liệu** trên hầu hết các máy.
* Không chắc chắn thì mang máy ra trung tâm bảo hành. Đừng dùng công cụ hay tệp không rõ nguồn gốc.

