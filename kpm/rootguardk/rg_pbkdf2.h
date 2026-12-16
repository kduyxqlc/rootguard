/* rg_pbkdf2.h - SHA-256, HMAC-SHA256, PBKDF2-HMAC-SHA256 tự chứa.
 * Dùng chung cho KPM RootGuardK (trong nhân, không có libc) và công cụ rgpin (userspace).
 * Không gọi memcpy/memset; mọi vòng chép đều viết tay. SPDX-License-Identifier: GPL-3.0-or-later */
#ifndef RG_PBKDF2_H
#define RG_PBKDF2_H

typedef unsigned int rg_u32;
typedef unsigned long long rg_u64;

typedef struct {
  rg_u32 h[8];
  unsigned char buf[64];
  rg_u64 len; /* tổng số byte */
  int n;      /* số byte đang chờ trong buf */
} rg_sha256;

static const rg_u32 rg_k256[64] = {
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2};

#define RG_ROR(x, n) (((x) >> (n)) | ((x) << (32 - (n))))

static void rg_sha256_block(rg_u32* h, const unsigned char* p) {
  rg_u32 w[64], a, b, c, d, e, f, g, hh, t1, t2;
  int i;
  for (i = 0; i < 16; i++)
    w[i] = ((rg_u32)p[4 * i] << 24) | ((rg_u32)p[4 * i + 1] << 16) | ((rg_u32)p[4 * i + 2] << 8) | p[4 * i + 3];
  for (i = 16; i < 64; i++) {
    rg_u32 s0 = RG_ROR(w[i - 15], 7) ^ RG_ROR(w[i - 15], 18) ^ (w[i - 15] >> 3);
    rg_u32 s1 = RG_ROR(w[i - 2], 17) ^ RG_ROR(w[i - 2], 19) ^ (w[i - 2] >> 10);
    w[i] = w[i - 16] + s0 + w[i - 7] + s1;
  }
  a = h[0]; b = h[1]; c = h[2]; d = h[3]; e = h[4]; f = h[5]; g = h[6]; hh = h[7];
  for (i = 0; i < 64; i++) {
    t1 = hh + (RG_ROR(e, 6) ^ RG_ROR(e, 11) ^ RG_ROR(e, 25)) + ((e & f) ^ (~e & g)) + rg_k256[i] + w[i];
    t2 = (RG_ROR(a, 2) ^ RG_ROR(a, 13) ^ RG_ROR(a, 22)) + ((a & b) ^ (a & c) ^ (b & c));
    hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2;
  }
  h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh;
}

static void rg_sha256_init(rg_sha256* s) {
  static const rg_u32 iv[8] = {0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
                               0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19};
  for (int i = 0; i < 8; i++) s->h[i] = iv[i];
  s->len = 0;
  s->n = 0;
}

static void rg_sha256_update(rg_sha256* s, const unsigned char* p, int len) {
  for (int i = 0; i < len; i++) {
    s->buf[s->n++] = p[i];
    if (s->n == 64) {
      rg_sha256_block(s->h, s->buf);
      s->n = 0;
    }
  }
  s->len += (rg_u64)len;
}

static void rg_sha256_final(rg_sha256* s, unsigned char out[32]) {
  rg_u64 bits = s->len * 8;
  unsigned char one = 0x80, zero = 0;
  rg_sha256_update(s, &one, 1);
  while (s->n != 56) rg_sha256_update(s, &zero, 1);
  for (int i = 7; i >= 0; i--) {
    unsigned char b = (unsigned char)(bits >> (8 * i));
    rg_sha256_update(s, &b, 1);
  }
  for (int i = 0; i < 8; i++) {
    out[4 * i] = (unsigned char)(s->h[i] >> 24);
    out[4 * i + 1] = (unsigned char)(s->h[i] >> 16);
    out[4 * i + 2] = (unsigned char)(s->h[i] >> 8);
    out[4 * i + 3] = (unsigned char)s->h[i];
  }
}

