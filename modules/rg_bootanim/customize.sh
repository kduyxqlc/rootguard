SKIPUNZIP=0
ui_print "- Root Guard Boot Animation v1.6"
ui_print "- Thay animation khởi động và tắt máy (systemless)"
set_perm_recursive "$MODPATH/system" 0 0 0755 0644 u:object_r:system_file:s0
ui_print "- Khởi động lại để xem. Gỡ module để trở lại logo gốc."
