#!/bin/bash
# Chính sách SELinux tối giản cho máy ảo thử: đủ tên miền để RootGuardK nhận ra su / zygote / dịch vụ hãng. Cho phép mọi thứ (chạy được cả khi nhân ép enforcing).
c="process file dir lnk_file chr_file blk_file sock_file fifo_file filesystem system security fd socket capability capability2 key"
for x in $c; do echo "class $x"; done
for s in kernel security unlabeled fs file file_labels init any_socket port netif netmsg node igmp_packet icmp_socket tcp_socket sysctl_modprobe sysctl sysctl_fs sysctl_kernel sysctl_net sysctl_net_unix sysctl_vm sysctl_dev kmod policy scmp_packet devnull; do echo "sid $s"; done
echo 'class process { transition dyntransition setcurrent setexec ptrace }'
echo 'class file { read write execute entrypoint }'
for x in dir lnk_file chr_file blk_file sock_file fifo_file; do echo "class $x { read write }"; done
echo 'class filesystem { mount associate }
class system { module_load }
class security { load_policy setenforce }
class fd { use }
class socket { read write }
class capability { sys_admin }
class capability2 { mac_admin }
class key { view }
sensitivity s0;
dominance { s0 }
category c0;
level s0:c0;
mlsconstrain file { read } ( l1 dom l2 );
attribute domain;'
D="kernel init zygote installd magisk su untrusted_app shell hal_bootctl_default hal_wifi_default vendor_modprobe system_server update_engine crash_dump"
for d in $D; do echo "type $d, domain;"; done
echo 'type obj;
allow domain domain:process { transition dyntransition setcurrent setexec ptrace };
allow domain { domain obj }:file { read write execute entrypoint };
allow domain { domain obj }:filesystem { mount associate };
allow obj obj:filesystem { associate };
allow domain { domain obj }:system { module_load };
allow domain { domain obj }:security { load_policy setenforce };
allow domain { domain obj }:fd { use };
allow domain { domain obj }:socket { read write };
allow domain domain:capability { sys_admin };
allow domain domain:capability2 { mac_admin };
allow domain { domain obj }:key { view };'
# nhiều nhân hãng bỏ hẳn chế độ permissive (không có SELINUX_DEVELOP): chính sách phải cho phép mọi việc của bộ thử, kẻo tưởng RootGuardK hỏng
for x in dir lnk_file chr_file blk_file sock_file fifo_file; do echo "allow domain { domain obj }:$x { read write };"; done
echo "role r;"; for d in $D obj; do echo "role r types $d;"; done
echo 'user u roles { r } level s0 range s0 - s0:c0;'
for s in security unlabeled fs file file_labels any_socket port netif netmsg node igmp_packet icmp_socket tcp_socket sysctl_modprobe sysctl sysctl_fs sysctl_kernel sysctl_net sysctl_net_unix sysctl_vm sysctl_dev kmod policy scmp_packet devnull; do echo "sid $s u:r:obj:s0"; done
echo 'sid kernel u:r:kernel:s0
sid init u:r:kernel:s0
fs_use_trans tmpfs u:r:obj:s0;
genfscon proc / u:r:obj:s0
genfscon sysfs / u:r:obj:s0
genfscon selinuxfs / u:r:obj:s0'