/* Trạng thái HMAC đã nạp sẵn khoá: chỉ cần chép h[] (8 số) cho mỗi vòng, rất nhanh. */
typedef struct {
  rg_u32 ih[8], oh[8];
} rg_hmac_key;

static void rg_hmac_setkey(rg_hmac_key* k, const unsigned char* key, int klen) {
  unsigned char kb[64], pad[64];
  rg_sha256 s;
  int i;
  for (i = 0; i < 64; i++) kb[i] = 0;
  if (klen > 64) {
    rg_sha256_init(&s);
    rg_sha256_update(&s, key, klen);
    rg_sha256_final(&s, kb);
  } else
    for (i = 0; i < klen; i++) kb[i] = key[i];
  for (i = 0; i < 64; i++) pad[i] = kb[i] ^ 0x36;
  rg_sha256_init(&s);
  rg_sha256_block(s.h, pad);
  for (i = 0; i < 8; i++) k->ih[i] = s.h[i];
  for (i = 0; i < 64; i++) pad[i] = kb[i] ^ 0x5c;
  rg_sha256_init(&s);
  rg_sha256_block(s.h, pad);
  for (i = 0; i < 8; i++) k->oh[i] = s.h[i];
}

static void rg_hmac(const rg_hmac_key* k, const unsigned char* msg, int mlen, unsigned char out[32]) {
  rg_sha256 s;
  unsigned char in[32];
  int i;
  rg_sha256_init(&s);
  for (i = 0; i < 8; i++) s.h[i] = k->ih[i];
  s.len = 64;
  rg_sha256_update(&s, msg, mlen);
  rg_sha256_final(&s, in);
  rg_sha256_init(&s);
  for (i = 0; i < 8; i++) s.h[i] = k->oh[i];
  s.len = 64;
  rg_sha256_update(&s, in, 32);
  rg_sha256_final(&s, out);
}

/* PBKDF2-HMAC-SHA256, một khối đầu ra (32 byte). salt tối đa 60 byte. */
static void rg_pbkdf2(const unsigned char* pw, int pwlen, const unsigned char* salt, int slen, rg_u32 iter,
                      unsigned char out[32]) {
  rg_hmac_key k;
  unsigned char m[64], u[32];
  int i;
  rg_u32 j;
  rg_hmac_setkey(&k, pw, pwlen);
  if (slen > 60) slen = 60;
  for (i = 0; i < slen; i++) m[i] = salt[i];
  m[slen] = 0; m[slen + 1] = 0; m[slen + 2] = 0; m[slen + 3] = 1;
  rg_hmac(&k, m, slen + 4, u);
  for (i = 0; i < 32; i++) out[i] = u[i];
  for (j = 1; j < iter; j++) {
    rg_hmac(&k, u, 32, u);
    for (i = 0; i < 32; i++) out[i] ^= u[i];
  }
}

