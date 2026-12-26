LOCAL_PATH:= $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE:= libtermux
LOCAL_SRC_FILES:= termux.c
# trang nhớ 16 KB (Android 15+), xoá mã thừa, RELRO đầy đủ
LOCAL_LDFLAGS:= -Wl,-z,max-page-size=16384 -Wl,--gc-sections -Wl,-z,relro,-z,now
include $(BUILD_SHARED_LIBRARY)
