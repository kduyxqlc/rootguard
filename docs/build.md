# Tự dựng Root Guard

[← Về trang chính](../README.md)

Tự dựng giúp bạn **không phải tin file tải sẵn**: dựng từ chính mã nguồn bạn đọc được, rồi so mã SHA256 với bản phát
hành. Có hai cách.

## Cấu trúc kho

* `kpm/rootguardk`: RootGuardK (C, dùng API của KernelPatch).
* `modules/root_guard`: module Root Guard (lệnh `rguard`, WebUI, trình cài). `modules/clean_root_traces`,
  `modules/rg_bootanim`: các module đi kèm.
* `tools/`: `rgsplash`, `rgsut`, `rgpin` và các script dựng ảnh.

## Cách 1: Dùng GitHub Actions (không cần PC, làm được trên điện thoại)

1. Đăng nhập GitHub, mở [kduyxqlc/rootguard](https://github.com/kduyxqlc/rootguard) › **Fork** › *Create fork*.
2. Trong bản fork của bạn: tab **Actions** › bấm *I understand… enable them* nếu GitHub hỏi.
3. Chọn **Build & Release** › **Run workflow** › nhánh `main` › **Run workflow**.
4. Chờ khoảng 3–5 phút cho tới khi hiện dấu ✅ › bấm vào lượt chạy › mục **Artifacts** › tải `rootguard-build`.
5. Giải nén: bên trong có `RootGuardK_*.kpm`, `root_guard_*.zip`, `clean_root_traces_*.zip` và `SHA256SUMS.txt`.

Máy chủ của GitHub dựng mọi thứ từ mã trong fork của bạn. Bạn sửa mã trong fork thì bản dựng cũng theo đó.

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

## Ghi chú

* Kho **không chứa ảnh logo của hãng**. Logo trạng thái lúc khởi động được tạo ngay trên máy bằng `rguard splash tao`
  (beta, chỉ Red Magic 5G/5S). Muốn nền kiểu bootanimation thì dùng `tools/rgsplash/make_base.py` với file gốc trên
  máy bạn.
* Đổi mã xong thì thử bằng **Load** trước khi Install, và chạy các bài `rguard test …`.
