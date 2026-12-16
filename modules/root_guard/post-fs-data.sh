#!/system/bin/sh
# Lớp chặn thứ hai: nếu chốt chặn trong post-fs-data.d không chạy được, chạy ở đây
MODDIR=${0%/*}
sh "$MODDIR/bin/rg" boot-guard module
# độ sáng: đặt lại mức sáng của bạn cho boot animation (chạy nền, dừng khi màn hình khoá hiện)
nohup sh "$MODDIR/bin/rg" bl boot >/dev/null 2>&1 &
