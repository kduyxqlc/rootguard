# Cổng root có mật khẩu


> **Từ v2.31:** cài đặt cổng root (chế độ, PIN, mã TOTP, bảo vệ bộ nhớ) nằm trong **app Root Guard** (cửa sổ chặn
> chụp/quay, chống lừa bấm) hoặc lệnh `rguard sugate …`. WebUI của module chỉ còn là **trang cứu hộ**: xem trạng thái, đóng
> cổng, kiểm tra máy, mở app - không nhận PIN/mã. Các bước "WebUI › ⚙" bên dưới nay làm trong app › Cài đặt.

[← Về trang chính](../README.md)

Khi bật, Termux và `adb shell` **không có root** cho tới khi bạn mở cổng. Các app khác đã được cấp root trong SukiSU/APatch
không bị ảnh hưởng. Mọi thao tác nằm trong **WebUI**: SukiSU Nova › Module (APatch › APModule) › chạm vào thẻ Root Guard.

Muốn đổi cài đặt thì mở bảo trì trước. SukiSU Nova: app Root Guard › Cài đặt › RootGuardK › **Mở bảo trì**. APatch: KPModule › RootGuardK › **Điều khiển** › gõ `maint`. Làm xong gõ `seal`.
Từ RootGuardK 0.21, `maint` chỉ nhận lệnh từ app Root Guard (và trình quản lý root); đổi cài đặt bằng Termux thì gõ `maint het`.

> 🔒 **Khoá luôn app APatch** bằng tính năng khoá ứng dụng của máy (vân tay hoặc mật khẩu). App APatch lưu sẵn superkey,
> nên ai mở được nó là vượt được cổng PIN.

## Hai chế độ (chọn lúc cài module bằng phím âm lượng)

* **Đơn giản** (âm lượng +): mở cổng bằng PIN. Đủ để chống người cầm máy mở Termux gõ `su`.
* **Bảo mật cao** (âm lượng −): mở bằng PIN **+** mã 6 số từ app xác thực (TOTP). Mã đổi sau 30 giây và không dùng lại được, nên
  bị quay màn hình cũng vô dụng.

Đổi chế độ sau này: WebUI › ⚙ › **Chế độ**.

## Đặt PIN

WebUI › ⚙ › **Đặt PIN** (6–64 số) › nhập lại › Lưu. PIN lưu dạng PBKDF2-SHA256 có salt. Sai 5 lần bị khoá 5 phút, sai
10 lần bị khoá tới lần khởi động sau.

## Thêm app xác thực

1. Cài một **app xác thực TOTP** từ nguồn chính thức. Nên chọn app mã nguồn mở, tự chặn chụp màn hình, mã hoá kho bằng
   mật khẩu và có sao lưu.
2. Mở app lần đầu: đặt **mật khẩu kho** (khác PIN Root Guard) nếu app hỗ trợ, bật **sao lưu**.
3. Trong WebUI (đang mở bảo trì, **đừng chụp hay quay màn hình**): ⚙ › **Mã dùng một lần** › **Tạo khoá** ›
   **Mở app xác thực** › Lưu. Hoặc bấm **Sao chép**, rồi trong app chọn thêm mục › *Nhập thủ công* › dán vào ô Bí mật.
4. Quay lại WebUI, nhập mã 6 số app đang hiện › **Xác nhận**. Chế độ chỉ được bật khi mã khớp, nên dán sai khoá
   cũng không khoá bạn ở ngoài. Xong gõ `seal`.

## Mã 6 số do app Root Guard tạo (không cần app xác thực)

Từ app 0.8: Cài đặt › **Mã 6 số tự động** › **Quản lý khoá**:
* **Nạp khoá đang dùng** (cổng mở + `maint`): app lấy khoá qua `rguard sugate totp-app`, lưu mã hoá trong
  AndroidKeyStore (khoá riêng, chỉ vân tay mạnh mở được, tự huỷ khi thêm vân tay mới). Khoá không hiện lên màn hình,
  không ghi log; lệnh từ chối in ra terminal.
