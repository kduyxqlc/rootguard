#!/system/bin/sh
# SukiSU gọi tệp này khi bấm "Khởi động mềm", trước khi nó dừng Android rồi tự nạp lại mọi module.
# RootGuardK không phân biệt được việc đó với root lạ nên chặn phần lớn (luật SELinux, NoMount, Zygisk mới): Android lên thiếu module hoặc đứng.
# Có RootGuardK thì đổi luôn thành khởi động lại thật, chậm hơn chừng nửa phút mà đủ mọi thứ.
[ -f /data/adb/kpm/RootGuardK.kpm ] && [ ! -e /data/adb/kpm/RootGuardK/disable ] || exit 0
echo "$(date '+%m-%d %H:%M:%S') khởi động mềm: đổi thành khởi động lại thật vì RootGuardK đang chạy" >> /data/adb/root_guard/guard.log 2>/dev/null
sync; setprop sys.powerctl reboot; sleep 4
