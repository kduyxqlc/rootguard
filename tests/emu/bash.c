/* libbash.so của bản thử: bash tĩnh của Ubuntu chỉ chạy được dưới root (Android cấm app gọi vài lệnh nhân mà glibc dùng), nên app không có root
 * thì dùng sh của máy. Chỉ dùng trong máy ảo. */
#include <stdio.h>
#include <string.h>
#include <unistd.h>
int main(int c, char** v) {
  char p[512]; ssize_t n = readlink("/proc/self/exe", p, 400); if (n <= 0) return 127; p[n] = 0;
  if (getuid()) { char* a[] = { "sh", "-i", 0 }; execv("/system/bin/sh", a); return 127; }
  char* s = strrchr(p, '/'); strcpy(s, "/libbashthat.so"); execv(p, v); perror(p); return c ? 127 : 126;
}
