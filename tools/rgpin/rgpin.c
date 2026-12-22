/* rgpin: tạo dòng cấu hình PIN cho cổng root của RootGuardK.
 *   echo PIN | rgpin hash [số_vòng]      -> in "pin2=<vòng>:<salt hex>:<băm hex>"
 *   echo PIN | rgpin verify "pin2=..."   -> mã thoát 0 nếu đúng (dùng để kiểm thử)
 *   rgpin totp-new                       -> in "totp=<hex>" và "base32=<khoá cho app xác thực>"
 *   rgpin totp-code <hex>                -> in mã TOTP hiện tại (kiểm thử)
 *   rgpin totp-uri <hex>                 -> in liên kết otpauth:// cho app xác thực
 *   echo MÃ | rgpin totp-check <hex>      -> mã thoát 0 nếu mã 6 số đúng (lệch tối đa ±30 giây)
 * PIN đọc từ stdin (dòng đầu), không bao giờ nhận qua tham số dòng lệnh.
 * Thêm -x ở cuối lệnh: dòng stdin là chuỗi hex của PIN/mã (dùng cho WebUI, tránh dấu cách và ký tự lạ). */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <time.h>
#include "../../kpm/rootguardk/rg_pbkdf2.h"
#define DEF_ITER 100000
static int hexmode;
static int read_pin(char* p, int cap) {
  if (!fgets(p, cap, stdin)) return -1;
  int n = (int)strlen(p);
  while (n && (p[n - 1] == '\n' || p[n - 1] == '\r')) p[--n] = 0;
  if (hexmode) {
    const char* q = p;
    n = rg_unhex(&q, (unsigned char*)p, n / 2);
    p[n] = 0;
    if (*q) return -1;
  }
  return n;
}
static void hex(const unsigned char* b, int n) { for (int i = 0; i < n; i++) printf("%02x", b[i]); }
static void b32(const unsigned char* b, int n) {
  const char* A = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  unsigned int buf = 0; int bits = 0;
  for (int i = 0; i < n; i++) {
    buf = (buf << 8) | b[i]; bits += 8;
    while (bits >= 5) { putchar(A[(buf >> (bits - 5)) & 31]); bits -= 5; }
  }
  if (bits) putchar(A[(buf << (5 - bits)) & 31]);
}
int main(int c, char** v) {
  char pin[300]; /* PIN tối đa 64 ký tự; dạng hex (-x) dài gấp đôi, 128 byte là thiếu */
  unsigned char salt[16], h[32], h2[32];
  if (c > 2 && !strcmp(v[c - 1], "-x")) { hexmode = 1; c--; }
  if (c < 2) { fprintf(stderr, "dung: rgpin hash [vong] | verify DONG | totp-new | totp-code HEX\n"); return 2; }
  if (!strcmp(v[1], "totp-new")) {
    unsigned char k[20];
    int fd = open("/dev/urandom", O_RDONLY);
    if (fd < 0 || read(fd, k, 20) != 20) { fprintf(stderr, "khong doc duoc /dev/urandom\n"); return 3; }
    close(fd);
    printf("totp="); hex(k, 20); printf("\nbase32="); b32(k, 20); putchar('\n');
    return 0;
  }
  if (!strcmp(v[1], "totp-uri") && c > 2) {
    unsigned char k[32]; const char* p = v[2];
    int n = rg_unhex(&p, k, 32);
    if (n < 10) return 2;
    printf("otpauth://totp/Root%%20Guard?secret="); b32(k, n);
    printf("&issuer=RootGuard&algorithm=SHA1&digits=6&period=30\n");
    return 0;
  }
  if (!strcmp(v[1], "totp-check") && c > 2) {
    unsigned char k[32]; const char* p = v[2]; char in[32];
    int n = rg_unhex(&p, k, 32);
    if (n < 10 || read_pin(in, sizeof in) < 0) return 2;
    char* e; unsigned long code = strtoul(in, &e, 10);
    if (e - in != 6) return 1;
    rg_u64 st = (rg_u64)time(0) / 30;
    for (int d = -1; d <= 1; d++) if (rg_totp(k, n, st + d) == code) return 0;
    return 1;
  }
  if (!strcmp(v[1], "totp-code") && c > 2) {
    unsigned char k[32]; const char* p = v[2];
    int n = rg_unhex(&p, k, 32);
    if (n < 10) return 2;
    printf("%06u\n", rg_totp(k, n, (rg_u64)time(0) / 30));
    return 0;
  }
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
