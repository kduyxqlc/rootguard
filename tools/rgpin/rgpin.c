/* rgpin: tạo dòng cấu hình PIN cho cổng root của RootGuardK.
 *   echo PIN | rgpin hash [số_vòng]      -> in "pin2=<vòng>:<salt hex>:<băm hex>"
 *   echo PIN | rgpin verify "pin2=..."   -> mã thoát 0 nếu đúng (dùng để kiểm thử)
 * PIN đọc từ stdin (dòng đầu), không bao giờ nhận qua tham số dòng lệnh. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include "../../kpm/rootguardk/rg_pbkdf2.h"
#define DEF_ITER 100000
static int read_pin(char* p, int cap) {
  if (!fgets(p, cap, stdin)) return -1;
  int n = (int)strlen(p);
  while (n && (p[n - 1] == '\n' || p[n - 1] == '\r')) p[--n] = 0;
  return n;
}
static void hex(const unsigned char* b, int n) { for (int i = 0; i < n; i++) printf("%02x", b[i]); }
int main(int c, char** v) {
  char pin[128];
  unsigned char salt[16], h[32], h2[32];
  if (c < 2) { fprintf(stderr, "dung: rgpin hash [vong] | rgpin verify DONG\n"); return 2; }
  int n = read_pin(pin, sizeof pin);
  if (n < 1) { fprintf(stderr, "khong co PIN\n"); return 2; }
  if (!strcmp(v[1], "hash")) {
    unsigned long it = c > 2 ? strtoul(v[2], 0, 10) : DEF_ITER;
    if (it < 1000 || it > 1000000) { fprintf(stderr, "so vong 1000..1000000\n"); return 2; }
    int fd = open("/dev/urandom", O_RDONLY);
    if (fd < 0 || read(fd, salt, 16) != 16) { fprintf(stderr, "khong doc duoc /dev/urandom\n"); return 3; }
    close(fd);
    rg_pbkdf2((unsigned char*)pin, n, salt, 16, (rg_u32)it, h);
    printf("pin2=%lu:", it); hex(salt, 16); putchar(':'); hex(h, 32); putchar('\n');
    return 0;
  }
  if (!strcmp(v[1], "verify") && c > 2) {
    const char* p = v[2];
    if (!strncmp(p, "pin2=", 5)) p += 5;
    unsigned long it = strtoul(p, (char**)&p, 10);
    if (*p++ != ':') return 2;
    int sl = rg_unhex(&p, salt, 16);
    if (*p++ != ':' || rg_unhex(&p, h2, 32) != 32) return 2;
    rg_pbkdf2((unsigned char*)pin, n, salt, sl, (rg_u32)it, h);
    return rg_ct_eq(h, h2, 32) ? 0 : 1;
  }
  return 2;
}
