# Máy nào chạy được, và cách bạn giúp

[← Về trang chính](../README.md)

RootGuardK chạy trong nhân nên mỗi đời máy một khác. Dự án chỉ có một máy thật, vì vậy **kết quả thử của bạn quyết định máy nào được hỗ trợ**.

## Đã thử trên máy thật

* **Red Magic 5G** (NX659J): Android 11, nhân 4.19, APatch 11307, RootGuardK 0.23.0. Đạt mọi bài thử.
* **Red Magic 5G** (NX659J): Android 11, nhân 4.19 có KPM, **SukiSU Nova 3.0.0**, RootGuardK 0.24.11, module 2.55.1. Đạt mọi bài thử. RootGuardK 0.24.12 và module 2.56 mới thử trong máy ảo.

## Đã đạt trong máy ảo

Số trong ngoặc là đời nhân. Dùng RootGuardK bản mới nhất; nhân 6.18 cần từ 0.23.0.

* **Red Magic:** Mars (4.9) · 3, 3S (4.14) · 5G, 5S, 5G Lite (4.19) · 6, 6 Pro, 6S Pro, 6R (5.4) · 7, 7 Pro, 7S Pro (5.10) · 8 Pro, 8S Pro (5.15) · 9 Pro, 9S Pro (6.1) ·
  10 Pro, 10S Pro, 10 Air, 11 Air (6.6) · 11 Pro, 11S Pro (6.12) · 12 Pro (6.18). Máy tính bảng: Nova (6.1), Astra (6.6), Astra 2 (6.12)
* **nubia, ZTE:** Neo 3, Neo 3 GT (5.15) · Neo 3 5G Z2464N (6.6) · Axon 10 Pro (4.14)
* **Redmi:** Note 7 (4.4) · Note 8, Note 10 (4.14) · Note 11, 10C (4.19) · 12 5G, Note 12 Turbo, Note 13 Pro 5G (5.10) · Note 12 4G, Note 13 4G (5.15) · 12, 13C (6.6) · K90 Max, K90 Pro Max, K100 Pro (6.12)
* **Poco:** X3 Pro (4.14) · F3, F4 (4.19) · F4 GT, F5, X6 (5.10) · X6 Pro (6.1)
* **Xiaomi:** Mi 9T, Mi 11 Lite (4.14) · Mi 10 Lite 5G (4.19)
* **OnePlus:** 7 Pro (4.14) · 8, Nord (4.19) · Ace 5 Racing (6.1) · Ace 5 Pro, Ace 5 Ultra, Ace 6, Turbo 6 (6.6) · 15, Ace 6 Ultra (6.12) · 16 (6.18)
* **realme:** 7 Pro, 8 Pro (4.14) · GT7 Pro (6.6) · GT8 Pro, Neo 8 (6.12)
* **Lenovo Legion:** Duel 2 (5.4) · Y70 (5.10). Máy tính bảng Y700: 2022 (4.19), 2023 (5.10), 2025 (6.1)
* **ROG Phone:** 3 (4.19) · 7 (5.15) · 8 (6.1)
* **Máy khác:** Vsmart Active 1 (4.4), Joy 3 (4.9) · Xperia 5 II (4.19) · itel S665L (5.4) · Pixel 6 (5.10)

Nhân gốc Google 5.10, 5.15, 6.1, 6.6, 6.12 được chạy lại trên GitHub mỗi lần sửa RootGuardK.

**"Đạt" nghĩa là gì?** Nhân lấy từ một bản ROM gốc của máy, chạy trong QEMU, qua khoảng 190 phép thử: tấn công, chịu tải, gỡ và nạp lại. Máy ảo **không** có driver, dịch vụ hay lớp bảo vệ của hãng
(có driver phải bỏ qua mới khởi động được), bản ROM khác của cùng máy cũng có thể khác. Vì vậy đạt ở đây là *đáng để thử*, chưa phải *an toàn để cài*.
Danh sách cũng không nói máy có mở khoá bootloader được hay không: phải mở được và chạy APatch hoặc SukiSU Nova (nhân có KPM) thì mới dùng được RootGuardK.

## Chưa thử được, và vì sao

Chưa thử được nghĩa là **chưa biết**, không phải là không chạy.

* **Nhân đòi phần cứng thật, không khởi động nổi trong máy ảo:** Redmi K40 Gaming, 12C, Note 10S (MediaTek đời cũ) · Galaxy A05s, A14, A16, A34, A54, A55 · vivo V2027. Phải có người thử trên máy thật.
* **Có ROM nhưng chưa tải được** (nơi chứa hết lượt tải): nubia Neo 5G, Neo 2. Sẽ thử lại.
* **Chưa lấy được nhân gốc:** nubia Neo 5 (Z2571N, chip Unisoc) và Neo 5 GT (Z2570N, chip MediaTek): hai ROM khác nhau, phải thử riêng · Redmi K70 Ultra, K90 Ultra, K100 Pro Max · ROG Phone 5, 6, 9 · Black Shark · HONOR WIN. Có link ROM gốc thì [gửi giúp](#gửi-nhân-của-máy-giúp-nhiều-nhất-không-phải-liều).
* **Hãng có lớp bảo vệ nhân riêng, dễ không chạy:** Samsung, Huawei, Honor đời Kirin (xem mục dưới).
* **Nhân 6.5, 6.7 – 6.11, 6.13 – 6.17:** chưa có máy nào để thử. RootGuardK tự tắt phần khoá tệp trên các nhân này.

## Trước khi thử, hãy cân nhắc

* Máy phải mở khoá bootloader và chạy APatch hoặc SukiSU Nova ổn định sẵn. Có dữ liệu quan trọng thì **sao lưu trước**; máy dùng hằng ngày thì nên chờ người khác thử.
* Luôn **Load**, đừng Install. Load treo thì giữ nút nguồn khởi động lại là hết. Đọc sẵn [Lối thoát](rescue.md).
* Một số hãng có lớp bảo vệ nhân riêng, dễ không chạy hoặc tự khởi động lại:
  * **Samsung**: RKP, KDP, DEFEX. Bản thân APatch cũng chưa hỗ trợ chính thức các máy này.
  * **Huawei, Honor đời Kirin**: HKIP. **MediaTek đời mới**: MKP. **Một số máy Qualcomm cũ**: `MSM_KERNEL_PROTECT`.

## Giúp thế nào (khoảng 3 phút)

**Chưa dám nạp gì?** Bấm **Khám nhân** (app › Cài đặt › RootGuardK) rồi **Gửi kết quả**: app không nạp gì (đã nạp RootGuardK thì chạy thêm bài thử vô hại), mà đủ để chúng tôi biết máy bạn thiếu gì và
dựng thử trong máy ảo trước. Bản gửi có đời máy, chip, bản ROM, đời nhân; không có số máy, IMEI hay tên app.

1. App › Trang chủ › **RootGuardK mới** › Tải về, rồi làm theo các bước trên thẻ (thẻ tự chọn cách hợp với bản bạn đang chạy). **Đừng bấm Dỡ bỏ** trong APatch hay **Gỡ cài đặt** trong SukiSU: nút đó xoá cả bản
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
