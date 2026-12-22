# chạy bằng root trong máy ảo: trỏ tên miền thử về máy chủ, thêm CA thử vào kho hệ thống (chỉ gắn đè, không sửa /system)
t=/data/local/tmp
printf '127.0.0.1 localhost\n10.0.2.2 rg-test.example static.hotjar.com cdn.taboola.com githud.com\n' > $t/hosts
chmod 644 $t/hosts; chcon u:object_r:system_file:s0 $t/hosts; mount -o bind $t/hosts /system/etc/hosts
# máy chủ thử nghe cổng 8443 ở máy chủ của máy ảo
iptables -t nat -A OUTPUT -d 10.0.2.2 -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:8443
d=$t/cacerts; mkdir -p $d
src=/system/etc/security/cacerts; [ -d /apex/com.android.conscrypt/cacerts ] && src=/apex/com.android.conscrypt/cacerts
# giữ đúng nhãn SELinux của kho gốc: tên nhãn khác nhau giữa các bản Android, gán nhãn lạ thì app không đọc được kho
lb=$(ls -Zd $src | awk '{for(i=1;i<=NF;i++) if($i ~ /:object_r:/){print $i; exit}}')
cp $src/* $d/; cp $t/*.0 $d/; chmod 755 $d; chmod 644 $d/*; chcon -R $lb $d
if [ "$src" = /system/etc/security/cacerts ]; then mount -o bind $d $src
else
  # Android 14+: mỗi app thừa hưởng không gian gắn kết của zygote. Chỉ gắn vào kho mới, KHÔNG gắn vào /system: WebView coi CA có
  # trong /system là CA công khai và đòi Certificate Transparency (Android 16: lỗi -210)
  mount -o bind $d $src
  for p in $(pidof zygote64) $(pidof zygote) 1; do nsenter --mount=/proc/$p/ns/mnt -- /system/bin/mount -o bind $d $src; done
fi
# Android 17 chặn app chạm địa chỉ mạng nội bộ nếu thiếu quyền; máy chủ thử ở 10.0.2.2 nên trình tải của hệ thống bị chặn (tải từ Internet thì không)
if [ "$(getprop ro.build.version.sdk)" -ge 37 ]; then
  for q in $(pm list packages --uid "$(stat -c %u /data/data/com.android.providers.downloads)" | sed 's/^package://; s/ .*//'); do am compat disable RESTRICT_LOCAL_NETWORK "$q"; done
fi
# tiến trình tải của hệ thống đã chạy từ trước nên chưa thấy CA thử: cho nó khởi động lại
am force-stop com.android.providers.downloads; pkill -f android.process.media
grep -c . /system/etc/hosts