* **Tạo khoá mới** (cổng mở + `maint`): Root Guard tạo khoá, app lưu rồi tự xác nhận bằng mã đầu tiên.
* Mở cổng: chạm vân tay một lần, app điền PIN đã lưu và tự tạo mã. Hai lớp lúc này là **PIN + vân tay trên đúng máy
  này**. Bị từ chối một lần thì app thôi tự gửi (tránh tốn lượt sai) tới khi nạp lại khoá.
* **Hiện mã**: để gõ ở chỗ khác (ô Điều khiển của RootGuardK).
* **Sao lưu khoá** › tệp `RootGuard_backup_<ngày>.rgbak` (chọn nơi lưu, mặc định Download): PBKDF2-HMAC-SHA256
  310 000 vòng + AES-256-GCM, mật khẩu ≥ 8 ký tự. Mặc định **không** kèm PIN. Quên mật khẩu là mất. Đưa lên đám mây hay
  không là tuỳ bạn (một số app đám mây từ chối máy root). **Khôi phục** chỉ cần tệp + mật khẩu + vân tay.

Giới hạn: ai đã có root **và** mở được bảo trì thì vốn đọc được tệp `sugate` - lệnh `totp-app` không thêm quyền nào.
Khoá TOTP trong app dùng được 5 giây sau mỗi lần xác thực vân tay (để một lần chạm mở được cả PIN lẫn khoá); trong
khoảng đó chỉ mã chạy trong chính app mới dùng được.

## Mở cổng hằng ngày

WebUI › nhập **PIN** › *Tiếp* › sang app xác thực xem mã › mở lại thẻ Root Guard › nhập **mã 6 số**. KPM nhớ "PIN đúng" trong
2 phút, nên trang WebUI bị đóng giữa chừng cũng không sao. Cũng có thể gõ một lần trong ô Điều khiển:
`su <PIN> <mã> [phút]`. Đóng cổng: nút **Đóng cổng ngay**, hoặc gõ `dong`.

## App tự động hoá

Cổng PIN chỉ chặn Termux, `adb` và app Root Guard. App khác đã được bạn cấp root trong APatch/SukiSU thì vốn không bị hỏi PIN. Mục này (module 2.55)
dành cho **một** app bạn muốn để tự chạy lệnh root, ví dụ app tự động hoá của chính bạn. Mặc định không có app nào.

1. Cài app (bản release) và cấp root cho nó một lần trong trình quản lý root.
2. Mở bảo trì, rồi app Root Guard › Quản lý app › chọn app › **Cho tự động hoá**. Hoặc trong Terminal của app Root Guard: `rguard auto add <gói>`.
3. Thử: `rguard auto test dong` (đóng cổng root rồi thử app có gọi được root mà không cần PIN không). Thu hồi: nút **Thu hồi tự động hoá** hoặc `rguard auto off`, không cần mở bảo trì.

**Đăng ký làm gì:** nhớ tên gói, uid và chữ ký; thôi báo động khi đúng app đó dùng root, chỉ ghi nhật ký. Nó **không** cấp thêm quyền. Ghi boot và phân vùng,
tắt hay sửa Root Guard, sửa mốc, tắt SELinux vẫn bị RootGuardK chặn và vẫn báo; muốn làm thì chính bạn mở bảo trì. RootGuardK không chạy thì không đăng ký
được, và app đã đăng ký lại bị báo động như thường.

**Không nhận:** Termux và `adb` (ai cầm máy cũng gõ được), app đang nằm sau cổng PIN, app dùng chung uid, app hệ thống, trình quản lý root, bản **debug**
(máy tính cắm USB mượn được uid của nó qua `run-as` rồi gọi `su`, tức là đi vòng cổng PIN).

