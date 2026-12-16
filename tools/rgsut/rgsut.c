/* rgsut: đóng vai một app (uid) để kiểm thử - chỉ dùng trong các bài thử của Root Guard.
 *   rgsut <uid>              -> gọi su -c "id -u"   (kiểm tra app còn root không)
 *   rgsut <uid> open <path>  -> thử mở <path> để đọc, in "OK" hoặc "ERR <errno>"
 *   rgsut <uid> read <path>  -> thử đọc 1 byte của <path>, in "OK" hoặc "ERR <errno>"
 *   <path> là "-" thì đọc đường dẫn từ stdin (để bí mật trong đường dẫn không nằm trên dòng lệnh) */
#include <unistd.h>
#include <stdlib.h>
#include <stdio.h>
#include <errno.h>
#include <string.h>
#include <fcntl.h>
#include <grp.h>
int main(int c, char** v) {
  if (c < 2) return 2;
  unsigned u = strtoul(v[1], 0, 10);
  if (getuid() != 0) { puts("CANROOT"); return 3; }
  if (setgroups(0, 0) || setgid(u) || setuid(u)) { printf("SETUID_ERR %d\n", errno); return 4; }
  if (c > 3 && (!strcmp(v[2], "open") || !strcmp(v[2], "read"))) {
    char pb[512];
    const char* path = v[3];
    if (!strcmp(path, "-")) {
      if (!fgets(pb, sizeof pb, stdin)) return 2;
      pb[strcspn(pb, "\n")] = 0;
      path = pb;
    }
    int fd = open(path, O_RDONLY);
    if (fd < 0) { printf("ERR %d\n", errno); return 1; }
    if (!strcmp(v[2], "read")) {
      char b;
      if (read(fd, &b, 1) < 0) { printf("ERR %d\n", errno); close(fd); return 1; }
    }
    close(fd);
    puts("OK");
    return 0;
  }
  char* a[] = {"su", "-c", "id -u", 0};
  execv("/system/bin/su", a);
  printf("EXEC_ERR %d\n", errno);
  return 5;
}
