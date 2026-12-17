### Mới: Root Guard v2.9 – cảnh báo sớm (chỉ phát hiện)
- `rguard check` báo khi có app MỚI được bật Trợ năng / đọc thông báo / vẽ lên app khác, máy tính mới được phép gỡ lỗi USB,
  Gỡ lỗi USB đang bật, chứng chỉ CA lạ, module Zygisk mới, chữ ký Aegis hoặc app được bảo vệ bị đổi. Chạy `rguard baseline` sau khi cập nhật để ghi mốc.
- `rguard scan file.sh` quét một script trước khi chạy; quét module đánh dấu Zygisk, WebUI gọi lệnh root, chứng chỉ CA.
- `rguard test canhbao`: diễn tập cảnh báo sớm (chỉ đọc) – đạt 12/12 trên Red Magic 5G.

### Mới trong v0.11.1
- **Root Guard v2.8** thêm tính năng beta `rguard splash tao` (xem mục Beta bên dưới). KPM vẫn là 0.11.0, giống hệt bản v0.11.0.

### Từ v0.11.0
- **RootGuardK 0.11.0**: cổng root không còn móc vào `is_su_allow_uid` – khi đóng, Termux/adb shell được rút khỏi
  danh sách su của KernelPatch, mở thì trả lại. Hết dấu vân tay thời gian fstatat/statx (Duck "Native Root" 1.54 → 1.06).
- **Bảo vệ bộ nhớ app** (0.10.0): chặn ptrace, `/proc/<pid>/mem`, `process_vm_readv/writev` vào Aegis, app ngân hàng… kể cả từ root.
- **Root Guard v2.7.1 → v2.8**: WebUI chọn app cần bảo vệ, nút "Mở Aegis", `rguard test protect`; sửa lỗi nút ABC khi nhập PIN.
- Gỡ KPM thì Termux tự được trả quyền su.

### 🧪 Beta (tự chọn dùng)
- **Root Guard v2.8 – `rguard splash tao`**: logo khởi động hiện trạng thái, tự tạo nền từ ảnh splash gốc của chính máy
  (Red Magic 5G/5S), không cần PC. Chỉ chạy khi bạn gõ lệnh; bản gốc được lưu, trả lại bằng `rguard splash restore`.
  Mới thử trên bản sao phân vùng, chưa thử trên máy thật – rất mong bạn thử và báo kết quả qua Issue.
  Mọi phần khác của v2.8 giống v2.7.1 đã thử đạt trên máy.

Đã thử trên **Nubia Red Magic 5G (NX659J)**, Android 11, kernel 4.19.113, APatch 11307 / KernelPatch 0.14.0.

### Tệp
| Tệp | Cài bằng |
|---|---|
| `RootGuardK_*.kpm` | APatch › KPModule › **Load** để thử trước, ổn rồi mới **Install** (tự nạp mỗi lần khởi động) |
| `root_guard_*.zip` | APatch › APModule |
| `clean_root_traces_*.zip` | APatch › APModule (cần KPM NoMount) |

Thay đổi: xem lịch sử commit và các Issue đã đóng.

### Trước khi cài
- **Nạp thử bằng Load trước** (mất sau khi khởi động lại), chạy `rguard test kpm` và `rguard test su`, ổn rồi mới Install.
- Biết cách vào **chế độ an toàn APatch** (giữ nguồn tới khi màn hình sáng, **thả ra**, rồi mới bấm-thả giảm âm lượng nhiều lần – giữ cùng lúc với nguồn là vào fastboot; xem README › Lối thoát) để tắt KPM nếu máy treo.
- Gõ `maint` trong ô Control của RootGuardK trước khi cập nhật APatch, cài KPM hoặc cập nhật Root Guard.
- Module không kèm ảnh logo hãng: tính năng logo khởi động hiện trạng thái cần tự dựng `splash_base.bmp` (xem README).

Quên PIN / mất Aegis / mất dữ liệu: xem mục **Hỏi đáp khi mất mã** trong README – tự lấy lại được, không ai (kể cả tác giả) giữ mật khẩu của bạn.

Kiểm tra tệp tải về bằng `SHA256SUMS.txt`. Các tệp do GitHub Actions dựng trực tiếp từ mã nguồn trong repo.