**App đó vẫn làm được gì:** root đọc, sửa, xoá được gần như mọi thứ trong `/data` và bộ nhớ trong (ảnh, tin nhắn, dữ liệu app không tự mã hoá), cài và gỡ app,
chụp và **chạm màn hình thay bạn**, tắt các mục thông báo của Root Guard. Ai chiếm được app đó cũng làm được như vậy, mà Root Guard không báo động riêng chuyện
nó dùng root. Nếu một mục canh gác bị tắt từ sau lúc đăng ký thì `rguard check` có báo.

**Thu hồi làm gì:** dừng app cùng mọi lệnh nó đẻ ra, tắt app, bỏ đăng ký. Root Guard không tự sửa danh sách cấp root, nên tắt nốt root của nó trong trình quản lý
root. Lệnh root đã tách hẳn ra chạy ngầm từ trước thì chỉ hết khi khởi động lại.

## Bảo vệ bộ nhớ app

**Luôn được bảo vệ, không cần bấm gì:** app Root Guard và app quản lý root đang dùng (APatch, KernelSU, SukiSU…; máy có hai trình root thì cả hai). Cần RootGuardK đang chạy:
KernelSU gốc và Magisk không nạp được KPM, SukiSU Nova thì nạp được nếu nhân có bật KPM.

App › Cài đặt › Cổng root và RootGuardK › **Bảo vệ bộ nhớ app** › chọn app xác thực, ví… (cần bảo trì, tối đa 16 app). Hoặc
lệnh: `rguard protect add <tên gói>`, `rguard protect del <tên gói>`, xem danh sách bằng `rguard protect`.

Hai loại app này được thêm vào danh sách ở lần bạn mở `maint` kế tiếp (lúc khởi động RootGuardK đã khoá tệp này nên không tự thêm được); đã thêm thì giữ mãi, kể cả khi chưa đặt cổng root, và không gỡ được.

**Vì sao cần:** khi app đang mở, những thứ quý nhất (mã OTP vừa tạo, mật khẩu bạn vừa nhập, khoá giải mã kho mã OTP)
nằm **dạng rõ** trong bộ nhớ. Một app hay module có root bình thường có thể đọc thẳng vùng nhớ đó mà không cần phá mã hoá.

**Chặn gì** (trong nhân, áp dụng cho mọi tiến trình khác, kể cả uid 0):
* mở `/proc/<pid>/mem` của app được bảo vệ (đọc/ghi bộ nhớ), kể cả qua `/proc/<pid>/task/…` (KPM 0.18),
* `ptrace` gắn vào app (kiểu trình gỡ lỗi, tiêm mã),
* `process_vm_readv` / `process_vm_writev` (đọc/ghi bộ nhớ trực tiếp giữa hai tiến trình).

Mỗi lần chặn được ghi vào `rguard kpm log` (dòng `MEM_BLOCKED`, kèm tiến trình nào đã thử) và tính vào cảnh báo
`rguard check`. Bộ nhớ của chính app APatch (nơi giữ superkey) luôn được bảo vệ, không cần bật.

**Không chặn được:**
* **Tệp dữ liệu** của app trên bộ nhớ trong (`/data/data/<gói>`): root vẫn đọc được. App xác thực mã hoá kho bằng mật khẩu
  thì vẫn an toàn; app khác thì tuỳ cách app đó lưu.
* **Module Zygisk / LSPosed** chạy *bên trong* app: chúng là một phần của app nên không bị chặn. Root Guard chỉ cảnh báo
  khi có module Zygisk/LSPosed mới.
* Đọc màn hình, Trợ năng, bàn phím: không đi qua bộ nhớ, nên dùng cảnh báo sớm để theo dõi.
* Máy không có KPM: không có lớp này.

## Tự kiểm chứng

* `rguard test sugate`: diễn tập tấn công vào cổng PIN + mã.
* `rguard test protect`: thử đọc trộm bộ nhớ các app được bảo vệ (mở app đó trước).

Quên PIN hay mất app xác thực: xem [Khi mất mã](lost-codes.md).