static int rg_hexval(char c) {
  if (c >= '0' && c <= '9') return c - '0';
  if (c >= 'a' && c <= 'f') return c - 'a' + 10;
  if (c >= 'A' && c <= 'F') return c - 'A' + 10;
  return -1;
}
/* đọc tối đa max byte hex, dừng ở ký tự không phải hex; trả về số byte */
static int rg_unhex(const char** pp, unsigned char* out, int max) {
  const char* p = *pp;
  int n = 0;
  while (n < max) {
    int a = rg_hexval(p[0]), b = a >= 0 ? rg_hexval(p[1]) : -1;
    if (a < 0 || b < 0) break;
    out[n++] = (unsigned char)(a * 16 + b);
    p += 2;
  }
  *pp = p;
  return n;
}
/* so sánh thời gian hằng */
static int rg_ct_eq(const unsigned char* a, const unsigned char* b, int n) {
  unsigned char d = 0;
  for (int i = 0; i < n; i++) d |= a[i] ^ b[i];
  return d == 0;
}
/* ---------- SHA-1 + HMAC-SHA1 + TOTP (RFC 6238) - tương thích Aegis/Google Authenticator ---------- */
#define RG_ROL(x, n) (((x) << (n)) | ((x) >> (32 - (n))))
static void rg_sha1_block(rg_u32* h, const unsigned char* p) {
  rg_u32 w[80], a, b, c, d, e, f, k, t;
  int i;
  for (i = 0; i < 16; i++)
    w[i] = ((rg_u32)p[4 * i] << 24) | ((rg_u32)p[4 * i + 1] << 16) | ((rg_u32)p[4 * i + 2] << 8) | p[4 * i + 3];
  for (i = 16; i < 80; i++) w[i] = RG_ROL(w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16], 1);
  a = h[0]; b = h[1]; c = h[2]; d = h[3]; e = h[4];
  for (i = 0; i < 80; i++) {
    if (i < 20) { f = (b & c) | (~b & d); k = 0x5A827999; }
    else if (i < 40) { f = b ^ c ^ d; k = 0x6ED9EBA1; }
    else if (i < 60) { f = (b & c) | (b & d) | (c & d); k = 0x8F1BBCDC; }
    else { f = b ^ c ^ d; k = 0xCA62C1D6; }
    t = RG_ROL(a, 5) + f + e + k + w[i];
    e = d; d = c; c = RG_ROL(b, 30); b = a; a = t;
  }
  h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e;
}
/* SHA-1 một lần cho thông điệp <= 119 byte (đủ cho HMAC với khoá 64 + 8 byte bộ đếm hoặc 20 byte băm) */
static void rg_sha1_2blk(const unsigned char* pre64, const unsigned char* m, int mlen, unsigned char out[20]) {
  rg_u32 h[5] = {0x67452301, 0xEFCDAB89, 0x98BADCFE, 0x10325476, 0xC3D2E1F0};
  unsigned char b[64];
  int i;
  rg_u64 bits = (rg_u64)(64 + mlen) * 8;
  rg_sha1_block(h, pre64);
  for (i = 0; i < 64; i++) b[i] = 0;
  for (i = 0; i < mlen; i++) b[i] = m[i];
  b[mlen] = 0x80;
  for (i = 0; i < 8; i++) b[63 - i] = (unsigned char)(bits >> (8 * i));
  rg_sha1_block(h, b); /* mlen <= 55 */
  for (i = 0; i < 5; i++) {
    out[4 * i] = (unsigned char)(h[i] >> 24); out[4 * i + 1] = (unsigned char)(h[i] >> 16);
    out[4 * i + 2] = (unsigned char)(h[i] >> 8); out[4 * i + 3] = (unsigned char)h[i];
  }
}
/* HMAC-SHA1(key<=64, msg<=55) */
static void rg_hmac_sha1(const unsigned char* key, int klen, const unsigned char* msg, int mlen, unsigned char out[20]) {
  unsigned char pad[64], in[20];
  int i;
  for (i = 0; i < 64; i++) pad[i] = (i < klen ? key[i] : 0) ^ 0x36;
  rg_sha1_2blk(pad, msg, mlen, in);
  for (i = 0; i < 64; i++) pad[i] = (i < klen ? key[i] : 0) ^ 0x5c;
  rg_sha1_2blk(pad, in, 20, out);
}
/* Mã TOTP 6 số cho bước thời gian `step` (= unix_time / 30) */
static rg_u32 rg_totp(const unsigned char* key, int klen, rg_u64 step) {
  unsigned char m[8], h[20];
  int i, o;
  for (i = 7; i >= 0; i--) { m[i] = (unsigned char)step; step >>= 8; }
  rg_hmac_sha1(key, klen, m, 8, h);
  o = h[19] & 15;
  rg_u32 v = ((rg_u32)(h[o] & 0x7f) << 24) | ((rg_u32)h[o + 1] << 16) | ((rg_u32)h[o + 2] << 8) | h[o + 3];
  return v % 1000000;
}
#endif
