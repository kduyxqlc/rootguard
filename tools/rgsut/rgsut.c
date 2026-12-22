/* rgsut: đóng vai một app (uid) để kiểm thử - chỉ dùng trong các bài thử của Root Guard.
 *   rgsut <uid>              -> gọi su -c "id -u"   (kiểm tra app còn root không)
 *   rgsut <uid> open <path>  -> thử mở <path> để đọc, in "OK" hoặc "ERR <errno>"
 *   rgsut <uid> read <path>  -> thử đọc 1 byte của <path>, in "OK" hoặc "ERR <errno>"
 *   rgsut sutask <uid>       -> root tự xin KernelPatch đổi uid của CHÍNH tiến trình này (SU_TASK), in "OK" nếu đổi được, rồi thoát
 *   rgsut suctx <miền>       -> như trên với miền SELinux
 *   <path> là "-" thì đọc đường dẫn từ stdin (để bí mật trong đường dẫn không nằm trên dòng lệnh) */
#include <unistd.h>
#include <stdlib.h>
#include <stdio.h>
#include <errno.h>
#include <string.h>
#include <fcntl.h>
#include <grp.h>
#include <sys/syscall.h>
int main(int c, char** v) {
  if (c < 2) return 2;
  if (c > 2 && (!strcmp(v[1], "sutask") || !strcmp(v[1], "suctx"))) { /* thử lệnh su của KernelPatch: chỉ đụng tiến trình này, không cần khoá */
    struct { unsigned uid, to; char sctx[96]; } p;
    memset(&p, 0, sizeof p);
    int t = v[1][2] == 't';
    if (t) p.to = strtoul(v[2], 0, 10); else strncpy(p.sctx, v[2], 95);
    long ver = (long)(14u << 8) << 32 | 0x1158l << 16 | 0x1011;
    long r = syscall(45, "rg", ver, (long)getpid(), &p, 0, 0);
    char b[96] = "";
    int f = open("/proc/self/attr/current", O_RDONLY);
    if (f >= 0) { long n = read(f, b, 95); b[n > 0 ? n : 0] = 0; close(f); b[strcspn(b, "\n")] = 0; }
    if (r >= 0 && (t ? getuid() == p.to : !strcmp(b, p.sctx))) { puts("OK"); return 0; }
    printf("ERR %d\n", r < 0 ? errno : 0);
    return 1;
  }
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
