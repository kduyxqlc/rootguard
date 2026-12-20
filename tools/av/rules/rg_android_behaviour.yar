/*
 * Luật hành vi Android của Root Guard (GPL-3.0). Quét trên classes*.dex đã giải nén từ APK.
 * Tên luật bắt đầu "RG_SUSPECT_" = NGHI VẤN (app thật cũng có thể làm vậy) -> Root Guard báo CHÚ Ý.
 * Tên luật bắt đầu "RG_MAL_" = dấu hiệu mã độc rõ -> NGUY HIỂM.
 */
rule RG_SUSPECT_banking_overlay_a11y {
  meta: desc = "Trợ năng + vẽ đè + đọc SMS/OTP cùng lúc (kiểu trojan ngân hàng)"
  strings:
    $a1 = "android.accessibilityservice.AccessibilityService"
    $a2 = "performGlobalAction"
    $o1 = "TYPE_APPLICATION_OVERLAY"
    $o2 = "SYSTEM_ALERT_WINDOW"
    $s1 = "android.provider.Telephony.SMS_RECEIVED"
    $s2 = "getMessageBody"
  condition: uint32(0) == 0x0a786564 and all of ($a*) and 1 of ($o*) and all of ($s*)
}
rule RG_SUSPECT_root_exec_dropper {
  meta: desc = "Gọi su + tải mã động (DexClassLoader) + chmod 777: kiểu app nạp mã độc sau khi cài"
  strings:
    $su = "su -c" $su2 = "/system/xbin/su"
    $dl = "dalvik.system.DexClassLoader"
    $ch = "chmod 777"
  condition: uint32(0) == 0x0a786564 and 1 of ($su*) and $dl and $ch
}
rule RG_SUSPECT_hidden_launcher_sms {
  meta: desc = "Tự ẩn biểu tượng + gửi SMS ngầm"
  strings:
    $h = "setComponentEnabledSetting"
    $s = "sendTextMessage"
    $d = "COMPONENT_ENABLED_STATE_DISABLED"
  condition: uint32(0) == 0x0a786564 and all of them
}
rule RG_SUSPECT_device_admin_lock {
  meta: desc = "Quản trị thiết bị + khoá máy/đổi mật khẩu (kiểu mã độc tống tiền)"
  strings:
    $a = "android.app.action.ADD_DEVICE_ADMIN"
    $l1 = "lockNow" $l2 = "resetPassword"
  condition: uint32(0) == 0x0a786564 and $a and all of ($l*)
}
rule RG_MAL_metasploit_stager {
  meta: desc = "Payload Metasploit cho Android (com.metasploit.stage)"
  strings: $m = "com/metasploit/stage" $p = "metasploit.dat"
  condition: uint32(0) == 0x0a786564 and any of them
}
rule RG_MAL_spynote_strings {
  meta: desc = "Chuỗi đặc trưng họ SpyNote/CypherRat (điều khiển từ xa)"
  strings: $a = "SpyNote" nocase $b = "CypherRat" nocase $c = "spymax" nocase
  condition: uint32(0) == 0x0a786564 and any of them
}
