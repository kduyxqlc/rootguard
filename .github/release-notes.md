Bản phát hành đầu tiên. Đã thử trên **Nubia Red Magic 5G (NX659J)**, Android 11, kernel 4.19.113, APatch 11307 / KernelPatch 0.14.0.

### Tệp
| Tệp | Cài bằng |
|---|---|
| `RootGuardK_0.7.3.kpm` | APatch › KPModule › Install (tự nạp mỗi lần khởi động) |
| `root_guard_v2.4.1.zip` | APatch › APModule |
| `clean_root_traces_v2.1.zip` | APatch › APModule (cần KPM NoMount) |

### Điểm chính
- **RootGuardK**: chặn giả danh UID app APatch, chặn ptrace/ghi bộ nhớ zygote và app APatch, khoá `kpm/`, `apd`, phân vùng boot/vbmeta/dtbo/recovery ngoài lúc bảo trì (`maint`/`seal`), chặn nạp module nhân lạ, **cổng root bằng PIN** cho Termux/adb shell (`su <PIN> [phút]`, `dong`).
- **Root Guard**: quét module trước khi cài, cách ly module mới, `rguard check`, bài thử `rguard test kpm | redteam | su`.

### Trước khi cài
- Biết cách vào **chế độ an toàn APatch** (bấm giảm âm lượng 3 lần lúc khởi động) để tắt KPM nếu máy treo.
- Bản module này **không kèm ảnh logo hãng**: tính năng logo khởi động hiện trạng thái cần tự dựng `splash_base.bmp` từ máy của bạn (xem README).
- Sau khi cài RootGuardK, nhớ gõ `maint` trong ô Control trước mỗi lần cập nhật APatch, cài KPM hoặc cập nhật Root Guard.

Kiểm tra tệp tải về bằng `SHA256SUMS.txt`. Các tệp do GitHub Actions dựng trực tiếp từ mã nguồn trong repo.
