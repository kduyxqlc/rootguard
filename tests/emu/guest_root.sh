# chạy bằng root trong máy ảo: đặt "su" giả vào /system/bin (gắn đè, không sửa /system), cài module Root Guard như APatch đã cài
t=/data/local/tmp
setenforce 0
mkdir -p $t/ov; cp $t/su $t/ov/su; chmod 755 $t/ov $t/ov/su
$t/ov/su --daemon
gan() { mount -t overlay -o lowerdir=$t/ov:/system/bin overlay /system/bin; }
gan || { echo "không gắn được overlay lên /system/bin"; exit 1; }
for p in $(pidof zygote64) $(pidof zygote); do [ -e /proc/$p/root/system/bin/su ] || nsenter --mount=/proc/$p/ns/mnt -- /system/bin/sh -c "mount -t overlay -o lowerdir=$t/ov:/system/bin overlay /system/bin"; done
m=/data/adb/modules/root_guard; mkdir -p /data/adb/modules /data/adb/ap/bin /data/adb/service.d /data/adb/post-fs-data.d
rm -rf $m; mkdir -p $m; (cd $m && unzip -qo $t/module.zip); chmod -R 755 $m; ln -sf $m/bin/rg /data/adb/ap/bin/rguard
echo 11307 > /data/adb/ap/version; printf '#!/system/bin/sh\n' > /data/adb/apd; chmod 755 /data/adb/apd
su -c id; rm -f $t/su-dong
