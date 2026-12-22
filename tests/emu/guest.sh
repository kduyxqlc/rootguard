# chạy bằng root trong máy ảo: trỏ tên miền thử về máy chủ, thêm CA thử vào kho hệ thống (chỉ gắn đè, không sửa /system)
t=/data/local/tmp
printf '127.0.0.1 localhost\n10.0.2.2 rg-test.example static.hotjar.com cdn.taboola.com githud.com\n' > $t/hosts
chmod 644 $t/hosts; chcon u:object_r:system_file:s0 $t/hosts; mount -o bind $t/hosts /system/etc/hosts
# máy chủ thử nghe cổng 8443 ở máy chủ của máy ảo
iptables -t nat -A OUTPUT -d 10.0.2.2 -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:8443
d=$t/cacerts; mkdir -p $d
src=/system/etc/security/cacerts; [ -d /apex/com.android.conscrypt/cacerts ] && src=/apex/com.android.conscrypt/cacerts
cp $src/* $d/; cp $t/*.0 $d/; chmod 755 $d; chmod 644 $d/*; chcon -R u:object_r:system_security_cacerts_file:s0 $d 2>/dev/null || chcon -R u:object_r:system_file:s0 $d
mount -o bind $d /system/etc/security/cacerts
if [ "$src" != /system/etc/security/cacerts ]; then
  # Android 14: mỗi app thừa hưởng không gian gắn kết của zygote
  mount -o bind $d $src
  for p in $(pidof zygote64) $(pidof zygote) 1; do nsenter --mount=/proc/$p/ns/mnt -- /system/bin/mount -o bind $d $src; done
fi
# tiến trình tải của hệ thống đã chạy từ trước nên chưa thấy CA thử: cho nó khởi động lại
am force-stop com.android.providers.downloads; pkill -f android.process.media
grep -c . /system/etc/hosts
