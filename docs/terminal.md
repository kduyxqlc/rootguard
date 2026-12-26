# Terminal hoạt động thế nào

[← Công cụ trong app](tools.md)

Lõi terminal là hai thư viện của [Termux](https://github.com/termux/termux-app), giấy phép Apache-2.0. Từ app 0.29.0 mã nguồn nằm ngay trong kho này
([`android/termux/`](../android/termux/)) và được dựng từ C, Java mỗi lần ra bản; không còn tải tệp dựng sẵn của bên thứ ba.

## Chữ đi đường nào

```
bàn phím, phím phụ
   │  TerminalView (InputConnection)
   ▼
TerminalSession ── hàng đợi 64 KB
   │  luồng ghi
   ▼
/dev/ptmx  ◄── termux.c mở, fork
   ▼
shell (bash, sh, su…)
   │  chữ in ra
   ▼
/dev/ptmx ─ luồng đọc ─ hàng đợi
   ▼
TerminalEmulator: đọc từng byte,
   hiểu chuỗi thoát (màu, con trỏ…)
   ▼
TerminalBuffer: các dòng, màu,
   10.000 dòng đã cuộn qua
   ▼
TerminalRenderer: vẽ lên Canvas
```

| Tệp | Việc |
|---|---|
| `jni/termux.c` | mở pty, tách tiến trình, đổi cỡ cửa sổ, chờ shell thoát |
| `TerminalSession` | một phiên: ba luồng (đọc, ghi, chờ thoát), hai hàng đợi |
| `TerminalEmulator` | máy trạng thái xterm: CSI, OSC, DCS, lề, màn hình phụ |
| `TerminalBuffer`, `TerminalRow` | chữ và kiểu chữ từng ô, nối lại dòng khi đổi cỡ |
| `TerminalView`, `TerminalRenderer` | chạm, cuộn, chọn chữ, bàn phím, vẽ |
| `RgText` *(của Root Guard)* | tìm chữ, nhận ra liên kết |

## Root Guard sửa gì so với bản gốc

Gốc: commit `e61a5bec` (19/12/2026). Chỗ sửa trong mã có ghi `Root Guard:`; bài thử ở `RgTest.java` và `TermTest.java`.

**An toàn** (mọi chữ in ra màn hình đều coi là của người lạ):
* Chương trình không tự ghi được bộ nhớ tạm (OSC 52), trừ khi bật trong Cài đặt.
* Dán nhiều dòng vào shell chạy ngay từng dòng thì hỏi trước; phím điều khiển giấu trong chữ được dán bị bỏ.
* Tắt ảnh trong terminal (sixel, iTerm), bỏ bộ giải mã TIFF: app giữ PIN thì không giải mã ảnh lạ.
* Câu hỏi "termcap" không còn chép chữ lạ ngược vào shell; chữ chép ra không còn dấu xuống dòng ẩn.
* Vá các chuỗi làm văng app (`OSC 104`, lề trái, chữ rộng ở cột cuối) hoặc làm đứng máy (`REP`, `SU`, xoá dòng chữ rộng, hàng đợi đầy).
* Đóng thẻ thì việc nền của thẻ đó nhận tín hiệu dừng. Muốn chạy tiếp thì dùng `nohup` hoặc `setsid`.
* Bàn phím được yêu cầu không học những gì gõ trong terminal.

**Dễ dùng**: cuộn theo điểm ảnh; đang xem phía trên thì đứng yên dù có chữ mới; tìm chữ; chạm liên kết thì hiện địa chỉ rồi hỏi; chạm hai lần chọn từ; gõ tiếng Việt.

## Giao diện

12 bộ màu của [NewTerm](https://github.com/hbang/NewTerm) (terminal quen thuộc trên iOS jailbreak, Apache-2.0), giữ nguyên tên gốc. Bộ nào không ghi 16 màu thì dùng
màu hệ thống của iOS như bản gốc. Khác bản gốc: màu nào chìm vào nền thì được đẩy sáng hoặc tối thêm (tương phản tối thiểu 3:1), và "trắng" lùi một chút để chữ trên nền trắng còn thấy.

**Phông**: danh sách theo NewTerm, chỉ giữ phông đủ chữ tiếng Việt: JetBrains Mono, Cascadia Code, Source Code Pro, Inconsolata (thường, hẹp, rộng), Fixedsys Excelsior. Không đưa vào Fira Code, Hack,
Anonymous Pro, Ubuntu Mono (thiếu khoảng 50 chữ có dấu) và SF Mono, Menlo, Courier (phông riêng của Apple, Monotype). Cài thêm được từ tệp `.ttf`, `.otf` (tối đa 16 MB); phông hỏng làm app văng thì lần
mở sau tự bỏ. Chữ dính (`!=` thành một ký hiệu) bị tắt để thấy đúng ký tự đang gõ. Giấy phép: `assets/fonts/LICENSES.txt`.

**Cài đặt của NewTerm không đưa sang**: số khung hình (app chỉ vẽ khi có thay đổi, Android tự lo tần số quét), đồng bộ iCloud, ngôn ngữ hệ thống (công cụ trên Android không dùng), kiểu mũi tên và
phím chữ/biểu tượng (hàng phím ở đây đã có cụm mũi tên riêng).
