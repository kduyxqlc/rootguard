/* rgsplash: vẽ các dòng trạng thái lên ảnh BMP nền của phân vùng splash.
 * Dùng: rgsplash base.bmp lines.txt out.bmp
 * lines.txt: mỗi dòng "MÀU_THẺ|THẺ|MÀU_CHỮ|CHỮ" (màu: G xanh, A vàng, R đỏ, W trắng, D xám). Tối đa 5 dòng. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "font.h"
#define W 1080
#define H 2340
#define STRIDE (W * 3)
static unsigned char* img;
static long imgsz;
static void color(char c, int* r, int* g, int* b) {
  switch (c) {
    case 'G': *r = 56; *g = 210; *b = 107; break;
    case 'A': *r = 232; *g = 179; *b = 57; break;
    case 'R': *r = 235; *g = 70; *b = 60; break;
    case 'D': *r = 140; *g = 140; *b = 140; break;
    default: *r = 225; *g = 225; *b = 225;
  }
}
static int find(const unsigned int* cps, int n, unsigned int cp) {
  for (int i = 0; i < n; i++)
    if (cps[i] == cp) return i;
  return -1;
}
static void put(int x, int y, const unsigned char* px, int r, int g, int b) {
  for (int j = 0; j < FCH; j++) {
    int yy = y + j;
    if (yy < 0 || yy >= H) continue;
    unsigned char* row = img + 54 + (long)(H - 1 - yy) * STRIDE;
    for (int i = 0; i < FCW; i++) {
      int xx = x + i, a = px[j * FCW + i];
      if (!a || xx < 0 || xx >= W) continue;
      unsigned char* p = row + xx * 3; /* B G R */
      p[0] = (p[0] * (255 - a) + b * a) / 255;
      p[1] = (p[1] * (255 - a) + g * a) / 255;
      p[2] = (p[2] * (255 - a) + r * a) / 255;
    }
  }
}
static unsigned int next_cp(const unsigned char** s) {
  const unsigned char* p = *s;
  unsigned int c = *p++;
  /* chữ bị cắt giữa ký tự UTF-8: không đọc quá cuối chuỗi */
  int need = c >= 0xF0 ? 3 : c >= 0xE0 ? 2 : c >= 0xC0 ? 1 : 0;
  for (int i = 0; i < need; i++) if ((p[i] & 0xC0) != 0x80) { *s = p; return '?'; }
  if (c >= 0xF0) { c = ((c & 7) << 18) | ((p[0] & 63) << 12) | ((p[1] & 63) << 6) | (p[2] & 63); p += 3; }
  else if (c >= 0xE0) { c = ((c & 15) << 12) | ((p[0] & 63) << 6) | (p[1] & 63); p += 2; }
  else if (c >= 0xC0) { c = ((c & 31) << 6) | (p[0] & 63); p += 1; }
  *s = p;
  return c;
}
static void text(int x, int y, const char* s, char col, int boldf) {
  int r, g, b, n = 0;
  color(col, &r, &g, &b);
  const unsigned char* p = (const unsigned char*)s;
  while (*p) {
    unsigned int cp = next_cp(&p);
    int k = boldf ? find(fbold_cp, FBOLD_N, cp) : -1;
    const unsigned char* px = 0;
    if (k >= 0) px = fbold_px[k];
    else {
      k = find(freg_cp, FREG_N, cp);
      if (k < 0) k = find(freg_cp, FREG_N, '?');
      px = freg_px[k];
    }
    int gx = x + (int)((long)n * FADV64 / 64);
    put(gx, y - FPAD, px, r, g, b);
    n++;
  }
}
/* Vùng vẽ chữ: x 150..1030, y 1000..1330 (toạ độ màn hình, gốc trên-trái) */
#define CK_X0 150
#define CK_X1 1030
#define CK_Y0 1000
#define CK_Y1 1330
/* --check: ảnh splash gốc của máy có dùng làm nền được không (đúng định dạng + vùng chữ tối, trống) */
static int check_empty(void) {
  long bad = 0;
  for (int y = CK_Y0; y < CK_Y1; y++) {
    const unsigned char* row = img + 54 + (long)STRIDE * (H - 1 - y);
    for (int x = CK_X0; x < CK_X1; x++) {
      const unsigned char* p = row + x * 3;
      if (p[0] > 40 || p[1] > 40 || p[2] > 40) bad++;
    }
  }
  if (bad) { printf("BAN %ld\n", bad); return 3; }
  printf("OK\n");
  return 0;
}
int main(int argc, char** argv) {
  int ck = argc == 3 && !strcmp(argv[1], "--check");
  if (argc != 4 && !ck) { fprintf(stderr, "dung: rgsplash base.bmp lines.txt out.bmp | rgsplash --check splash.bmp\n"); return 2; }
  FILE* f = fopen(argv[ck ? 2 : 1], "rb");
  if (!f) { perror("base"); return 1; }
  fseek(f, 0, SEEK_END); imgsz = ftell(f); fseek(f, 0, SEEK_SET);
  if (imgsz < 54 || imgsz > 64L * 1024 * 1024) { fprintf(stderr, "base khong phai anh BMP\n"); return 1; }
  img = malloc(imgsz);
  if (!img || fread(img, 1, imgsz, f) != (size_t)imgsz) { fprintf(stderr, "doc base loi\n"); return 1; }
  fclose(f);
  int w = *(int*)(img + 18), h = *(int*)(img + 22), bpp = *(unsigned short*)(img + 28), off = *(int*)(img + 10);
  if (img[0] != 'B' || img[1] != 'M' || w != W || h != H || bpp != 24 || off != 54 || imgsz < 54 + (long)STRIDE * H) {
    fprintf(stderr, "base khong dung dinh dang (%dx%d %dbpp off %d)\n", w, h, bpp, off);
    return 1;
  }
  if (ck) return check_empty();
  FILE* l = fopen(argv[2], "r");
  if (!l) { perror("lines"); return 1; }
  char line[512];
  int i = 0;
  const int ox = 130, oy = 240;
  while (i < 5 && fgets(line, sizeof line, l)) {
    line[strcspn(line, "\r\n")] = 0;
    char *tc = line, *tag = strchr(tc, '|');
    if (!tag) continue;
    *tag++ = 0;
    char* xc = strchr(tag, '|');
    if (!xc) continue;
    *xc++ = 0;
    char* tx = strchr(xc, '|');
    if (!tx) continue;
    *tx++ = 0;
    int y = oy + 800 + i * 52;
    if (*tag) { text(ox + 60, y, tag, *tc, 1); text(ox + 170, y, tx, *xc, 0); }
    else text(ox + 60, y, tx, *xc, 0);
    i++;
  }
  fclose(l);
  FILE* o = fopen(argv[3], "wb");
  if (!o || fwrite(img, 1, imgsz, o) != (size_t)imgsz || fclose(o)) { fprintf(stderr, "ghi loi\n"); return 1; }
  return 0;
}
