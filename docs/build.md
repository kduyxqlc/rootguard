# Tự dựng Root Guard

[← Về trang chính](../README.md)

Tự dựng giúp bạn **không phải tin file tải sẵn**: dựng từ chính mã nguồn bạn đọc được, rồi so mã SHA256 với bản phát
hành. Có hai cách.

## Cấu trúc kho

* `kpm/rootguardk`: RootGuardK (C, dùng API của KernelPatch).
* `modules/root_guard`: module Root Guard (lệnh `rguard`, WebUI, trình cài). `modules/rg_bootanim`: module đi kèm.
* `tools/`: `rgsplash`, `rgsut`, `rgpin` và các script dựng ảnh.

## Cách 1: Dùng GitHub Actions (không cần PC, làm được trên điện thoại)

1. Đăng nhập GitHub, mở [kduyxqlc/rootguard](https://github.com/kduyxqlc/rootguard) › **Fork** › *Create fork*.
2. Trong bản fork của bạn: tab **Actions** › bấm *I understand… enable them* nếu GitHub hỏi.
3. Chọn **Build & Release** › **Run workflow** › nhánh `main` › **Run workflow**.
4. Chờ khoảng 3–5 phút cho tới khi hiện dấu ✅ › bấm vào lượt chạy › mục **Artifacts** › tải `rootguard-build`.
5. Giải nén: bên trong có `RootGuardK-*.kpm`, `root_guard_*.zip` và `SHA256SUMS.txt`.

Máy chủ của GitHub dựng mọi thứ từ mã trong fork của bạn. Bạn sửa mã trong fork thì bản dựng cũng theo đó.

**Chỉ muốn xem hoặc tải bản dựng có sẵn, không cần fork:** bấm huy hiệu
[![Build & Release](https://github.com/kduyxqlc/rootguard/actions/workflows/release.yml/badge.svg?branch=main)](https://github.com/kduyxqlc/rootguard/actions/workflows/release.yml)
(cũng có ở đầu README), hoặc mở thẳng
[trang Build & Release](https://github.com/kduyxqlc/rootguard/actions/workflows/release.yml). Ở đó bạn thấy mọi lượt
dựng của kho gốc. Bấm vào một lượt có dấu ✅ để đọc nhật ký dựng từng bước, rồi kéo xuống mục **Artifacts** để tải
`rootguard-build` (cần đăng nhập GitHub). Nút **Run workflow** chỉ hiện trong fork của chính bạn.

## Cách 2: Trên máy Linux (hoặc WSL trên Windows)

```sh
git clone https://github.com/kduyxqlc/rootguard && cd rootguard
sudo apt install zip python3-pip && pip install ziglang pillow numpy

# KernelPatch đúng phiên bản và bộ biên dịch ARM
git clone --depth 1 --branch 0.14.0 https://github.com/bmax121/KernelPatch ../KernelPatch
TC=arm-gnu-toolchain-12.2.rel1-x86_64-aarch64-none-elf
curl -sSL https://developer.arm.com/-/media/Files/downloads/gnu/12.2.rel1/binrel/$TC.tar.xz | tar -xJ -C ..
export PATH=$PWD/../$TC/bin:$PATH

(cd kpm/rootguardk && make KP_DIR=$PWD/../../../KernelPatch)   # -> RootGuardK.kpm
./build.sh                                                      # -> out/root_guard_*.zip ...
```

## So với bản phát hành

```sh
sha256sum kpm/rootguardk/RootGuardK.kpm out/*.zip
```

So kết quả với `SHA256SUMS.txt` của bản phát hành cùng phiên bản:
* **KPM** dựng lại được giống hệt từng byte, nên mã SHA phải **trùng**.
* **File zip** có thể khác mã vì zip ghi cả thời gian tạo file. Muốn so thì giải nén ra rồi so từng tệp bên trong.

## Dùng trên máy khác

Root Guard **không chỉ dành cho Red Magic 5G**. Phân vùng được tự tìm (cả máy A/B). Điều kiện là máy **ARM64** chạy
**APatch**. Riêng logo trạng thái chỉ dành cho Red Magic 5G/5S.

**RootGuardK bám vào cấu trúc trong nhân nên phụ thuộc đời nhân** (xem bằng `uname -r`). Bảng máy đã thử, điều cần cân nhắc và cách gửi kết quả:
[Máy nào chạy được](compat.md). Tóm tắt: **Load** trước, chạy `rguard test kpm`, `rguard test su`, ổn hết mới **Install**.

**Trình root khác có hỗ trợ KPM** (SukiSU-Ultra, ReSukiSU…): chưa ai thử. Các trình này giữ phần nạp KPM nhưng bỏ hệ
thống su của KernelPatch, mà cổng root của RootGuardK lại dùng hệ thống đó. Vì vậy bản hiện tại nhiều khả năng **bị từ
chối nạp** (không gây hại gì). Bạn giúp được bằng cách Load thử rồi gửi kết quả cùng log
`su -c 'dmesg | grep -i -E "rgk|kpm|symbol"'` vào Issue #5. Có log là biết chính xác cần sửa gì để làm bản riêng: giữ
bảo vệ bộ nhớ và khoá boot, viết lại cổng root theo kiểu KernelSU.

### Bạn tự dựng nhân (non-GKI)? Bật những mục này

Chạy `rguard kernel` (app › Cài đặt › RootGuardK › **Khám nhân**) trên máy đang dùng nhân đó: nó chỉ đọc bảng tên hàm và cấu hình nhân, nói rõ thiếu gì,
mất lớp bảo vệ nào. **Chưa nạp RootGuardK cũng chạy được.** Đang nạp thì nó thử thêm xem móc nào đặt được mà không bao giờ chạy.

| Mục | Để làm gì |
|---|---|
| `CONFIG_KALLSYMS=y`, `CONFIG_KALLSYMS_ALL=y` | bắt buộc: APatch và RootGuardK tìm hàm qua đây |
| `CONFIG_SECURITY_SELINUX=y` | khoá tệp, bảo vệ bộ nhớ app |
| `CONFIG_IKCONFIG=y`, `CONFIG_IKCONFIG_PROC=y` | để khám được đủ |
| `CONFIG_PSTORE_RAM=y`, `CONFIG_PSTORE_CONSOLE=y` | máy sập còn giữ được nhật ký |
| tắt `CONFIG_LTO_CLANG` nếu được | LTO nhúng hàm vào nơi gọi, móc đặt được mà không chạy |
| tắt `CONFIG_DEVMEM`, `CONFIG_KEXEC` | hai đường cho root đi vòng qua mọi lớp khoá |
| tắt `CONFIG_GCC_PLUGIN_RANDSTRUCT` | xáo bố cục bộ nhớ, khoá tệp sẽ tự tắt |
| tắt `KASAN`, `PROVE_LOCKING`, `SLUB_DEBUG_ON` | mục dò lỗi, làm máy chậm |

**Không có KPM** (Magisk, KernelSU gốc): module Root Guard vẫn cài được. Phần quét, cách ly module và cảnh báo sớm vẫn
chạy, nhưng không có lớp chặn trong nhân (chưa thử nhiều trên các trình này, rất mong bạn báo lại).

APatch của bạn dùng **KernelPatch khác 0.14.0**? Hãy tự dựng lại KPM cho khớp: ở cách 1, sửa `KP_TAG` trong
`.github/workflows/release.yml` của bản fork; ở cách 2, đổi `--branch 0.14.0` thành phiên bản của bạn. Dựng được và thử
đạt trên máy mới thì gửi pull request, để máy đó được ghi vào danh sách đã xác nhận.

## Kiểm chứng file tải về (từ v0.11.3)

Mỗi file trong bản phát hành kèm **chứng thực nguồn gốc** của GitHub: bằng chứng file do chính GitHub Actions dựng từ mã
nguồn của kho này, không ai sửa tay. Kiểm bằng [GitHub CLI](https://cli.github.com/) (chạy được cả trong Termux:
`pkg install gh`):

```sh
gh attestation verify RootGuardK_0.12.0.kpm --repo kduyxqlc/rootguard
```

Thấy `Verification succeeded` là file đúng nguồn gốc.

## Bộ công cụ cho app (bash, nano, curl…)

Dựng bằng NDK từ mã nguồn upstream: `tools/android/build.sh` (xem `tools/android/README.md`).
APK tự kèm công cụ nếu có `tools/android/out/`; CI dựng ở `.github/workflows/tools.yml` (có cache).

## Phát hành bản mới (cho người giữ kho)

1. Tăng `version`/`versionCode` trong `module.prop`, `MYKPM_VERSION` trong Makefile của KPM nếu có đổi.
2. Gộp vào `main`, tạo Release với tag `v…` trên web. GitHub Actions tự dựng và gắn file.
3. Khi Release đã có file, sửa `update/root_guard.json`: `version`,
   `versionCode`, `zipUrl` trỏ tới file zip của Release đó. Từ lúc này APatch sẽ nhắc cập nhật cho người dùng.

## Ghi chú

* Kho **không chứa ảnh logo của hãng**. Logo trạng thái lúc khởi động được tạo ngay trên máy bằng `rguard splash tao`
  (beta, chỉ Red Magic 5G/5S). Muốn nền kiểu bootanimation thì dùng `tools/rgsplash/make_base.py` với file gốc trên
  máy bạn.
* Đổi mã xong thì thử bằng **Load** trước khi Install, và chạy các bài `rguard test …`.
