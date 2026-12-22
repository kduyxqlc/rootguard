# Máy nào chạy được, và cách bạn giúp

[← Về trang chính](../README.md)

RootGuardK chạy trong nhân nên mỗi đời máy một khác. Dự án chỉ có một máy thật, vì vậy **kết quả thử của bạn quyết định máy nào được hỗ trợ**.

## Đã thử tới đâu

| Nhân | Máy ảo, nhân gốc Google¹ | Máy ảo, nhân thật của máy² | Máy thật |
|---|---|---|---|
| 4.14 | – | Redmi Note 10, realme 8 Pro | chưa có |
| 4.19 | đạt (Debian) | Red Magic 5G, Redmi Note 11, Poco F3 | **Red Magic 5G** (RootGuardK 0.20.1) |
| 5.4 | – | Red Magic 6 | chưa có |
| 5.10 | đạt | Red Magic 7, Redmi Note 13 Pro 5G / Poco X6 | chưa có |
| 5.15 | đạt | Red Magic 8 Pro, Redmi Note 12 4G, Redmi Note 13 4G, ROG Phone 7 | chưa có |
| 6.1 | đạt | Red Magic 9 Pro, Poco X6 Pro, ROG Phone 8 | chưa có |
| 6.6 | đạt | Red Magic 10 Pro, Redmi 13C | chưa có |
| 6.12 | đạt | – | chưa có |
| 4.9, 6.5, 6.7 – 6.11, 6.18… | – | – | chưa; từ 6.5 phần khoá tệp tự tắt |

¹ Chạy lại trên GitHub mỗi lần sửa RootGuardK. ² `boot.img` gốc của một bản ROM, chạy trong QEMU ở đây; bản ROM khác của cùng máy có thể khác.
Mỗi nhân khoảng 145 phép thử: tấn công, chịu tải, gỡ và nạp lại. Máy ảo **không** có driver, dịch vụ hay lớp bảo vệ của hãng (có driver phải bỏ qua mới khởi động được),
nên "đạt" ở đây chỉ có nghĩa là *đáng để thử*, chưa phải *an toàn để cài*.

**Chưa thử được trong máy ảo:** Redmi 12C, Redmi Note 10S (MediaTek đời cũ), Galaxy A05s, A14, A16, A34, A54, A55, vivo V2027: nhân đòi phần cứng thật nên không khởi động. Chưa biết RootGuardK có chạy không.

## Trước khi thử, hãy cân nhắc

* Máy phải mở khoá bootloader và chạy APatch ổn định sẵn. Có dữ liệu quan trọng thì **sao lưu trước**; máy dùng hằng ngày thì nên chờ người khác thử.
* Luôn **Load**, đừng Install. Load treo thì giữ nút nguồn khởi động lại là hết. Đọc sẵn [Lối thoát](rescue.md).
* Một số hãng có lớp bảo vệ nhân riêng, dễ không chạy hoặc tự khởi động lại:
  * **Samsung**: RKP, KDP, DEFEX. Bản thân APatch cũng chưa hỗ trợ chính thức các máy này.
  * **Huawei, Honor đời Kirin**: HKIP. **MediaTek đời mới**: MKP. **Một số máy Qualcomm cũ**: `MSM_KERNEL_PROTECT`.

## Giúp thế nào (khoảng 3 phút)

**Chưa dám nạp gì?** Bấm **Khám nhân** (app › Cài đặt › RootGuardK) rồi **Gửi kết quả**: app không nạp gì (đã nạp RootGuardK thì chạy thêm bài thử vô hại), mà đủ để chúng tôi biết máy bạn thiếu gì và
dựng thử trong máy ảo trước. Bản gửi có đời máy, chip, bản ROM, đời nhân; không có số máy, IMEI hay tên app.

1. App › Trang chủ › **RootGuardK mới** › Tải về, rồi làm theo các bước trên thẻ (thẻ tự chọn cách hợp với bản bạn đang chạy). **Đừng bấm Dỡ bỏ** trong APatch: nút đó xoá cả bản
   đã cài lẫn PIN cổng root.
2. Bấm **Thử RootGuardK**. Bài thử không ghi gì vào phân vùng.
3. Bấm **Gửi kết quả**. App soạn sẵn: đời máy, đời nhân, từng dòng đạt/trượt. Bạn đọc lại rồi mới gửi, không có gì gửi ngầm.

**Máy bị treo?** Kết quả đó còn quý hơn. Khởi động lại, mở app, bấm **Gửi thông tin máy**: nếu máy còn giữ nhật ký lần sập, app kèm đoạn lỗi của nhân
(đã lọc, chỉ còn tên hàm).

### Gửi nhân của máy (giúp nhiều nhất, không phải liều)

Có nhân gốc là dự án chạy thử được trong máy ảo trước, bạn chưa phải nạp gì. [Hướng dẫn có hình](../README.md#gui-nhan).

1. App › Cài đặt › RootGuardK › **Lấy nhân gốc** (hoặc `rguard kernel xuat`). App đọc boot, kiểm **đã vá APatch hay chưa**, gỡ phần vá, kiểm lại rồi lưu riêng phần nhân vào
   `Download/RootGuard_kernel`. Không gỡ sạch được thì app không xuất.
2. Bấm **Tạo bài hỗ trợ**: app soạn sẵn bài rồi mở GitHub. Không dùng app thì [tạo bài ở đây](https://github.com/kduyxqlc/rootguard/issues/new?template=ho-tro-may.yml).
3. **Đính kèm** tệp `RootGuard_kernel_….gz` vào bài, đọc lại, gửi. Mỗi máy một bài để dễ theo dõi. Có link ROM gốc đúng phiên bản thì dán link cũng được.

🔑 **Bài đăng là công khai. Đừng đăng `boot.img` tự lấy bằng cách khác khi máy đang dùng APatch**: superkey nằm trong đó dạng chữ thường, ai tải về cũng đọc được.

## Dành cho người rành

* `rguard kernel`: khám nhân (thiếu gì, móc nào không chạy). Tự dựng nhân: [cần bật mục nào](build.md#bạn-tự-dựng-nhân-non-gki-bật-những-mục-này).
* `rguard device`: thông tin máy, kết quả thử và lần khám gần nhất, đoạn sập nhân.
* `python3 -I tests/kvm/kcheck.py boot.img kptools`: soi trước một nhân (hàm nào bị nhúng, thiếu tên, lớp bảo vệ của hãng).
* `bash tests/kvm/ci.sh 6.1 RootGuardK.kpm`: chạy bộ thử trong máy ảo. `tests/kvm/btf.py` đo bố cục cấu trúc của nhân mới.
