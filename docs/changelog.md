# Lịch sử vá

[← Về trang chính](../README.md)

Mỗi bản phát hành kèm tệp dựng sẵn ở [Releases](https://github.com/kduyxqlc/rootguard/releases).

## RootGuardK (KPM)

* **0.24.12**: khoá `module.prop` của Root Guard (dòng mô tả và địa chỉ cập nhật) sau khi Root Guard ghi xong lúc khởi động. Nhật ký chặn ghi thêm uid của app đứng sau tiến trình, trước đây chỉ thấy uid 0.
* **0.24.11**: gõ `nghi` rồi mà không nạp bản mới thì gõ `thuc` là gác tiếp, hoặc 10 phút sau tự gác tiếp; lúc nghỉ, phần mô tả ghi rõ máy không được gác.
* **0.24.10**: gõ lệnh sai, sai PIN hay bị từ chối thì trả mã lỗi. Trước đây SukiSU báo "Thành công" cho mọi thứ gõ vào ô Thực thi. Mô tả ghi luôn các lệnh dùng được.
* **0.24.9**: giữ cờ tắt của mọi mô-đun: root lạ không tự gỡ `disable` hay dời thư mục mô-đun đi; chỉ app quản lý root, app Root Guard hoặc lúc `maint het` mới bật lại được. Tắt thì ai cũng tắt được như cũ. Nhân không dò được dòng dõi tiến trình thì bỏ qua phần này.
* **0.24.8**: **sửa lỗi treo máy**: Android chạy lại zygote giữa chừng (system_server sập, khởi động mềm) thì Zygisk phải gắn vào zygote mới; nó đã dừng zygote trước khi gắn mà RootGuardK từ chối nên màn hình đứng mãi. Nay tiến trình đã gắn từ lúc khởi động (và con nó) được gắn vào zygote **mới**, trước khi zygote đó mở app đầu tiên; root lạ, và zygote đang chạy, vẫn bị chặn. Tiến trình Zygisk đó cũng được bảo vệ để không ai mượn quyền.
* **0.24.7**: nhân SukiSU dựng sẵn **NoMount**: root lạ không thêm, sửa hay xoá được luật tráo tệp của nó; chỉ app quản lý, app Root Guard, script module lúc khởi động và lúc mở `maint het` mới đổi được. Trên APatch không đổi gì.
* **0.24.6**: nhân SukiSU có ADB Root: `adbd` chỉ lên root lúc cổng PIN đang mở, cổng đóng thì ngắt phiên adb root. Cấu hình SuSFS đặt trong app SukiSU tự áp dụng lúc khởi động (trừ lệnh tráo tệp).
* **0.24.5**: nhân SukiSU có SuSFS: root lạ không dùng được lệnh của SuSFS để giấu hay tráo tệp; chỉ app quản lý, app Root Guard và lúc mở `maint het` mới đổi được.
* **0.24.4**: vá thêm: root lạ hay script module không mượn được danh app quản lý SukiSU để cấp root hoặc xin miền `ksu`; root đổi uid thật thành uid khác mà giữ quyền root vẫn bị coi là root (cả trên APatch);
  app Root Guard tạo được thư mục cổng PIN khi mở bảo trì thường.
* **0.24.3**: sửa lỗi gặp trên **máy thật**: app SukiSU không cấp được root cho app nào khi RootGuardK đang chạy, vì `ksud` tạm mượn uid của app quản lý và bị coi là giả danh. Nay cho mượn nhưng không coi là app quản lý ở bất cứ
  chỗ nào; root lạ mượn danh để cấp root vẫn bị chặn (máy ảo 62/62).
* **0.24.2**: nạp tay từ app **SukiSU** thì khoá có hiệu lực ngay; bản trước phải chờ khởi động lại mới khoá tệp.
* **0.24.1**: vá các đường vòng chỉ có trên nhân **SukiSU**, đều thử tấn công trong máy ảo (50/50 bài): cửa điều khiển của SukiSU không còn ngỏ 90 giây sau khi máy lên và chặn cả tiến trình uid 0
  nằm ngoài miền su; **ghim uid app quản lý** (`mgr=` trong cổng root) để app khác chép APK của SukiSU không được nhận là app quản lý; khoá thêm `kmods`, `metamodule`, `ksu/profile`; chặn lệnh thô qua "tệp bọc"
  của SukiSU; script chạy từ trình cài module trong app quản lý không được coi là app quản lý. Trên APatch không đổi gì.
* **0.24.0**: chạy được cả trên nhân **SukiSU** (KernelSU có KPM), cùng một tệp với APatch. Cổng PIN chặn ở đúng hàm cấp root của SukiSU; root lạ không dùng được
  cửa điều khiển của SukiSU (nạp/gỡ KPM, thêm luật SELinux, tự khai là app quản lý) và không sửa được danh sách cho phép, `ksud`, thư mục `kpm`. Mới thử trong máy ảo
  (38/38 bài), **chưa chạy máy thật**; module và app Root Guard chưa hỗ trợ SukiSU. Trên APatch không đổi gì.
* **0.23.0**: chạy đủ trên **nhân 6.18** (Android 17: Red Magic 12 Pro, OnePlus 16). Bản cũ nạp lên nhân này thì khoá tệp tự tắt, cổng root không có tác dụng, chốt chặn lệnh su của KernelPatch đọc lệch thanh ghi.
  **Vá lỗi bộ nhớ:** từ nhân 6.14 hàm hỏi nhãn SELinux nhận tham số khác, gọi kiểu cũ là nhân ghi lố 8 byte vào ngăn xếp. Nhân từ 6.12 trở xuống không đổi gì. Thử lại trên hơn 40 máy, có toàn bộ Red Magic ([danh sách](compat.md)).
* **0.22.0**: **vá các đường vòng** mà tiến trình có root lách được khoá của bản trước, đều dựng lại được trong máy ảo rồi mới vá:
  đổi tên hoặc gắn đè **thư mục cha** của chỗ khoá; ghi qua **lớp phủ overlay**, qua thẻ tệp (`open_by_handle_at`), qua **io_uring** trên nhân 5.10 đời đầu; **mượn miền SELinux** của
  dịch vụ hãng; nhờ chính **lệnh su của KernelPatch** đổi sang uid APatch hoặc miền zygote/init, tự thêm mình vào danh sách su; sửa `packages.list` để app lạ được nhận là APatch; bắt nhân
  chạy hộ chương trình (`core_pattern`, `modprobe`…); xoá tệp hiệu chuẩn trong `persist`/`efs` đang gắn; gửi hàng loạt mã PIN cùng lúc; đọc **superkey** trong boot rồi tự ra lệnh `unlock`, `maint het`, nạp KPM khác hoặc gỡ RootGuardK
  (nay chỉ nhận lệnh từ chính app APatch, #3); ghi vòng vào boot qua ổ ảo trên nhân 5.4 dựng bằng LTO. Chống giả danh APatch thêm chốt thứ ba
  (`security_task_fix_setuid`): trên Red Magic 5G thật, chốt mới của 0.21.0 đặt được mà nhân không đi qua (chốt cũ `commit_creds` vẫn chặn), chưa rõ nguyên nhân nên nhân ghi thêm dấu để tìm.
  Ghi lại nạp kiểu gì, từ giây thứ mấy. **Nhân 4.4 và 4.9**: bản cũ không đọc được cấu hình cổng root
  (PIN không có tác dụng) và không chặn được đổi miền SELinux, vì hàm của nhân cũ xếp tham số khác; nay đạt đủ bộ thử. Tệp hiệu `/dev/.rgk_mtclose` để Root Guard tự **đóng** bảo trì (không mở được). `rguard test kpm` thêm bài 15 – 19.
* **0.21.0**: **mở bảo trì không còn là mở hết**. `maint` chỉ mở đúng phần cần cho cập nhật, và chỉ cho tiến trình do **app APatch** hoặc **app Root Guard** mở ra (nhân lần theo
  tiến trình cha); root khác, kể cả mã độc nằm chờ đúng lúc này, vẫn bị chặn và bị ghi tên. Script của module (dưới `apd`) cũng không sửa được KPM, boot, mốc. `maint het` = mở hết
  5 phút như trước. SELinux, cả ổ đĩa, lệnh thô xuống ổ thì `maint` nào cũng không mở. **Vá lỗ hổng:** nhân 5.10 nhúng `commit_creds` nên chốt chống giả danh APatch và mốc tự khoá
  sau khi máy lên không chạy, nay móc thêm `cap_task_fix_setuid`; nhân không PREEMPT thì lớp bảo vệ bộ nhớ im lặng tắt; root tự đổi sang miền `crash_dump` là đọc được bộ nhớ app
  được bảo vệ; root mở lại được đường ống lệnh của shell root APatch (`/proc/<pid>/fd`), gõ phím giả vào terminal (`TIOCSTI`). Không ai giả được uid app Root Guard; bộ nhớ app này
  luôn được bảo vệ, không tắt được. Nhân tự ghi móc nào thật sự được gọi, để `rguard kernel` tìm ra móc đặt được mà không chạy.
* **0.20.1**: lệnh điều khiển **`nghi`**: bản đang chạy nhường chỗ để Load thử bản mới mà không cần Dỡ bỏ (APatch xoá cả bản đã cài lẫn PIN khi Dỡ bỏ); khởi động lại là về
  bản cũ. Dỡ RootGuardK không còn gỡ nhầm móc của KPM khác đặt trên cùng hàm.
* **0.20.0**: **vá lỗ hổng lớn trên nhân 5.10 và 5.15** (Android 12 – 14): các khoá xoá, đổi tên, cắt tệp, gắn đè, ptrace, tự đổi miền có được móc nhưng
  không bao giờ chạy, vì trình biên dịch đã nhúng hàm `security_*`; nay móc thêm vào `selinux_*`, dò cả tên có đuôi LTO, đi theo bảng nhảy CFI. **Khoá mọi
  phân vùng phần cứng** trước tiến trình su (sóng/IMEI, `persist`, bootloader…), chặn lệnh SCSI/MMC thô và gắn phân vùng kiểu ghi được. **Khoá tệp chạy trên
  nhân 6.6 và 6.12** (bố cục đo từ BTF của nhân). Chặn ổ ảo device-mapper bằng hàm chung của nhân thay cho `dm_get_dev_t`. Đã thử trong máy ảo với nhân
  thật 4.14, 4.19, 5.4, 5.10, 5.15, 6.1, 6.6, 6.12, gồm 14 máy Red Magic, Redmi, Poco ([danh sách](compat.md)).
* **0.19.0**: khoá thêm **bộ quét virus gốc** (`av/base`, `av/base-cv`: đặt vào được một lần khi còn trống, sau đó chỉ đổi khi mở bảo trì);
  **chặn gắn đè** (`mount --bind`, `move_mount`) lên mọi chỗ đang khoá; khoá thêm phân vùng `abl`, `xbl`, **cả ổ đĩa** chứa phân vùng boot và ổ ảo
  device-mapper trỏ vào đó; khoá tệp cài đặt của app Root Guard và APatch trong `/data/app` trước tiến trình su. Vá: tên tệp dài hơn khoảng 110
  ký tự lách được mọi khoá thư mục; `approved/rg_test_*` để ngỏ theo tiền tố. **Nhân mới** (theo mã nguồn nhân, chưa chạy thử): nhân 6.0+ đọc
  nhầm tham số `inode_setattr`; nhân 6.5+ `struct file` đổi bố cục nên tắt phần khoá tệp thay vì đọc con trỏ rác, và báo rõ là chưa khoá; nhân
  5.17+ không nhận ra miền SELinux. Ngoài 4.19, chỉ chặn tiến trình su, shell và app nạp module nhân (trước đây có thể chặn nhầm dịch vụ cảm ứng, Wi-Fi của hãng).
* **0.18.0**: bảo vệ bộ nhớ app móc thêm `security_ptrace_access_check` (điểm chung của ptrace, `/proc/<pid>/mem`,
  `process_vm_*`) nên chặn cả đường vòng `/proc/<pid>/task/<tid>/mem`, đường tương đối và tiến trình 32-bit. Xoá tệp cấu
  hình cổng thì trạng thái trong nhân được đặt lại hết. Chưa nạp được móc này thì các lớp cũ vẫn chạy.
* **0.17.1**: trình duyệt trên **Android 8** không hiện địa chỉ thật của trang (thanh địa chỉ tự chiếm con trỏ), đã sửa; vá rò PIN: lệnh Control gõ nhầm (vd `su1234` thiếu dấu cách) không còn bị in lại vào dmesg/pstore; xoá bản
  sao lệnh khỏi bộ nhớ sau khi xử lý.
* **0.17.0**: in dòng neo nhật ký ở mức KERN_ERR để pstore (console-ramoops) giữ được cả phiên; trước đây máy có
  `printk 4 4 1 4` chỉ giữ neo đầu phiên nên chỉ đối chiếu được 1 dòng.
* **0.16.0**: lọc ký tự điều khiển trong sự kiện (chống chèn dòng neo giả vào pstore); luôn in neo nhật ký; app chưa nạp
  được cấu hình cổng thì nhận EAGAIN; đọc tệp cổng tới 1 KB.
* **0.15.0**: app Root Guard (uid trong dòng `app=`) gửi được PIN mở/đóng cổng; kết quả trả về bằng mã lỗi.
* **0.14.0**: neo nhật ký (#4): giữ đầu chuỗi băm của `guard.log` trong nhân, in ra dmesg để pstore giữ qua lần khởi
  động lại. Chặn gỡ cờ chỉ-ghi-thêm của `guard.log` và đổi tên/xoá thư mục Root Guard sau khi máy lên.
* **0.13.0**: sự kiện `SU_GRANT` khi uid mới vào danh sách su sau khi máy lên (bỏ qua lúc khởi động và uid của cổng
  root); có hạn mức in dmesg riêng để không bị làm cạn bằng sự kiện rác.
* **0.12.0**: Root Guard tự bảo vệ mốc so sánh. Sau khi máy lên, mốc, danh sách module đã duyệt, danh sách app có
  root và chế độ nghiêm ngặt chỉ ghi được khi mở bảo trì, nên tiến trình root khác không tự "tẩy trắng" được.
* **0.11.0**: cổng root không còn móc vào hàm kiểm tra su của KernelPatch. Khi cổng đóng, Termux và adb shell được rút
  khỏi danh sách su; khi mở thì được trả lại. Hết dấu vân tay thời gian (tỉ lệ thời gian 1,54 → 1,06).
* **0.10.0**: bảo vệ bộ nhớ app do người dùng chọn (app xác thực, ngân hàng…), chặn cả từ app có root.
* **0.9.x**: mở cổng bằng PIN + mã TOTP dùng một lần (chống quay màn hình), mở cổng hai bước, hiện thời gian còn khoá.

* **0.8.0**: PIN lưu bằng PBKDF2-SHA256 có salt (trước đây là `cksum`), khoá sau 5 và 10 lần sai.
* **0.7.3**: sửa lỗi cổng root mở sau khi khởi động lại (cấu hình chưa được nạp).

## Root Guard Tools

Đã gộp vào [app Root Guard](app.md) 0.25.0, không ra bản mới nữa.

* **0.5.0**: nút **Vì sao app này giật?** (trang Máy): dùng app 30 giây rồi xem bao nhiêu khung hình trễ, app nào ăn CPU, máy có nóng hay bị hãm xung không, và riêng Root Guard dùng bao nhiêu.
* **0.4.1**: **xem được log của app đã văng**: lọc theo app thay vì theo tiến trình đang chạy (trước đây app vừa văng là trang trống). Tạm dừng log rồi rời app, quay lại vẫn còn nguyên. Máy vừa ngủ dậy mà cổng đã hết giờ: phiên root khoá ngay, không loé nội dung. Trang Máy tính đúng bộ nhớ trên máy dùng trang nhớ 16 KB. Lần đầu bấm Hỏi trợ lý đỡ khựng.
* **0.4.0**: trợ lý biết thêm up ROM, treo logo, CH Play, thông báo trễ, mất sóng, quảng cáo tự hiện, app giả mạo, adb/fastboot, Termux: 105 lỗi, 45 hướng dẫn. Dạy và chấm bằng câu hỏi thật trên diễn đàn.
  Dưới câu trả lời có thêm mục gần giống để chọn; câu chưa biết thì bấm gửi cho tác giả.
* **0.3.0**: **Hỏi trợ lý** (trang Máy): gõ điều đang gặp bằng tiếng Việt, có dấu hay không, hoặc dán dòng lỗi; nhận ra lỗi trong kho 85 lỗi và 17 hướng dẫn rồi nêu nguyên nhân, cách sửa,
  mức chắc chắn. Mô hình nhỏ chạy trong máy, không mạng, không lưu câu hỏi, không tự viết câu trả lời. Trang Log có **Giải thích lỗi**; "Vì sao app này không chạy?" tra luôn lần văng gần nhất.
* **0.2.0**: trang Máy có nút **Vì sao app này không chạy?**: đối chiếu app đã cài (hoặc tệp APK trong tab Tệp) với máy: phiên bản Android, chip, phần cứng, thư viện, gói con,
  chữ ký, chỗ trống, dịch vụ Google, quyền, lần văng gần nhất; nêu lý do và cách sửa. Không giúp lách kiểm tra root.
* **0.1.0**: bản đầu của app thứ hai: nhiều phiên terminal, cổng đóng thì khoá phiên chứ không giết lệnh, giữ lệnh chạy khi rời app và báo khi xong, tab Tệp, log
  Android và log nhân trực tiếp, xem app nào ngốn CPU/bộ nhớ, nối mạng đi đâu, giữ máy thức ([hướng dẫn](tools.md)).

## App Root Guard

* **0.31.0**: Quản lý app có nút **Cho tự động hoá** và **Thu hồi tự động hoá** cho một app đã có root (cần module 2.55). Hướng dẫn trong app ghi cho cả SukiSU Nova và APatch; cập nhật RootGuardK có các bước riêng cho SukiSU.
* **0.30.0**: trang **Mô-đun** (Kiểm tra › Quản lý mô-đun): cùng danh sách với SukiSU, nói rõ ai tắt, "Tin và bật lại" không cần mở bảo trì. Trên SukiSU có nút mở, đóng bảo trì ở thẻ RootGuardK.
* **0.29.4**: RootGuardK đang nghỉ thì Trang chủ nói rõ và chỉ cách gác tiếp, không báo "chưa nạp".
* **0.29.3**: SukiSU: nạp RootGuardK bằng tay lúc máy đang chạy thì app tưởng "chưa có KPM, chưa có cổng" và không hiện nút nhập PIN. Nay Trang chủ nhận ra app vừa mất root, hiện **Mở cổng**; mở xong thì trạng thái tự cập nhật.
* **0.29.2**: trên SukiSU, cổng đang đóng thì app không còn tưởng là có root (`su` của SukiSU bị từ chối vẫn chạy lệnh bằng uid của app và báo thành công).
* **0.29.1**: chạy được trên máy dùng **SukiSU** (thử nghiệm): đọc danh sách app được cấp root, trạng thái cổng PIN, không cho gỡ app SukiSU. Chữ hướng dẫn trong app vẫn viết theo APatch.
* **0.29.0**: **terminal mới**. Lõi Termux được dựng từ mã nguồn trong kho và vá 9 lỗi (chuỗi lạ làm văng app, làm đứng máy, chép chữ lạ vào shell). Đủ 12 giao diện của NewTerm trên iOS jailbreak, hàng phím kiểu iOS,
  7 kiểu phông đủ chữ tiếng Việt và cài phông từ tệp, chuông rung/bíp. Cuộn theo điểm ảnh, đang xem phía trên thì đứng yên; tìm chữ; chạm liên kết; chạm hai lần chọn từ; gõ tiếng Việt; giữ mũi tên thì lặp. Chặn chương trình tự ghi
  bộ nhớ tạm, hỏi trước khi dán nhiều dòng. [Bên trong terminal](terminal.md).
* **0.28.0**: bấm Cập nhật (và các nút chạy việc) không còn nhảy sang Terminal khi trạng thái đang được làm mới. Tiến trình nền: thẻ **App nào đang làm nặng máy?** ở đầu trang, tính trung bình nên không nhảy, nói thẳng tên app; thêm app dùng CPU nhiều nhất từ lúc bật máy.
* **0.27.1**: Tiến trình nền: chạm một dòng để xem chi tiết app (cài từ đâu, đã đọc gì của bạn trong 7 ngày, đang nối đi đâu, tên tiến trình giống tên hệ thống); báo app chiếm trọn một nhân CPU. Quản lý app: app quản lý root đang được bảo vệ hiện **Luôn được bảo vệ** thay cho nút tắt. Phân vùng, Thông tin máy: mở cổng xong hiện ngay **Đang đọc…** rồi ra bảng, không còn đứng ở thẻ cần quyền root.
* **0.27.0**: **Gói lệnh** cài nhiều gói một lượt ngay tại chỗ: đánh dấu hoặc Chọn tất cả, tiến độ hiện từng gói, không bị đưa sang Terminal. **Phân vùng** giải thích từng chấm màu: nạp sai thì máy ra sao, theo đúng trạng thái khoá của máy. **Nhật ký** (nút con bọ) có nút Sao chép.
* **0.26.0**: trang **Thông tin máy** mới: chip, từng cụm nhân, đồ hoạ, RAM, chip nhớ và độ mòn, màn hình, pin, camera, cảm biến, bootloader và vbmeta. Trang **Phân vùng** mới: tô màu theo mức nguy hiểm, sao lưu, nạp tệp.
  Trang Thông tin máy cũ đổi tên thành **Tiến trình nền**, mục Sửa lỗi thành **Tra lỗi**, cho đúng việc chúng làm. **Nút nổi** dừng ở mục đầu và mục cuối nên mỗi mục luôn ở một chỗ (Cài đặt › Nút nổi › Xoay vòng không điểm dừng để về kiểu cũ).
  Cần module 2.49.
* **0.25.0**: **gộp Root Guard Tools vào app này**, chỉ còn một app. Terminal nhiều phiên, tệp, nhật ký máy, thông tin máy, đo giật, kiểm tra app và APK, sửa lỗi mở từ **nút nổi**: chạm để mở bánh xe, hoặc giữ,
  vuốt vòng rồi thả ở mục cần mở; đổi bên, xếp thứ tự hoặc tắt trong Cài đặt. Thanh dưới còn Trang chủ, Kiểm tra, Cài đặt. Nút mang tên chức năng thay vì câu hỏi. Còn cài app Tools cũ thì Trang chủ nhắc chép
  tệp rồi gỡ. Đánh đổi về an toàn: terminal và nơi nhập PIN nay chung một app ([chi tiết](../THREAT_MODEL.md#một-app-quyền-internet-và-tường-lửa)).
* **0.24.0**: Cài đặt › **Mức giám sát** ghi rõ mỗi mức làm gì; **App tin tưởng** (trước là Danh sách bỏ qua thông báo).
* **0.23.0**: Trang chủ báo khi app Root Guard vẫn có root lúc cổng đóng, kèm nút **Đưa vào cổng**.
* **0.22.1**: có bản mới của Root Guard Tools thì báo ngay ở Trang chủ (trước đây chỉ thấy khi mở Cài đặt).
* **0.22.0**: Terminal của app được RootGuardK nhận ra khi mở bảo trì (`su` của APatch chen `apd` vào giữa nên trước đây bị coi như script của module). Đã cài Root Guard Tools thì thanh
  dưới bỏ **Terminal** và **Tệp** cho khỏi trùng; Terminal còn ở Cài đặt › Nâng cao › **Terminal bảo trì**.
* **0.21.0**: **bỏ trình duyệt trong app** (nơi giữ PIN không nên mở trang web lạ); dấu trang cũ xuất ra `Download/RootGuard`. Thẻ **Root Guard Tools**: cài, cập nhật,
  đưa vào cổng. Mở cổng giúp Tools, chọn được 1, 2, 4 giờ.
* **0.20.0**: dưới mỗi chức năng có dòng **"Cần: quyền root · mạng…"**, cổng đang đóng thì chạm vào là mở. **Terminal hiện cả việc bạn bấm ở trang khác**, kể cả việc vừa xong trước khi mở Terminal; cổng được
  mở ở nơi khác thì Terminal tự vào shell root. Máy không dùng cổng root (Magisk, KernelSU…) bật được tường lửa, trước đây công tắc luôn mờ.
  Cập nhật app thì **báo trước là app sẽ tự đóng rồi mở lại**, mở lại xong báo đã lên bản mấy (Android luôn đóng app khi thay APK của nó). **Khám nhân** kèm luôn bài thử
  tấn công và mọi chi tiết cần gửi; bài hỗ trợ không còn dán kết quả thử của bản RootGuardK cũ.
* **0.19.0**: **sửa lỗi văng khi mở cổng root** lần thứ hai mà chưa ghé tab Terminal (app tự gửi lệnh giết cho chính nó, nên máy không ghi lại vết lỗi nào). **Kiểm app** hiện kết quả
  ngay tại chỗ. **Terminal và trang app hiện cùng một việc**: quét virus, kiểm tra, diễn tập gõ trong Terminal thì trang có tiến độ, bấm ở trang thì Terminal cũng hiện; lệnh chỉ chạy
  một bản. Log ghi thêm lý do Android từng dừng app (Android 11+). Thẻ RootGuardK mới nhắc khởi động lại trước khi nạp KPM.
  Nút **Khám nhân**, **Lấy nhân gốc**, **Tạo bài hỗ trợ**; **Gửi thông tin máy** tự điền mã máy, chip, bản ROM, bản APatch và kết quả khám.
* **0.18.1**: **tự hỏi GitHub có bản mới khi bạn mở app** (tối đa mỗi giờ, không cần root, không chạy nền; tắt trong Nâng cao) và hiện thẻ ở Trang chủ. Trước đây chỉ biết khi bấm nút hoặc
  khi cổng root mở. Sửa hướng dẫn nạp RootGuardK: không bảo gỡ bản cũ nữa. Nút **Vì sao APatch báo lỗi?**
  Thông báo nhỏ dưới màn hình không còn xếp hàng khi bấm liên tục: cái mới thay cái cũ, trùng nội dung thì không hiện lại.
  Trình duyệt: đóng chế độ riêng tư thì dữ liệu **chắc chắn bị xoá ngay** (trước đây có lúc sót lại tới lần mở app sau).
* **0.18.0**: thẻ **RootGuardK mới** ở Trang chủ (chỉ tải về, bạn tự Load; nhắc khi đang chạy thử mà chưa lưu); nút **Gửi kết quả** sau bài thử RootGuardK, báo cáo
  tự điền kết quả và đoạn sập nhân đã lọc, bạn xem trước rồi mới gửi; lời nhắc theo đời nhân có thêm mức "mới đạt trong máy ảo".
* **0.17.1**: trình duyệt trên **Android 8** không hiện địa chỉ thật của trang (thanh địa chỉ tự chiếm con trỏ), đã sửa; máy có nhân chưa thử hiện lời nhắc và nút **Gửi thông tin máy** (xem trước, gửi qua GitHub hoặc Facebook); thẻ Quét virus ghi rõ khi bộ quét gốc đã được khoá trong nhân; thử thêm trên máy ảo Android 8.0, 8.1 và 17.
* **0.17.0**: trình duyệt bị Android đóng đột ngột (thiếu RAM, Google Play Services khởi động lại) thì lần mở sau **tự mở lại các thẻ**;
  chỉ tải thẻ đang xem, tự đóng trình duyệt thì quên, chế độ riêng tư không bao giờ ghi.
* **0.16.1**: thẻ quét virus ghi dung lượng ClamAV và nơi cất; Android 8-9 tải được tệp trong trình duyệt (nay hỏi quyền Bộ nhớ khi cần); trang chào không còn hiện `about:blank` trên thanh địa chỉ; WebView cũ không còn dính biểu tượng vào chữ.
* **0.16.0**: **trình duyệt mới**: chặn quảng cáo và trình theo dõi (công tắc chung + từng trang, đếm số đã chặn), **chế độ riêng tư**
  (công tắc; tiến trình và dữ liệu riêng, đóng là xoá), **tự quét tệp vừa tải**, cảnh báo tên miền giả. Giao diện làm lại: chạm ổ khoá
  mở bảng "Trang này" (JavaScript, cookie riêng từng trang), menu dạng bảng có công tắc, danh sách thẻ, tìm trong trang, cỡ chữ, bản máy tính.
* **0.15.1**: sửa lỗi đã gõ `maint` mà app vẫn báo cần bảo trì (không bật được bảo vệ bộ nhớ): quay lại app là hỏi lại trạng thái. Bảo vệ được chính app Root Guard trong Quản lý app. Gửi tệp log: nhắc khi log là của bản cũ, tên tệp theo giờ chạy.
* **0.15.0**: **việc chạy ngay tại trang**: bấm nút ở đâu, thẻ đó hiện %, đang làm gì, còn bao lâu và 3 dòng log; Xem chi tiết có lệnh thật + log đầy đủ; sang trang khác còn thanh nhỏ; xong thì kết quả kèm nút xử lý (gỡ, cách ly, khởi động lại, gửi log); cổng đóng thì mở bằng PIN rồi tự chạy tiếp. Lệnh cần gõ (đặt PIN, cài module, chạy script) vẫn ở Terminal. **Gửi tệp log** ngay cạnh Test toàn bộ (mở bảng chia sẻ: Messenger, Zalo, email…; nhắc gửi riêng); **Liên hệ tác giả qua Facebook** trong Giới thiệu, cho người chưa dùng GitHub.
* **0.14.0**: xếp lại giao diện: Trang chủ = thông tin, Kiểm tra = mọi việc quét (Máy, Virus, Module và script lạ), Cài đặt = chức năng, thêm **Nâng cao** (chờ duyệt mọi bản cập nhật module, cách mở cổng, đổi PIN, tạm cất RootGuardK, logo khởi động, diễn tập từng phần). Không nút nào có ở hai nơi (có bài thử canh). Lệnh đang chạy thì hỏi dừng/chờ/huỷ. Tab Tệp: không cắt mất nội dung khi sửa tệp lớn hay tệp không phải UTF-8, ghi qua tệp tạm, nén trùng tên không xoá tệp cũ. Trình duyệt: cookie chỉ gửi khi bạn chọn, nút quét virus sau khi tải, nhắc WebView cũ. PIN có dấu bị từ chối ngay.
* **0.13.0**: Quét virus: **chọn một hoặc nhiều app**, quét tệp/thư mục ngay trong tab Tệp, thử bộ quét, dừng quét, xem kết quả gần nhất. Cài đặt không lặp lại trạng thái và nút Mở/Đóng cổng root (chỉ ở Trang chủ); tab Kiểm tra bỏ các nút đã có ở Công cụ. Tên tệp có ký tự điều khiển ẩn không được đưa vào terminal.
* **0.12.1**: chữ trong app: quét virus cần root, không cần KPM.
* **0.12.0**: trình duyệt **chung một thẻ đa nhiệm** với app (vẫn tiến trình riêng, bật lại chống chụp/ghi màn hình), có thanh dưới của app để sang Terminal… rồi quay lại trang đang xem; Trang chủ chỉ để thông tin (trạng thái, cổng root, Thành phần, nhật ký), Công cụ chuyển lên đầu Cài đặt; bỏ thẻ Mạng và nút Nhật ký trùng; công tắc vân tay chỉ còn trong Cài đặt.
* **0.11.0**: Trang chủ gọn một màn hình: trạng thái máy thu gọn (2 cảnh báo + nút Báo cáo), cổng root, lưới **Công cụ** (Quản lý app, Tường lửa, Quét virus, Camera & mic, Soát tệp, Gói terminal); nút **con bọ** (nhật ký) và nút cập nhật ở góc trên; **Web** trên thanh dưới; thẻ thông tin (Thành phần, KPM, Mạng, Quản lý app) và Báo lỗi / chẩn đoán gộp vào Cài đặt, bỏ nút trùng. Terminal: **Chọn** chạm 2 lần = chọn tất cả, chạm lại = bỏ chọn; phím mũi tên kéo vùng chọn; nút **Sao chép** (chép vùng chọn, không chọn thì chép cả màn hình).
* **0.10.0**: bố cục kiểu APatch: thanh dưới Trang chủ · Terminal · Kiểm tra · Tệp · **Cài đặt**; nút **cập nhật ở góc trên phải** (đỏ khi có bản mới, bấm là cài); Nhật ký thành thẻ 3 dòng trên Trang chủ (Xem tất cả) và nút trong Cài đặt.
* **0.9.11**: trình duyệt có thẻ đa nhiệm riêng tên "Trình duyệt Root Guard" (màu xanh) và cho xem trước; màn PIN/khoá vẫn bị che.
* **0.9.10**: nút "Soát tệp trước khi cài" đổi thành "Soát tệp" (chữ cuối bị xuống dòng).
* **0.9.9**: Quét virus thêm mục ClamAV (tải, cập nhật, xoá); trình duyệt tự rời màn đa nhiệm khi đóng.
* **0.9.8**: nút Quét virus thành danh sách: Download, bật/tắt tự quét app mới.
* **0.9.7**: tab Kiểm tra › **Quét virus (thử nghiệm)**; Cài đặt › Mức giám sát › **Danh sách bỏ qua thông báo**.
* **0.9.6**: Cài đặt › **Mức giám sát** (Thoải mái / Cân bằng / Nghiêm ngặt). Đổi tên cho khỏi hiểu nhầm là diệt virus: tab
  **Kiểm tra**, "Kiểm tra cấu hình máy", "Soát tệp trước khi cài", "Quản lý app". Trình duyệt: trang chủ Google (đổi
  DuckDuckGo/Bing trong Menu › Trang chủ & tìm kiếm), chạm thanh địa chỉ là chọn hết chữ, trang giới thiệu chuyển vào Menu.
* **0.9.5**: trình duyệt tìm kiếm mặc định bằng Google (đổi DuckDuckGo trong menu), vào mọi trang và tải module từ bất kỳ đâu (vẫn Quét trước khi cài); có **trang chào** cục bộ (dùng để làm gì, vì sao lược bớt, lối tắt GitHub/Releases/Tài liệu/Báo lỗi); hộp thoại toàn app tối, bo góc, nút đỏ (thay hộp xám mặc định).
* **0.9.4**: chống lừa bấm khi nhập PIN (bỏ chạm khi bị lớp phủ che, cảnh báo app Trợ năng, Android 12+ ẩn lớp phủ); mở cổng xong tự bật báo app dùng root.
* **0.9.3**: tab Quét › **Camera & micro**: chọn chế độ báo (Mỗi lần / Lần đầu / Tắt), thu hồi, duyệt app.
* **0.9.2**: nút Cài module (tab Tệp, trình duyệt) dùng `rguard modinstall` (chống tráo tệp sau khi quét).
* **0.9.1**: nút **Cập nhật phương thức bảo mật** ở tab Quét (chạy `rguard rules update`) kèm dòng cho biết đang dùng
  bản luật nào.
* **0.9.0**: giao diện mới + trang **Cài đặt** (bật/tắt quét thụ động); tab **Quét**; **quản lý app** (buộc dừng, gỡ, cách ly,
  xoá dữ liệu, quyền, theo dõi); chọn app bảo vệ theo tên + biểu tượng; Tệp kiểu `ls -l`, dung lượng thư mục tính dần;
  **trình duyệt** trong tiến trình riêng `:web` (app có quyền **Internet** từ bản này, chỉ cho trình duyệt; tiến trình chính
  tắt WebView); **tường lửa theo app**; terminal: lướt chậm lại, thanh cuộn, bôi đen, phím to có vạch, xoá màn, lời chào,
  chữ từ trên xuống; công tắc mờ kèm gợi ý; thẻ **Thành phần** (thiếu phần nào tắt gì); tự kiểm app trong log; **Gói thêm**.
* **0.8.0**: tab **Tệp** (duyệt thường/root, sao chép/cắt/đổi tên/xoá, phân quyền, thuộc tính + SHA-256, nén/giải nén zip/tar.gz,
  sửa văn bản, quét/cài module/chạy an toàn bằng Root Guard, đưa đường dẫn vào terminal, nhận tệp chia sẻ); **mã 6 số tự động**
  sau vân tay (không cần app xác thực), tạo/nạp khoá, **sao lưu mã hoá** `.rgbak` (mật khẩu, PBKDF2 + AES-GCM, mặc định không có PIN).

* **0.7.0**: chặn chụp/quay màn hình (FLAG_SECURE); mở cổng bằng vân tay (tuỳ chọn, PIN mã hoá trong Keystore, huỷ khi thêm vân tay mới);
  đổi ngôn ngữ không ngắt terminal; lệnh chờ shell sẵn sàng (bấm lần đầu chạy ngay); nút Kiểm tra/Cài cập nhật; bỏ chữ Aegis.

* **0.6.0** (beta): tiếng Anh. Chọn ở nút 🌐 trên Trang chủ: Tiếng Việt / English / Theo máy (mặc định: máy đặt tiếng
  Việt thì tiếng Việt, còn lại tiếng Anh). Đổi trong app thì rguard đổi theo (nếu cổng đang mở); gõ `rguard lang` thì
  app theo. Đọc kết quả `rguard check` của cả hai ngôn ngữ. Hàng lệnh nhanh của terminal cao 44dp.
* **0.5.0** (beta): một bản cho mọi người (bỏ `_test.apk`). Thẻ **Báo lỗi / chẩn đoán** cuối Trang chủ: Test toàn bộ,
  Sao chép log, **Báo lỗi trên GitHub** (xem trước nội dung công khai đã lọc, mở trình duyệt; app vẫn không có quyền
  Internet). Ghi thời gian khởi động và lần văng gần nhất của app vào báo lỗi.
* **0.4.1** (beta): sửa giao diện (bàn phím PIN đều hàng, nút đủ 44dp, không gửi PIN hai lần, dán không lỗi khi bộ nhớ
  tạm trống, đổi tab thì đóng màn PIN, nút Đóng cổng chỉ hiện khi cổng mở). Thêm kiểm thử ảnh chụp giao diện (Robolectric).
* **0.4.0** (beta): bản test riêng (`_test.apk`: Test toàn bộ + Sao chép log). Kèm bộ công cụ dựng từ mã nguồn (bash, nano, less, curl, jq, git, vim, htop, busybox), không cần
  Termux. Shell root do `rguard term` dựng (thư mục của root), không dùng gì trong thư mục app. Mạng (curl/git) chỉ dùng
  được trong shell root, vì app không xin quyền Internet.
* **0.3.0** (beta): màn mở cổng giống WebUI (bàn phím số riêng, ABC để gõ chữ, nhập theo bước, 5/15/30/60 phút);
  hàng phím terminal: Dừng (Ctrl+C), CTRL, TAB, mũi tên, Dán, Enter. Shell root trong terminal tự đóng khi cổng đóng;
  trạng thái cổng ở Trang chủ tính theo thời gian thực; không mở lại terminal sau khi thoát app.
* **0.2.0** (beta): giao diện mới theo logo, thanh điều hướng dưới (Trang chủ, Terminal, Module, Nhật ký), mở cổng
  bằng PIN trong app, terminal có hàng lệnh nhanh và phím phụ 2 dòng, dấu nhắc sát hàng phím.
* **0.1.0** (beta): trạng thái, thông báo, duyệt module, terminal thay Termux; root chỉ qua cổng root. Xem [app](app.md).

## Root Guard (module)

* **2.56.0**: cảnh báo bị chặn nói rõ **app nào** đứng sau (RootGuardK 0.24.12). Không còn báo nhầm "ghi phân vùng boot" do chính bài thử của Root Guard. Máy SukiSU hiện đúng tên SukiSU thay cho APatch. `rguard auto test dong` đóng cổng root rồi thử; thử lúc cổng đang mở thì nói rõ là chưa chứng minh được. `test redteam` thêm mục 13 (địa chỉ cập nhật). Với RootGuardK 0.24.12, `rguard update on|off` chỉ chạy trong app Root Guard hoặc lúc mở `maint het`.
* **2.55.1**: **SukiSU Nova**: app quản lý `com.sukisu.nova` được tin khi báo app dùng root và không cho gỡ, tắt từ `rguard app` (trước chỉ nhận tên SukiSU-Ultra); báo cáo máy ghi đúng SukiSU-Nova.
* **2.55.0**: **app tự động hoá** (`rguard auto`, mặc định không có app nào): đăng ký một app đã có root, Root Guard nhớ uid và chữ ký, thôi báo động khi đúng app đó dùng root. Ghi boot, phân vùng, tắt Root Guard vẫn bị chặn như mọi root khác. `rguard auto off` thu hồi ngay, không cần mở bảo trì.
* **2.54.0**: lệnh `rguard module`: cùng danh sách với SukiSU / APatch, ghi rõ ai tắt và vì sao, bật, tắt, gỡ qua công cụ của trình quản lý root. Trên SukiSU, câu trả lời của RootGuardK hiện thành thông báo (SukiSU chỉ ghi "Thành công"); `rguard maint on|het|off` mở, đóng bảo trì ngay trong app.
* **2.53.11**: RootGuardK đang nghỉ thì nói rõ là đang nghỉ và cách đánh thức, không báo "chưa nạp"; hướng dẫn cập nhật KPM viết riêng cho SukiSU.
* **2.53.10**: nhân có Rescue ghi bộ đếm vào cuối phân vùng boot mỗi lần khởi động: không còn báo "phân vùng bị thay đổi" vì chuyện đó. Thông báo gọn hơn, bỏ dòng trống và mã băm dài, gọi đúng tên SukiSU hoặc APatch.
* **2.53.9**: mô-đun bị Root Guard tắt mà **bạn bật lại trong SukiSU/APatch thì coi như đã duyệt** từ lần khởi động sau (cần RootGuardK 0.24.9 để không ai giả được). Mô-đun có dấu chấm trong tên cũng hiện trong `rguard status`.
* **2.53.8**: bản duyệt kiểu cũ của Zygisk Next chuyển sang kiểu mới ngay cả khi `module.prop` đang bị nó ghi khác đi; đang bị tắt nhầm thì bật lại trong chính lần khởi động đó.
* **2.53.7**: mô-đun đã trở về đúng bản bạn duyệt thì tự bỏ cách ly, `rguard status` không còn báo cũ.
* **2.53.6**: **sửa lỗi tắt nhầm Zygisk Next**: nó tự ghi lại `module.prop` lúc tắt máy nên có lần khởi động Root Guard tưởng mô-đun bị sửa rồi cách ly. Dấu vân tay nay tách phần mã khỏi `module.prop`; mã không đổi thì không tắt. Bản duyệt cũ tự chuyển.
* **2.53.5**: SukiSU: bấm "Khởi động mềm" khi RootGuardK đang chạy thì đổi thành khởi động lại thật, khỏi lên thiếu module hoặc đứng máy.
* **2.53.4**: gửi cho app cách mở cổng (PIN, mã 6 số) cả khi KPM chưa nạp, để app hỏi đúng thứ cần nhập. Trang cứu hộ: không còn đứng ở "…", app quản lý root không trả lời thì báo sau 12 giây và chỉ cách khác.
* **2.53.3**: chuyển từ APatch sang SukiSU thì **cổng PIN đi theo** (trước đó mất cổng, app được cấp là có root mọi lúc); `rguard test su`, `test kpm` cho kết quả đúng trên SukiSU; nhận ra RootGuardK do app SukiSU lưu; hai bản RootGuardK cùng lúc thì cất cả hai.
* **2.53.2**: trên SukiSU, ghim uid app quản lý khi đặt cổng root hoặc `rguard app link`; cất liên kết `metamodule` trỏ ra ngoài thư mục module; app được cấp root mang tên toàn ký tự lạ vẫn hiện trong danh sách.
* **2.53.1**: thêm `rguard su-list`; terminal root trên SukiSU dùng đúng thư mục công cụ của SukiSU.
* **2.53.0**: nhận ra máy chạy **SukiSU** (thử nghiệm, chưa chạy máy thật): đọc danh sách app được cấp root, đặt cổng PIN, cất/trả RootGuardK, cài module qua `ksud`. Máy dùng APatch không đổi.
* **2.52.1**: Terminal root hiểu `sudo`, `pkg`, `apt`: lệnh chép từ hướng dẫn Termux dán vào chạy được (gói lấy từ kho của Root Guard).
* **2.52.0**: hai lần đưa trạng thái sang app chồng nhau không còn xoá mất của nhau. `rguard cpu`: app nào đang làm nặng máy, app nào dùng CPU nhiều nhất từ lúc bật máy. Test toàn bộ ghi kèm.
* **2.51.1**: Test toàn bộ: hết báo nhầm “máy không giữ nhật ký nhân”; giải thích lý do khởi động lại bằng chữ dễ hiểu.
* **2.51.0**: app quản lý root đang dùng (APatch, KernelSU, SukiSU…) luôn được bảo vệ bộ nhớ, có hai trình root thì cả hai. Tự thêm ở lần mở `maint` kế tiếp. Liệt kê phân vùng nhanh hơn trên máy A/B. `rguard check` nhanh hơn vài giây trên máy nhiều tiến trình; bị kẹt quá 5 phút thì tự dừng và ghi lại lệnh nào kẹt (trước đây treo mãi, việc khác bị báo đang bận).
* **2.50.1**: **Test toàn bộ** ghi thêm vì sao dịch vụ âm thanh văng, các đầu ra âm thanh đang mở, lý do máy khởi động lại (máy tự báo + dấu sập của nhân), và chạy thử từng gói lệnh đã cài.
* **2.50.0**: `rguard pkg install` nhiều gói: một gói lỗi không làm dừng các gói sau. Kho gói thêm 17 gói (ssh, rsync, 7zip, strace, tcpdump…, xem [danh sách](packages.md)). **Test toàn bộ** ghi thêm vì sao `audioserver` văng (thư viện nào, hiệu ứng và module âm thanh nào đang chen vào); hết dòng `.drill: Permission denied` thừa.
* **2.49.0**: lệnh mới **`rguard part`**: xem mọi phân vùng (cỡ, công dụng, mức nguy hiểm), sao lưu, xuất, nạp tệp. Cho biết bootloader khoá hay mở, cờ vbmeta, vbmeta ký bằng khoá thử công khai hay không, và
  kết luận máy này nạp tệp tuỳ biến thì ra sao dựa trên bằng chứng (vd báo khoá mà vẫn chạy boot APatch). Nạp tệp: kiểm kiểu tệp và chữ ký, tự sao lưu, đọc lại so từng byte; phân vùng mức đỏ chỉ nhận bản
  sao của chính máy. Chưa thử ghi trên máy thật.
* **2.48.1**: sửa theo log đầu tiên của bản gộp trên máy thật. "Test toàn bộ" bỏ qua `test sugate` (bài này phải gõ mã và PIN) thay vì tự mở app xác thực rồi báo hỏng. Lần chặn do **Khám nhân** được ghi là diễn tập, không còn bị kể là "tiến trình lạ". App Root Guard đúng chữ ký chính thức không bị báo như app lạ khi vừa được cấp root.
* **2.48.0**: đi cùng app gộp. `rguard update` không còn cài hay cập nhật Root Guard Tools. **Dọn danh sách cổng root**: uid của app đã gỡ được bỏ ra khi mở bảo trì (`rguard sugate clean`), vì Android có thể cấp
  lại uid đó cho app khác; uid còn được APatch cấp root thì giữ. Gỡ Tools thì dọn môi trường shell root của nó, tệp trong thư mục nhà được chuyển sang `term/home/tu-tools`. `rguard check` báo lệnh chạy ngầm dưới quyền
  app Root Guard (sẽ có root khi bạn mở cổng). `rguard sugate add` báo khi cổng đã đủ 8 uid thay vì nói là đã thêm. Shell root của app báo mã thoát của lệnh vừa xong.
* **2.47.0**: **mức giám sát = lượng việc nền**. *Nhẹ* (mặc định, trước là Thoải mái): không nghe nhật ký, không soát định kỳ. *Cân bằng*: thêm báo app dùng root khi cổng mở, soát lúc tắt màn hình tối đa 12 giờ một lần. *Nghiêm ngặt*: thêm báo ngay camera/micro (phải nghe mọi dòng nhật ký, tốn CPU liên tục), soát 3 giờ. Canh lúc tắt màn hình không còn nghe nhật ký. Đồng bộ độ sáng lúc tắt máy/khởi động **tắt mặc định** vì cũng nghe nhật ký suốt ngày (bật lại: Nâng cao, hoặc `rguard bl on`). Lượt soát sau khởi động chờ lúc tắt màn hình (lâu nhất 10 phút). App đồng bộ không còn bắt hệ thống liệt kê mọi app mỗi lần. Lần đầu lên bản này: mức đang chọn được giữ, chưa chọn thì là Nhẹ.
* **2.46.0**: **đỡ giật máy**. Kiểm tra tự động chạy lúc bạn **tắt** màn hình (trước đây là 5 giây sau khi mở, trùng lúc bấm vào app). Mọi việc chạy nền, kể cả lượt soát sau khởi động, chỉ dùng nhân nhỏ và nhường ổ đĩa. Báo đúng khi app Root Guard chưa nằm trong cổng root (trước đây chỉ xem dòng `app=` nên bỏ sót).
* **2.45.1**: `rguard update install` gõ trong terminal của Tools không còn đứt giữa chừng: Tools được cài sau module và RootGuardK (thay APK là Android đóng terminal đó). Chỉ có Tools mới thì báo đúng "Đã cập nhật" thay vì "không có gì".
* **2.45.0**: **sửa lỗi mở `maint` rồi mà nút trong app vẫn báo khoá** (cập nhật module, đưa Tools vào cổng, ghi mốc…): `setsid` của Android 11 trở lên tự tách đôi rồi thoát, việc thành mồ côi nên
  RootGuardK không nhận ra app Root Guard. Báo khoá nói đúng lý do: chưa mở bảo trì, hay gõ sai chỗ. Hết báo nhầm "uid … không có trong danh sách của APatch" và "tiến trình lạ busybox" khi cập nhật bằng nút của APatch.
* **2.44.0**: `rguard sugate add <gói>` đưa một app root vào sau cổng PIN; `rguard update install tools`; môi trường shell root riêng cho Root Guard Tools. Hết
  báo động nhầm "tiến trình lạ busybox" khi chính Root Guard đang tự cập nhật.
* **2.43.0**: giám sát **camera/micro nhẹ hơn**: không còn đọc từng dòng nhật ký hệ thống bằng shell, không nhầm bàn phím là micro, không hỏi dồn dịch vụ âm thanh. Test toàn bộ ghi thêm **app bị đơ kẹt ở đâu**,
  lúc đó máy bận vì ai, và Root Guard đã dùng bao nhiêu CPU. **App luôn báo "chưa kết nối"** trên một số máy Android 8 – 10: máy mã hoá `/data`
  không cho chuyển thẳng tệp trạng thái sang thư mục app, hoặc thiếu lệnh `awk`; nay chép qua vùng cùng khoá mã và mượn busybox của trình root.
  **Khám nhân chạy một lần là đủ**: khám, thử tấn công, rồi ghi nạp kiểu gì, từ lúc nào, đang bảo trì không, có KPM nào khác, máy root bằng gì và phiên bản nào (APatch, KernelSU, Magisk và bản phái sinh), mã chẩn đoán của nhân. Không còn báo "mất tác dụng"
  khi chốt cũ vẫn chặn. Sau khi cập nhật app: tự mở lại app, thử tới 4 lần và kiểm app đã đứng vững. Tệp nhân đính kèm trên GitHub được bot phân tích ngay.
  Máy dùng **Magisk, KernelSU**: Khám nhân nói rõ RootGuardK chỉ dành cho APatch, **Lấy nhân gốc** dùng `magiskboot` có sẵn.
* **2.42.0**: hiểu `maint` nhiều lớp của RootGuardK 0.21: hỏi nhân xem chính lệnh đang chạy có được ghi không, gọi từ Termux thì nói rõ phải làm gì. Có kẻ thò tay vào vùng khoá lúc đang mở
  `maint` thì **báo ngay kèm tên**; đóng bảo trì xong tự soi lại máy một lần. Diễn tập chạy như tiến trình lạ nên đo đúng cả khi đang mở `maint`. Trong Terminal của app, lệnh lâu chạy
  thành một việc dùng chung với trang app; `rguard job xem` để xem việc đang chạy. Báo cáo văng chỉ đánh dấu lỗi thật sự liên quan. Không tắt được bảo vệ bộ nhớ của app Root Guard.
  Mới: **`rguard kernel`** (Khám nhân): nhân thiếu gì, mất lớp nào, người dựng nhân cần bật mục nào; chưa nạp RootGuardK cũng chạy được.
  **`rguard kernel xuat`** (Lấy nhân gốc): tách nhân từ boot để đính kèm bài hỗ trợ trên GitHub, tự kiểm và gỡ phần APatch đã vá vì superkey nằm trong đó.
* **2.41.1**: `rguard kpm why` giải thích lỗi của APatch khi RootGuardK đang khoá. **Sửa hướng dẫn sai** ở 2.40 và 2.41.0: "gỡ nạp bản đang chạy" trong APatch xoá luôn bản đã cài kèm PIN; nay chỉ
  cách `nghi` + Load, hoặc `maint` + Install tuỳ bản đang chạy, và để sẵn tệp bản cũ trong Download.
* **2.41.0**: **RootGuardK không bao giờ tự cài nữa**, kể cả máy đã thử: nút Cập nhật chỉ tải về Download và chỉ cách Load; có bản mới thì báo một lần. App hoặc terminal
  đang dùng thì tự hỏi GitHub tối đa 12 giờ một lần. Bạn tự Install bản mới mà khởi động đầu tiên hỏng thì tự cất ngay lần sau. `rguard test canhbao` luôn **gửi thông
  báo thật** và kiểm nó có hiện không. `rguard test kpm` thêm bài 14 (phân vùng phần cứng), giữ kết quả để gửi giúp. `rguard device` kèm kết quả và lần sập
  nhân gần nhất.
* **2.40.0** (cần RootGuardK 0.19 cho phần khoá): **nút Cập nhật không còn tự cài RootGuardK lên máy chưa thử**: chỉ tự cài khi bản đó đang chạy
  trên máy rồi (đã Load thử) hoặc đúng đời máy + đời nhân có trong `update/kpm-tested.txt`; nếu không thì để tệp ở Download và chỉ cách nạp thử.
  Tệp phát hành đổi tên `RootGuardK-x.y.z.kpm` để module cũ cũng không tự cài. Lần khởi động đầu với bản mới hỏng một lần là tự cất. Khởi động hỏng hai lần thì tắt mọi module chưa duyệt mà không soát. Logo trạng thái chỉ ghi trên Red Magic 5G/5S. **app có root không sửa được bộ quét virus nữa**: bộ gốc nằm trong chỗ nhân khoá, bản tải mỗi
  ngày chỉ cộng thêm luật; ClamAV chỉ nạp đích danh ba kho `.cvd` có chữ ký và đếm số mẫu đã nạp. Vá: "số" đọc từ tệp (`boot_count`, `bl_user`…)
  có lệnh giấu bên trong thì `mksh` chạy lệnh đó bằng root, hoặc làm chốt chặn khởi động dừng giữa chừng; module tên `rg_test_*` tự ghi "đã duyệt";
  lệnh tắt `rguard` và liên kết lạ trong `ap/bin`; lệnh hệ thống luôn đứng trước trong PATH; công cụ terminal root dựng lại sau mỗi lần khởi động.
  `rguard test kpm` thêm phép thử 10-13.
* **2.39.0**: trước mỗi lượt quét virus, **đối chiếu bộ quét và ClamAV với mã băm chính thức trên GitHub**; bị tráo hay cũ thì tải lại bản
  đúng, xoá tệp lạ trong kho mẫu ClamAV; tải lại không được thì dừng chứ không báo sạch. Không có mạng: vẫn quét, ghi rõ chưa đối chiếu.
* **2.38.3**: gửi dung lượng ClamAV cho app; Test toàn bộ không còn báo THIẾU bộ công cụ khi app vừa cập nhật mà chưa mở terminal (nay tự dựng lại trước khi kiểm).
* **2.38.2**: nút Khởi động lại sau cập nhật chờ app cài xong (tối đa 2 phút), không còn cắt ngang. Bỏ lần tự bật bảo vệ bộ
  nhớ lúc khởi động: RootGuardK khoá tệp đó từ đầu nên luôn bị từ chối và cộng nhầm vào số lần chặn; bảo vệ được bật ở lần mở `maint`.
* **2.38.1**: app Root Guard **tự được bảo vệ bộ nhớ**, không cần bấm, khi mở bảo trì. Không phụ thuộc cổng root; tự gỡ (`rguard protect del`) thì không thêm lại. Chữ ký app Root Guard không còn bị báo "MỚI so với mốc" (đã được so thẳng với bản chính thức).
* **2.38.0**: `rguard job <lệnh>`: chạy một lệnh rguard tách nền, báo từng bước cho app (`job stop` dừng, `job attach` nối lại); quét virus báo tên app đang quét, cập nhật báo từng bước, tải ClamAV báo số MB. `rguard update reboot`. Test toàn bộ đo đúng chi phí móc nhân (trước đây luôn ra 0.0 µs vì đo lúc CPU chưa chạy nhanh).
* **2.37.0**: rà soát toàn bộ. Quét: không bỏ sót tên có dấu cách, script giả đuôi ảnh/zip, script quá lớn; nhanh hơn nhiều nhờ lọc trước bằng một lượt grep (có tự kiểm). Vân tay module tính theo nội dung, bản duyệt cũ tự chuyển. `check` báo thêm: móc khởi động bị sửa, `updateJson` bị đổi, thư mục Root Guard bị gắn đè, mục giám sát đang tắt, chưa có mốc. Tệp pid cũ không còn làm dừng nhầm tiến trình khác. `sugate off` giữ danh sách bảo vệ bộ nhớ; `sugate setup` tự liên kết app. Rời mức Nghiêm ngặt tắt đủ phần của mức đó. Lệnh sai báo lỗi; xác nhận nhận cả `yes`/`run`. PIN chỉ nhận chữ không dấu, 64 ký tự dùng được.
* **v2.36.0**: quét virus chạy nền, cổng root đóng hay thoát terminal vẫn quét tới cùng, xong gửi thông báo (`rguard av last` xem lại, `av stop` dừng); quét nhiều app/tệp/thư mục một lần; app chia nhỏ (split APK) và gói `.xapk`/`.apks` được quét đủ các phần; `rguard av test` thử bộ quét; tệp quá 200 MB ClamAV bỏ qua thì báo rõ; sau khởi động lại không còn nhận nhầm tiến trình khác là của Root Guard.
* **v2.35.7**: lệnh `fm` và nút "Mở app" của WebUI vẫn chạy với app cũ (chưa có EntryActivity): thử lối mới rồi lùi về MainActivity.
* **v2.35.6**: quét virus với ClamAV hiện tiến độ "ClamAV 12/47" (trước đây im lặng nhiều phút trông như treo).
* **v2.35.5**: cập nhật có app + khởi động lại: báo trước "app sẽ tự đóng, máy tự khởi động lại sau khoảng 10 giây"; lệnh `fm` và WebUI mở app qua EntryActivity.
* **v2.35.4**: sửa lỗi lớn của `rguard av scan` trên máy (mksh coi `|` trong `${x#*|}` là toán tử): đường dẫn tệp bị sai nên **mọi lần quét trước đây không thật sự soát tệp** (YARA, mã băm lẫn ClamAV). Thử EICAR nay bắt được.
* **v2.35.3**: cập nhật cả app rồi chọn khởi động lại (y): máy không khởi động lại vì tiến trình cài bị đóng theo terminal; nay tách hẳn (setsid, bỏ qua SIGHUP).
* **v2.35.2**: ClamAV báo được kết quả với tệp trong bộ nhớ trong (so đường dẫn thật `/storage/emulated/0`); thư mục tạm riêng; lỗi của ClamAV hiện ra và ghi nhật ký.
* **v2.35.1**: terminal không còn báo "CÓ BẢN CẬP NHẬT" khi đã cài bản mới nhất (kết quả kiểm cũ).
* **v2.35.0**: ClamAV tuỳ chọn (`rguard av clamav install|update|remove`; clamscan tĩnh GPLv2 không UnRAR, tải từ release av-v*; kho mẫu tải thẳng từ máy chủ ClamAV, không phát hành lại); terminal: khung **CÓ BẢN CẬP NHẬT** nổi bật trong lời chào, `rguard update install` hỏi y/n trước khi cài và hỏi khởi động lại sau khi cài.
* **v2.34.1**: sửa báo nhầm mã độc (luật cộng đồng `android_meterpreter` quá lỏng, đã bỏ; luật cộng đồng chỉ còn mức nghi vấn); tiêu đề thông báo quét app mới bị thành "0"; chống chạy hai tiến trình tự quét; bài thử `rguard av`.
* **v2.34.0**: quét virus mở rộng: xem cả `.so` arm64 trong APK; quét Download (`rguard av scan files`); tự quét app mới cài theo sự kiện (`rguard av watch on|off`). ClamAV để sau.
* **v2.33.0** (CI 21/12: tải mã băm theo địa chỉ mới của abuse.ch): **quét virus (thử nghiệm)** `rguard av update|scan [user|all|<tệp>]`: bộ quét YARA aarch64 + luật (Root Guard
  + Yara-Rules Android) + danh sách mã băm APK độc (MalwareBazaar, khi có khoá abuse.ch) do CI `av.yml` dựng, phát hành
  `av-v*` (pre-release), cộng dồn mã băm hằng ngày; máy tải về, kiểm SHA256 rồi quét APK (mã băm + YARA trên classes.dex).
* **v2.32.0**: **mức giám sát** `rguard alerts level relaxed|balanced|strict` (camera/micro, báo dùng root khi cổng mở, mức
  thông báo, kiểm tra khi mở màn hình, nghiêm ngặt); `rguard alerts root allow <gói>`; mọi mức không báo trình quản lý root máy đang dùng (APatch/KernelSU/Magisk) dùng
  root; Cài đặt › Danh sách bỏ qua thông báo. Sửa: giám sát camera/micro chết khi khởi động (logd chưa sẵn sàng) - nay chờ máy lên và tự
  chạy lại. Trang cứu hộ: Kiểm tra máy chạy ngầm, không còn đơ.
* **v2.31.2**: Test toàn bộ kiểm thêm: giám sát camera/micro đang chạy, `rguard modinstall`, quyền cài app ngoài, WebUI không nhận PIN; `rguard update` luôn ghi trạng thái.
* **v2.31.1**: trang cứu hộ dùng phông thường (dấu tiếng Việt không lệch); lời chào terminal gọn lại ≤ 16 dòng.
* **v2.31.0**: WebUI thành **trang cứu hộ** tối giản (7 KB thay 35 KB): xem trạng thái, đóng cổng, kiểm tra máy, mở app,
  hướng dẫn khi mất app. Bỏ nhập PIN/TOTP và mọi cài đặt khỏi WebUI (không chặn được quay màn hình, mỗi nút gọi lệnh
  root) - các việc đó nằm trong app hoặc `rguard sugate …`; mất app thì mở cổng bằng KPM › Điều khiển `su <PIN>`.
* **v2.30.0**: `rguard gatewatch` (app gọi khi mở cổng): báo app nào dùng root trong lúc cổng mở. `check`: chữ ký
  app Root Guard so với bản chính thức; app MỚI được phép cài app khác. Luật quét thêm 9 dấu hiệu (giải mã rồi
  chạy, `sh -c "$(curl…)"`, tự cấp quyền nhạy cảm, đọc trộm bộ nhớ tạm/cookie…) - cũng phát hành qua `rules-v2`.
* **v2.29.0**: **giám sát camera/micro** - `rguard privacy`: danh sách app có quyền + lần dùng gần nhất, `revoke`,
  `allow` (không báo app đó), `mode now|change|off` (mặc định báo MỖI LẦN app bật camera/micro; chờ dòng log,
  không hỏi vòng). `rguard check` báo app MỚI được cấp camera/micro. Báo micro là thử nghiệm (`rguard privacy probe`).
* **v2.28.0**: vá bảo mật - `rguard modinstall <zip>`: chép module vào thư mục chỉ root đọc, quét và cài ĐÚNG bản
  chép (trước đây quét tệp ở bộ nhớ chung rồi chờ người dùng gõ đồng ý mới cài từ đó: app khác tráo được tệp trong
  lúc chờ). Module bị đánh giá NGUY HIỂM phải gõ đúng câu xác nhận mới cài.
* **v2.27.0**: `rguard rules [check|update]` - **phương thức bảo mật** tải từ release `rules-v*` (CI `rules.yml`,
  có chứng thực), kiểm SHA256 + dạng từng luật + regex dịch được bằng grep của máy; luật tải về chỉ **cộng thêm**
  vào luật gốc của module (sửa/xoá tệp tải về không làm yếu luật gốc). `check` báo bản luật đang dùng.
  `test sugate` bỏ qua (mã 0) khi không dùng chế độ Bảo mật cao; số đo móc nhân không còn ra số âm.
* **v2.26.0**: `rguard pkg` (kho gói từ release `pkgs-v*`, kiểm SHA256, chặn tar độc); `rguard fw` (tường lửa iptables
  theo app, nạp lại một lần lúc khởi động); `rguard app stop|uninstall|quarantine|perms|watch`; `rguard passive`; `check`
  xếp NGUY HIỂM xuống cuối, báo proxy HTTP; selftest có mục thành phần + `test fw`; bảo vệ app chung uid với Termux
  không báo LỌT nhầm; `protect add/del` cập nhật mốc chữ ký của app đó; lời chào terminal (`rguard term motd`).
* **v2.25.0**: `rguard sugate totp-app` (đưa khoá TOTP cho app, cần maint, không in ra màn hình); lệnh trong terminal
  `x`/`pack`/`sha`/`scan`/`fm`; bashrc của shell root viết lại mỗi phiên.
* **v2.24.0**: `rguard update` kiểm tra bản mới của module, RootGuardK và app trên GitHub; `rguard update install` tải,
  đối chiếu SHA256SUMS rồi cài (module/KPM cần `maint`, app cài đè, không tự khởi động lại); cập nhật giữ ảnh nền logo
  khởi động của bản đang cài; bỏ phụ thuộc vào một app xác thực cụ thể (mọi app TOTP đều dùng được; mục mốc đổi tên
  "Chữ ký app được bảo vệ"); `rguard app link` bảo vệ luôn bộ nhớ app Root Guard; `test chucnang` thêm bảo vệ bộ nhớ,
  link app, thông báo, kết nối cập nhật; `test protect` không còn báo lỗi khi chưa có app nào được bảo vệ.
* **v2.23.1** (app 0.6.4): sửa ngôn ngữ không đổi trong terminal (rguard tin biến RG_LANG thừa hưởng từ shell cũ); app và
  module đồng bộ ngôn ngữ theo bên đổi sau (langat); `rguard test chucnang -v` in chi tiết; app hiện ngay dòng lỗi của lần test
  gần nhất trên Trang chủ; sửa bài thử `kpm log` báo trượt nhầm.
* **v2.23.0** (app 0.6.3): `rguard test chucnang` kiểm từng chức năng cơ bản (chạy đầu tiên trong Test toàn bộ); log có
  mục màn hình: surfaceflinger chạy lại lúc nào, khung hình mất, tombstone mới nhất; đổi ngôn ngữ thì báo cáo viết lại
  theo ngôn ngữ mới, app đổi lúc chưa có root thì đẩy sang module khi mở cổng. README theo app.
* **v2.22.3**: kiểm nhật ký phiên trước chịu được lỗi bit của pstore (RAM không ECC lật vài bit qua lần khởi động lại: trên máy thử, dòng neo lệch đúng 1 bit làm báo nhầm "bị sửa/xoá"). Sửa/xoá thật làm lệch khoảng 128/256 bit nên vẫn bị bắt. Selftest in mức printk và số dòng neo pstore giữ được.
* **v2.22.2** (app 0.6.2): tắt bảo vệ bộ nhớ cho app cuối cùng báo nhầm "cần bảo trì" (đã xoá nhưng không nạp lại RootGuardK); tóm tắt selftest đếm cả [BẮT ĐƯỢC]/[CHẶN]/[LỌT]; selftest nhắc khi đang mở bảo trì; app không lặp tên gói.
* **v2.22.1** (app 0.6.1): Sửa lỗi của v2.22.0 trên máy thật: `grep 'a\|b'` không chạy trên toybox (diễn tập cảnh báo 6/16, bộ đếm selftest bằng 0, thông báo NGUY HIỂM) → dùng `grep -E`. Kiểm pstore nhận phiên trước mất vài dòng neo cuối (không còn báo nhầm "bị sửa/xoá"). redteam #11 đọc cờ thật bằng lsattr. `check` ghi chú số lần chặn do bài diễn tập. guard.log luôn tiếng Việt. APM xoá được uid của app đã gỡ (`protect del <uid>`), `check` cảnh báo uid mồ côi. App: mở cổng bằng PIN cả khi mất trạng thái (cài lại) rồi tự `app sync`; module tự `app sync` lúc khởi động; thẻ RootGuardK + bảo vệ bộ nhớ app; nút `app sync`; gõ `rguard` khi không root sẽ có hướng dẫn.
* **v2.22.0**: tiếng Anh cho `rguard`, thông báo, WebUI và màn cài đặt: `rguard lang vi|en|auto` (mặc định theo máy:
  `persist.sys.locale`/`ro.product.locale` bắt đầu bằng `vi` thì tiếng Việt, còn lại tiếng Anh). Luật quét có mô tả
  hai thứ tiếng. `guard.log` vẫn ghi tiếng Việt. Đổi ngôn ngữ không làm thông báo lại cảnh báo cũ.
* **v2.21.0**: `rguard selftest` thêm phần hiệu năng / ổn định (thời gian khởi động, văng/ANR 48 giờ, khung hình
  của app, chi phí móc nhân, tải/nhiệt/bộ nhớ), thời gian từng bài và phần tóm tắt cho báo lỗi. Ghi mốc khởi động
  của Root Guard vào `boot_timing`.
* **v2.20.1**: sửa shell root của app không chạy (đường thư viện của Android có dấu `=`, `env` hiểu nhầm thành biến).
* **v2.20.0**: `rguard selftest` (tự kiểm toàn bộ, ghi log để gửi). `rguard term` dựng shell root sạch cho terminal của app: công cụ lấy từ thư viện của APK và base.apk
  (hệ thống sở hữu), HOME/PATH/cấu hình nằm trong `/data/adb/root_guard/term` (root, 0700).
* **v2.19.0**: sửa lỗi do rà soát: đổi PIN/TOTP không còn làm mất liên kết app; `app_sync` chống symlink (dựng trong
  thư mục của root, đổi tên vào app với tên ngẫu nhiên); `suwatch off` tắt hẳn; kiểm nhật ký lần trước không báo giả;
  `rguard app unlink`.
* **v2.18.0**: `rguard app link` ghi `app=<uid>` vào cổng root; trạng thái cổng, nhật ký, sự kiện KPM gửi sang app.
* **v2.17.0**: hỗ trợ app Root Guard: `rguard app [link|sync]`, gửi trạng thái và thông báo qua app.
* **v2.16.0**: nhật ký chống sửa/xoá (#4): `rguard log`, `rguard log verify`; `rguard check` báo nhật ký bị sửa trong
  lần chạy này và lần trước (nếu máy có pstore). Diễn tập `test redteam` thêm 2 mục (11 mục).
* **v2.15.0**: báo ngay app mới được cấp root (#2), `rguard suwatch on|off`. `rguard check` báo thêm uid được cấp root
  thẳng qua supercall (không có trong danh sách của APatch).
* **v2.14.2**: quét module đánh dấu thêm dịch vụ init `.rc`; `rguard run` từ chối script không phải shell (`.py`, `.js`…) và tệp không quét được. Lọc LSPosed bỏ thêm tên tệp (`base.apku`) và tên lớp Java; bỏ tên bị dính rác trong CSDL.
* **v2.14.1**: sửa báo nhầm "RootGuardK đã CHẶN … lần" sau khi khởi động (do chính Root Guard thử ghi mốc mới khi mốc đang khoá);
  thông báo kể tên tệp bị chặn; cập nhật không còn báo lại các cảnh báo cũ.
* **v2.14**: cảnh báo module/phạm vi LSPosed mới, bàn phím mới, app quản trị thiết bị mới, VPN luôn bật / DNS riêng;
  quét module đánh dấu thay app/tệp hệ thống, `hosts`.
* **v2.13**: thông báo mọi cảnh báo mới (kể cả mức CHÚ Ý), không báo lại; `rguard watch on` kiểm tra lại khi mở
  màn hình (mặc định tắt).
* **v2.12**: `rguard run file.sh` quét rồi mới chạy script, dừng lại hỏi khi có dấu hiệu nguy hiểm.
* **v2.11**: APatch tự nhắc khi có bản Root Guard mới (`updateJson`), tắt được bằng `rguard update off`.
  `baseline`, `approve`, `strict` báo cần `maint` khi KPM đang khoá; `rguard test kpm` thêm phép thử 9.
* **v2.10**: cảnh báo Gỡ lỗi không dây và Shizuku chạy bằng root; `rguard baseline` bắt xác nhận khi đang có cảnh báo
  (chống ghi mốc nhầm), cập nhật module không tự ghi mốc lại; nhắc nhập PIN trong WebUI thay vì Termux. CI thêm chứng
  thực nguồn gốc cho file phát hành.
* **v2.9**: cảnh báo sớm (Trợ năng, đọc thông báo, lớp phủ, khoá ADB, chứng chỉ CA, Zygisk, chữ ký app), quét script
  `.sh`, bài diễn tập `rguard test canhbao`. Chỉ phát hiện, chưa chặn.
* **v2.8** (beta): `rguard splash tao` tự tạo nền logo trạng thái từ splash gốc của máy.
* **v2.7.1**: sửa lỗi nút ABC làm kẹt ô nhập PIN.
* **v2.7**: WebUI chọn app cần bảo vệ bộ nhớ, nút mở app xác thực, `rguard test protect`.
* **v2.6**: WebUI từng bước, bàn phím số riêng, chọn chế độ lúc cài, `rguard test sugate`.
* **v2.5**: hỗ trợ PIN PBKDF2.

## Còn mở

* [#3](https://github.com/kduyxqlc/rootguard/issues/3) Giới hạn số lần thử superkey.
* [#5](https://github.com/kduyxqlc/rootguard/issues/5) Thử trên máy khác, SukiSU-Ultra.
