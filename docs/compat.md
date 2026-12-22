# Máy nào chạy được, và cách bạn giúp

[← Về trang chính](../README.md)

RootGuardK chạy trong nhân nên mỗi đời máy một khác. Dự án chỉ có một máy thật, vì vậy **kết quả thử của bạn quyết định máy nào được hỗ trợ**.

## Đã thử tới đâu

| Nhân | Android thường gặp | Máy ảo¹ | Máy thật |
|---|---|---|---|
| 4.19 | 10 – 12 | đạt | Red Magic 5G (NX659J), RootGuardK 0.19.0 |
| 5.10 | 12 – 13 | đạt | chưa có |
| 5.15 | 13 – 14 | đạt, kể cả nhân của Redmi Note 12 (tapas, MIUI 14) | chưa có |
| 6.1 | 14 | đạt | chưa có |
| 6.6 | 15 | đạt | chưa có |
| 6.12 | 16 | đạt | chưa có |
| 4.9, 4.14, 5.4 | 8 – 12 | chưa | chưa có |
| khác (6.5, 6.18…) | | chưa | phần khoá tệp tự tắt |

¹ Nhân gốc của Google (4.19: của Debian và của chính NX659J) chạy trong QEMU, khoảng 70 phép thử: tấn công, chịu tải, gỡ và nạp lại. Máy ảo **không** có
phần hãng sửa thêm, dịch vụ của hãng hay Android bên trên, nên "đạt" ở đây chỉ có nghĩa là *đáng để thử*, chưa phải *an toàn để cài*.

## Trước khi thử, hãy cân nhắc

* Máy phải mở khoá bootloader và chạy APatch ổn định sẵn. Có dữ liệu quan trọng thì **sao lưu trước**; máy dùng hằng ngày thì nên chờ người khác thử.
* Luôn **Load**, đừng Install. Load treo thì giữ nút nguồn khởi động lại là hết. Đọc sẵn [Lối thoát](rescue.md).
* Một số hãng có lớp bảo vệ nhân riêng, dễ không chạy hoặc tự khởi động lại:
  * **Samsung**: RKP, KDP, DEFEX. Bản thân APatch cũng chưa hỗ trợ chính thức các máy này.
  * **Huawei, Honor đời Kirin**: HKIP. **MediaTek đời mới**: MKP. **Một số máy Qualcomm cũ**: `MSM_KERNEL_PROTECT`.

## Giúp thế nào (khoảng 3 phút)

1. App › Trang chủ › **RootGuardK mới** › Tải về, rồi Load trong APatch.
2. Bấm **Thử RootGuardK**. Bài thử không ghi gì vào phân vùng.
3. Bấm **Gửi kết quả**. App soạn sẵn: đời máy, đời nhân, từng dòng đạt/trượt. Bạn đọc lại rồi mới gửi, không có gì gửi ngầm.

**Máy bị treo?** Kết quả đó còn quý hơn. Khởi động lại, mở app, bấm **Gửi thông tin máy**: nếu máy còn giữ nhật ký lần sập, app kèm đoạn lỗi của nhân
(đã lọc, chỉ còn tên hàm).

**Có firmware gốc?** Gửi *link* firmware chính thức, dự án chạy nhân đó trong máy ảo trước khi bạn thử tiếp. ⚠️ Đừng gửi `boot.img` đã vá APatch: bên trong
có thể chứa superkey của bạn.

## Dành cho người rành

* `rguard device`: thông tin máy, kết quả thử gần nhất, đoạn sập nhân.
* `python3 -I tests/kvm/kcheck.py boot.img kptools`: soi trước một nhân (hàm nào bị nhúng, thiếu tên, lớp bảo vệ của hãng).
* `bash tests/kvm/ci.sh 6.1 RootGuardK.kpm`: chạy bộ thử trong máy ảo. `tests/kvm/btf.py` đo bố cục cấu trúc của nhân mới.
