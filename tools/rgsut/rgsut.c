/* rgsut <uid>: đóng vai app <uid> rồi gọi su -c "id -u" (chỉ để kiểm tra cổng root) */
#include <unistd.h>
#include <stdlib.h>
#include <stdio.h>
#include <errno.h>
#include <string.h>
#include <grp.h>
int main(int c, char** v) {
  if (c < 2) return 2;
  unsigned u = strtoul(v[1], 0, 10);
  if (getuid() != 0) { puts("CANROOT"); return 3; }
  if (setgroups(0, 0) || setgid(u) || setuid(u)) { printf("SETUID_ERR %d\n", errno); return 4; }
  char* a[] = {"su", "-c", "id -u", 0};
  execv("/system/bin/su", a);
  printf("EXEC_ERR %d\n", errno);
  return 5;
}
