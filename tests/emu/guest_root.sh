# chạy bằng root trong máy ảo: đặt "su" giả vào /system/bin (gắn đè, không sửa /system), cài module Root Guard như APatch đã cài
t=/data/local/tmp
setenforce 0
mkdir -p $t/ov; mount -t tmpfs rgthu $t/ov; mkdir $t/ov/a; cp $t/su $t/ov/a/su; chmod 755 $t/ov $t/ov/a $t/ov/a/su
$t/ov/a/su --daemon
b=$t/ov/a
if ! mount -t overlay -o lowerdir=$b:/system/bin overlay /system/bin; then
  # nhân không cho phủ overlay lên /system: chép cả /system/bin (giữ nhãn SELinux để init còn chạy được dịch vụ) rồi gắn đè
  b=$t/ov/b; mkdir $b; cp -a --preserve=motcxa /system/bin/. $b/ 2>/dev/null || cp -a /system/bin/. $b/; cp $t/su $b/su; chmod 755 $b $b/su
  mount -o bind $b /system/bin || { echo "không gắn đè được /system/bin"; exit 1; }
fi
for p in $(pidof zygote64) $(pidof zygote); do [ -e /proc/$p/root/system/bin/su ] || nsenter --mount=/proc/$p/ns/mnt -- /system/bin/sh -c "mount -o bind $b /system/bin"; done
ls -lZ /system/bin/su /system/bin/sh; for p in $(pidof zygote64); do ls -l /proc/$p/root/system/bin/su; done
m=/data/adb/modules/root_guard; mkdir -p /data/adb/modules /data/adb/ap/bin /data/adb/service.d /data/adb/post-fs-data.d
rm -rf $m; mkdir -p $m; chmod 755 $t/busybox; (cd $m && $t/busybox unzip -qo $t/module.zip); chmod -R 755 $m; sed -i "s#/lib/arm64#/lib/x86_64#g" $m/bin/rg; ln -sf $m/bin/rg /data/adb/ap/bin/rguard
cp $t/busybox /data/adb/ap/bin/busybox; chmod 755 /data/adb/ap/bin/busybox   # APatch luôn kèm busybox
echo 11307 > /data/adb/ap/version; printf '#!/system/bin/sh\n' > /data/adb/apd; chmod 755 /data/adb/apd
su -c id; rm -f $t/su-dong
