# Gói thêm cho terminal root (`rguard pkg`)

Ngoài bộ công cụ có sẵn trong app (bash, nano, curl, git, vim…), terminal root tải thêm được vài công cụ nhỏ:
**tree, zstd, xz, sqlite3, tmux** (tmux cần Android 9+).

## Dùng

* App › Trang chủ › thẻ chẩn đoán › **Gói thêm cho terminal**: Làm mới / Cài / Gỡ / Cập nhật tất cả (mở cổng root trước;
  nút chạy lệnh dưới đây trong terminal).
* Lệnh (terminal của app khi cổng root mở, hoặc `sudo rguard pkg …`):

```
rguard pkg list              danh sách trong kho (+ đã cài)
rguard pkg search <chữ>      tìm theo tên/mô tả
rguard pkg info <gói>        sha256, cỡ, phụ thuộc, tệp đã cài
rguard pkg install <gói...>  cài (phụ thuộc cài trước)
rguard pkg remove <gói>      gỡ
rguard pkg update            cập nhật mọi gói đã cài
```

Gói nằm ở `/data/adb/root_guard/pkgs/<tên>` (root, 0700), lệnh ở `pkgs/bin`. Cài/gỡ ghi vào `guard.log`.

## Nguồn gốc và tin cậy

Không có máy chủ riêng, không "cửa hậu": chỉ có một nguồn là **Release `pkgs-v*` của chính kho này**.

```
packages.txt (nguồn ghim sha256)
└ CI packages.yml (tag pkgs-v*)
  ├ dựng bằng NDK, liên kết tĩnh
  ├ attestation nguồn gốc
  └ Release: tar.gz + index.txt
    └ rguard pkg (trên máy)
      ├ HTTPS, chỉ URL của kho
      ├ sha256 + cỡ theo index
      ├ kiểm đường dẫn trong tar
      └ cài vào pkgs/ (root)
```

* `tools/android/packages.txt` ghim phiên bản + sha256 của mã nguồn upstream; `pkgs.sh` kiểm sha256 trước khi dựng.
  Tệp đóng gói tất định (dựng lại ra cùng mã băm).
* `rguard pkg` hỏi API release của `kduyxqlc/rootguard`, chọn tag `pkgs-v*` mới nhất, chỉ nhận URL bắt đầu bằng
  `https://github.com/kduyxqlc/rootguard/releases/download/`, tên chỉ gồm `A-Z a-z 0-9 . _ + -`. Tải bằng `curl` do
  hệ thống sở hữu (như `rguard update`), không dùng công cụ trong thư mục app/Termux.
* Mỗi gói phải khớp **sha256 và cỡ** ghi trong `index.txt` trước khi giải nén. Tar chỉ được chứa tệp thường, thư mục
  và symlink tới tên cùng thư mục, dưới `bin/ lib/ share/`; có đường tuyệt đối, `..`, hardlink, thiết bị… là từ chối.
  Sau giải nén: chủ `0:0`, quyền 0755/0644 (bỏ setuid). Lệnh của gói không được đè lệnh của gói khác.
* `index.txt` tải cùng release nên chỉ chống tệp hỏng/bị tráo trên đường truyền, **không** chống tài khoản GitHub bị
  chiếm (giống `rguard update`, xem [THREAT_MODEL](../THREAT_MODEL.md) mục 25). Kiểm nguồn gốc ngoài máy:

```
gh attestation verify zstd-1.5.6-aarch64.tar.gz -R kduyxqlc/rootguard
```

## Vì sao chỉ có trong terminal root

`pkgs/bin` được thêm vào **cuối** PATH của shell root do `rguard term` dựng, sau `/system/bin` và công cụ của app:
gói không che được lệnh hệ thống. Shell thường của app (uid app) **không** thấy gói: tệp nằm trong thư mục chỉ root đọc
được, và nếu chép gói vào thư mục app thì mọi mã chạy dưới uid app sửa được chúng – rồi shell root chạy lại bản đã sửa
(cùng lý do `rguard term` không dùng gì trong thư mục app).

## Thêm gói / phát hành (người bảo trì)

1. Thêm dòng `src` + `pkg` vào `tools/android/packages.txt` và hàm `p_<tên>` vào `tools/android/pkgs.sh`
   (chỉ C, liên kết tĩnh, chỉ `libc/libm/libdl` động).
2. Thử: `cd tools/android && ./pkgs.sh <tên>` → `out-pkgs/`.
3. Gắn tag `pkgs-v<N>` (vd `pkgs-v1`) trên web: CI dựng lại, chứng thực, tạo Release dạng **pre-release** (để không
   thành "latest" của `rguard update`) và tải tệp lên. Chạy tay workflow chỉ dựng artifact.
