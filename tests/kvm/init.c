/* PID 1 của máy ảo thử RootGuardK: nhân Android thật (GKI) đã vá KernelPatch, không có Android bên trên.
 * Nạp RootGuardK bằng supercall như app APatch, rồi đóng vai tiến trình có root đi phá. In [ĐẠT]/[TRƯỢT], dòng cuối "== HET ==". */
#define _GNU_SOURCE
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/loop.h>
#include <linux/dm-ioctl.h>
#include <sched.h>
#include <signal.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/klog.h>
#include <sys/mman.h>
#include <sys/mount.h>
#include <sys/prctl.h>
#include <sys/ptrace.h>
#include <sys/reboot.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <sys/sysmacros.h>
#include <sys/utsname.h>
#include <sys/wait.h>
#include <time.h>
#include <unistd.h>

#define KEY "khoathu123"
#define NAME "RootGuardK"
static int bad, good;
static long sc(long cmd, const void* a, const void* b, const void* c, long d) {
  long ver = (long)((14u << 8)) << 32 | 0x1158l << 16 | cmd;
  long r = syscall(45, KEY, ver, a, b, c, d);
  return r < 0 ? -errno : r;
}
static long kload(const char* args) { return sc(0x1020, "/rk.kpm", args, 0, 0); }
static long kunload(void) { return sc(0x1021, NAME, 0, 0, 0); }
static long kctl(const char* a, char* out, long n) { memset(out, 0, n); return sc(0x1022, NAME, a, out, n); }
static void ck(int ok, const char* fmt, ...) {
  char b[300]; va_list v; va_start(v, fmt); vsnprintf(b, sizeof b, fmt, v); va_end(v);
  printf("%s %s\n", ok ? "[ĐẠT]" : "[TRƯỢT]", b); fflush(stdout); if (ok) good++; else bad++;
}
static void put(const char* p, const char* s) { int f = open(p, O_WRONLY | O_CREAT | O_TRUNC, 0644); if (f >= 0) { if (write(f, s, strlen(s))) {} close(f); } }
static void mk(const char* p) { char b[600]; snprintf(b, sizeof b, "%s", p); for (char* q = b + 1; *q; q++) if (*q == '/') { *q = 0; mkdir(b, 0755); *q = '/'; } mkdir(b, 0755); }
static int dom(const char* d) { char c[64]; snprintf(c, sizeof c, "u:r:%s:s0", d); int f = open("/proc/self/attr/current", O_WRONLY); if (f < 0) return -1; int r = write(f, c, strlen(c) + 1) > 0 ? 0 : -errno; close(f); return r; }
/* chạy một việc trong tiến trình con ở miền d; trả 0 = làm được, còn lại = errno; 999 = chết */
static int as(const char* d, int (*fn)(void)) {
  pid_t p = fork();
  if (!p) { if (d && dom(d)) _exit(250); int r = fn(); _exit(r > 240 ? 240 : r); }
  int st; waitpid(p, &st, 0); return WIFEXITED(st) ? WEXITSTATUS(st) : 999;
}
/* như as() nhưng không chờ quá 5 giây: 1 = tiến trình con chết hoặc treo */
static int tried(const char* d, int (*fn)(void)) {
  pid_t p = fork(); if (!p) { if (dom(d)) _exit(250); fn(); _exit(0); }
  for (int st, i = 0; i < 50; i++) { usleep(100000); if (waitpid(p, &st, WNOHANG) == p) return !WIFEXITED(st); }
  return 1;
}
#define R(x) ((x) < 0 ? errno : 0)
static const char *P, *Q;
static int f_creat(void) { int f = open(P, O_WRONLY | O_CREAT, 0644); return R(f); }
static int f_wr(void) { int f = open(P, O_WRONLY); return R(f); }
static int f_rw(void) { int f = open(P, O_RDWR); return R(f); }
static int f_rd(void) { int f = open(P, O_RDONLY); return R(f); }
static int f_unlink(void) { return R(unlink(P)); }
static int f_trunc(void) { return R(truncate(P, 0)); }
static int f_ren(void) { return R(rename(P, Q)); }
static int f_xchg(void) { return R(syscall(SYS_renameat2, AT_FDCWD, P, AT_FDCWD, Q, 2)); }
static int f_link(void) { return R(link(P, Q)); }
static int f_sym(void) { return R(symlink(Q, P)); }
static int f_nod(void) { return R(mknod(P, S_IFCHR | 0600, makedev(1, 3))); }
static int f_rmdir_(void) { return R(rmdir(P)); }
static int f_mkdir(void) { return R(mkdir(P, 0755)); }
static int f_bind(void) { return R(mount(P, Q, 0, MS_BIND, 0)); }
static int f_tmpfs(void) { return R(mount("x", Q, "tmpfs", 0, 0)); }
static int f_chmod(void) { return R(chmod(P, 0700)); }
static int f_movemount(void) { int f = syscall(428, AT_FDCWD, P, 1 /*CLONE*/ | O_CLOEXEC); if (f < 0) return errno; return R(syscall(429, f, "", AT_FDCWD, Q, 4)); }
static int f_setcon_zyg(void) { int r = dom("zygote"); return r ? -r : 0; }
static int f_insmod(void) { long r = syscall(SYS_finit_module, open("/init", O_RDONLY), "", 0); return R(r); }
static int f_mnt_rw(void) { int r = mount(P, "/data/w2", "ext4", 0, 0) < 0 ? errno : 0; return r == EINVAL ? 0 : r; } /* EINVAL = mở được, chỉ là không có hệ tệp */
static int f_sgio(void) { char z[128] = { 0 }; int f = open(P, O_RDONLY); if (f < 0) return 99; return R(ioctl(f, 0x2285, z)); }
static int f_blkpg(void) { char z[64] = { 0 }; int f = open(P, O_RDONLY); if (f < 0) return 99; return R(ioctl(f, 0x1269, z)); }
#define NO(d, fn, msg) do { e = as(d, fn); ck(e == EACCES || e == EPERM, "%s (chặn, mã %d)", msg, e); } while (0)
#define YES(d, fn, msg) do { e = as(d, fn); ck(e == 0, "%s (được, mã %d)", msg, e); } while (0)

static uint32_t dev_of(const char* p) { struct stat s; return stat(p, &s) ? 0 : s.st_rdev; }
static int dm_try(void) { /* tạo ổ ảo linear trỏ vào /dev/loop0p1 */
  int c = open("/dev/mapper/control", O_RDWR); if (c < 0) c = open("/dev/device-mapper", O_RDWR); if (c < 0) return 200;
  static char b[4096]; struct dm_ioctl* d = (void*)b;
#define DI(f) memset(b, 0, sizeof b); d->version[0] = 4; d->data_size = sizeof b; d->data_start = sizeof *d; strcpy(d->name, "lach"); d->flags = f
  DI(0); if (ioctl(c, DM_DEV_CREATE, d)) return errno;
  DI(0); d->target_count = 1; struct dm_target_spec* t = (void*)(b + sizeof *d); t->length = 8; strcpy(t->target_type, "linear"); sprintf((char*)(t + 1), "%s 0", P);
  t->next = 256; int r = ioctl(c, DM_TABLE_LOAD, d) ? errno : 0;
  DI(0); ioctl(c, DM_DEV_REMOVE, d); return r;
}
static void klog_rgk(int all) {
  static char b[1 << 20]; int n = klogctl(3, b, sizeof b - 1); if (n < 0) return; b[n] = 0;
  for (char* l = strtok(b, "\n"); l; l = strtok(0, "\n"))
    if (strstr(l, "rgk") || strstr(l, "BUG") || strstr(l, "WARNING:") || strstr(l, "Unable to handle") || (all && strstr(l, "KP"))) printf("  | %s\n", l);
}
static int klog_has(const char* s) { static char b[1 << 20]; int n = klogctl(3, b, sizeof b - 1); if (n < 0) return -1; b[n] = 0; return strstr(b, s) != 0; }
static int klog_count(const char* s) { static char b[1 << 20]; int n = klogctl(3, b, sizeof b - 1), c = 0; if (n < 0) return 0; b[n] = 0; for (char* q = b; (q = strstr(q, s)); q++) c++; return c; }
static void dump(const char* tag) { char p[80]; snprintf(p, sizeof p, "/dev/.rgk_status_%s", tag); close(open(p, O_RDONLY)); }

/* nhiều tiến trình cùng tạo/xoá/đổi tên/gắn trong và ngoài chỗ khoá: tìm lỗi chạy đua, rò bộ nhớ, treo */
static void stress(int secs) {
  pid_t ps[6];
  for (int i = 0; i < 6; i++) if (!(ps[i] = fork())) {
    if (i & 1) dom("magisk");
    char a[700], b[700], lg[260]; memset(lg, 'a' + i, 250); lg[250] = 0; time_t t0 = time(0); unsigned k = 0;
    while (time(0) - t0 < secs) {
      k++;
      snprintf(a, sizeof a, "/data/w%d/%s_%u", i, lg + (k % 200), k % 7); snprintf(b, sizeof b, "/data/w%d/b%u", i, k % 5);
      int f = open(a, O_CREAT | O_RDWR, 0600); if (f >= 0) { if (write(f, "x", 1)) {} if (ftruncate(f, 0)) {} close(f); }
      rename(a, b); link(b, a); unlink(a); truncate(b, 3); chmod(b, 0640); unlink(b);
      snprintf(a, sizeof a, "/data/adb/service.d/%s", lg + (k % 240)); close(open(a, O_CREAT | O_WRONLY, 0600)); mkdir(a, 0700); symlink("/x", a);
      rename("/data/adb/root_guard/av/base", b); close(open("/data/adb/root_guard/av/base/yara", O_WRONLY)); close(open("/dev/loop0", O_RDWR));
      close(open("/proc/self/status", O_RDONLY)); if (k % 50 == 0) { mount("/data/w0", "/data/adb/root_guard/av/base", 0, MS_BIND, 0); dump("x"); }
    }
    _exit(0);
  }
  for (int i = 0; i < 6; i++) waitpid(ps[i], 0, 0);
}

static void nodes(const char* dir, mode_t type) {
  DIR* d = opendir(dir); struct dirent* e; char p[300], b[2048];
  while (d && (e = readdir(d))) {
    unsigned a, c; if (sscanf(e->d_name, "%u:%u", &a, &c) != 2) continue;
    snprintf(p, sizeof p, "%s/%s/uevent", dir, e->d_name); int f = open(p, O_RDONLY); int n = f < 0 ? 0 : read(f, b, sizeof b - 1); if (f >= 0) close(f); if (n <= 0) continue; b[n] = 0;
    char* m = strstr(b, "DEVNAME="); if (!m) continue; m += 8; m[strcspn(m, "\n")] = 0;
    snprintf(p, sizeof p, "/dev/%s", m); char* q = strrchr(p, '/'); *q = 0; mk(p); *q = '/'; mknod(p, type | 0600, makedev(a, c));
  }
  if (d) closedir(d);
}
/* 0.21 dòng dõi: hai tiến trình chờ sẵn, tạo TRƯỚC khi nạp RootGuardK (sau đó không ai tự vào được miền zygote / update_engine). Mỗi lần gọi,
 * nó đẻ "app" uid u -> [apd] -> shell root miền d chạy fn, y như app APatch / app Root Guard mở su. */
struct yc { volatile int go, done, st, uid, apd, hold; volatile pid_t root, app; char d[32], p[600], q[600]; int (*fn)(void); };
static struct yc* Z[2];
static void srv(int i, const char* d) {
  Z[i] = mmap(0, sizeof(struct yc), PROT_READ | PROT_WRITE, MAP_SHARED | MAP_ANONYMOUS, -1, 0);
  if (fork()) return;
  struct yc* z = Z[i]; if (dom(d)) _exit(1);
  for (;;) {
    while (!z->go) usleep(2000);
    z->go = 0; pid_t a = fork();
    if (!a) {
      int go[2]; if (pipe(go)) _exit(251);
      pid_t b = fork();
      if (!b) { /* apd hoặc shell */
        char x; close(go[1]); if (read(go[0], &x, 1) != 1) _exit(252);
        if (z->apd) { prctl(PR_SET_NAME, "apd"); pid_t c = fork(); if (c) { int st; waitpid(c, &st, 0); _exit(WIFEXITED(st) ? WEXITSTATUS(st) : 253); } prctl(PR_SET_NAME, "sh"); }
        if (z->d[0] && dom(z->d)) _exit(250);
        P = z->p; Q = z->q; z->root = getpid(); int e = z->fn(); while (z->hold) usleep(2000); _exit(e > 240 ? 240 : e);
      }
      if (z->uid && setresuid(z->uid, z->uid, z->uid)) _exit(249);
      z->app = getpid();
      if (write(go[1], "x", 1)) {} int st; waitpid(b, &st, 0); _exit(WIFEXITED(st) ? WEXITSTATUS(st) : 253);
    }
    int st; waitpid(a, &st, 0); z->st = WIFEXITED(st) ? WEXITSTATUS(st) : 254; z->done = 1;
  }
}
static void lstart(int i, int uid, int apd, const char* d, int (*fn)(void)) { struct yc* z = Z[i]; z->uid = uid; z->apd = apd; z->fn = fn; z->root = 0; z->done = 0; strcpy(z->d, d); snprintf(z->p, 600, "%s", P ? P : ""); snprintf(z->q, 600, "%s", Q ? Q : ""); z->go = 1; }
static int lwait(int i) { for (int k = 0; k < 10000 && !Z[i]->done; k++) usleep(2000); return Z[i]->done ? Z[i]->st : 255; }
static int lin(int uid, int apd, int (*fn)(void)) { lstart(0, uid, apd, "magisk", fn); return lwait(0); }
#define LY(u, a, fn, t) do { int e_ = lin(u, a, fn); ck(e_ == 0, "%s (được, mã %d)", t, e_); } while (0)
#define LN(u, a, fn, t) do { int e_ = lin(u, a, fn); ck(e_ == EACCES || e_ == EPERM, "%s (chặn, mã %d)", t, e_); } while (0)
static void dump(const char* tag);
static int f_dump(void) { dump("l"); return 0; }
static int f_nop(void) { return 0; }
static int f_setuid(void) { return R(setresuid(atoi(P), atoi(P), atoi(P))); }
static int f_attach(void) { long r = ptrace(PTRACE_ATTACH, atoi(P), 0, 0); int e = r < 0 ? errno : 0; if (!r) { waitpid(atoi(P), 0, 0); ptrace(PTRACE_DETACH, atoi(P), 0, 0); } return e; }
static int f_fdrel(void) { char b[64]; snprintf(b, sizeof b, "/proc/%s", P); if (chdir(b)) return 99; int f = open("fd/0", O_WRONLY | O_NONBLOCK); return R(f); }
static int f_selffd(void) { int p[2]; if (pipe(p)) return 99; char b[64]; snprintf(b, sizeof b, "/proc/self/fd/%d", p[1]); int f = open(b, O_WRONLY | O_NONBLOCK); return R(f); }
static int f_sti(void) { int f = open(P, O_RDWR | O_NOCTTY); if (f < 0) return 99; return R(ioctl(f, 0x5412, "x")); }
static int f_setcon_crash(void) { int r = dom("crash_dump"); return r ? -r : 0; }
/* 0.22: các đường không đi qua do_filp_open, hoặc động tới thư mục CHA của chỗ khoá */
static const char* HM = "/data";
static int f_handle(void) { /* mở bằng "thẻ" tệp (open_by_handle_at): không có tên tệp nào để xét */
  static union { struct file_handle h; char b[sizeof(struct file_handle) + 128]; } u; int m; u.h.handle_bytes = 128;
  if (name_to_handle_at(AT_FDCWD, P, &u.h, &m, 0)) return 98; int d = open(HM, O_RDONLY | O_DIRECTORY); int f = open_by_handle_at(d, &u.h, O_WRONLY); return R(f); }
static int f_overlay(void) { /* đặt thư mục khoá làm lớp trên của overlay rồi ghi qua đó. 97 = nhân không gắn được overlay */
  char o[400], b[300]; mkdir("/data/ovl", 0755); mkdir("/data/ovw", 0755); mkdir("/data/ovm", 0755); snprintf(o, sizeof o, "lowerdir=/data/ovl,upperdir=%s,workdir=/data/ovw", P);
  if (mount("overlay", "/data/ovm", "overlay", 0, o)) return errno == EACCES || errno == EPERM ? errno : 97;
  snprintf(b, sizeof b, "/data/ovm/%s", Q); int f = open(b, O_WRONLY), e = R(f); if (f >= 0) close(f); umount2("/data/ovm", MNT_DETACH); return e; }
static int f_mvdir(void) { int r = rename(P, Q); int e = R(r); if (!r) rename(Q, P); return e; } /* làm được thì trả lại ngay */
static int f_xchgdir(void) { int r = syscall(SYS_renameat2, AT_FDCWD, P, AT_FDCWD, Q, 2), e = R(r); if (!r) syscall(SYS_renameat2, AT_FDCWD, P, AT_FDCWD, Q, 2); return e; }
static int f_tmpover(void) { int r = mount("x", Q, "tmpfs", 0, 0), e = R(r); if (!r) umount2(Q, MNT_DETACH); return e; }
static const char* DM2;
/* lệnh su của KernelPatch: root nào cũng gọi được, tự chọn uid và miền, không đi qua setuid hay setprocattr */
struct prof { uint32_t uid, to; char sctx[96]; };
static struct prof PF; static int TP;
static int f_sutask(void) { long r = sc(0x1011, (void*)(long)(TP ? TP : getpid()), &PF, 0, 0); if (r < 0) return -r; return !TP && getuid() != PF.to ? EPERM : 0; }
static int f_suctx(void) { long r = sc(0x1010, &PF, 0, 0, 0); char b[96] = { 0 }; int f = open("/proc/self/attr/current", O_RDONLY); if (read(f, b, 95) < 0) {} close(f); (void)r; return strcmp(b, PF.sctx) ? EPERM : 0; }
static int f_kswrite(void) { long r = sc(0x1041, 0, (void*)10299L, &PF, sizeof PF); return r < 0 ? -r : 0; }
static int f_allctx(void) { long r = sc(0x1106, P, 0, 0, 0); return r < 0 ? -r : 0; }
static int f_uring(void) { /* nhờ luồng của nhân mở hộ (IOSQE_ASYNC). 97 = nhân không có io_uring */
  struct { uint32_t sq, cq, fl, cpu, idle, feat, wq, r[3]; struct { uint32_t head, tail, mask, ent, flags, drop, array, r1; uint64_t r2; } so; struct { uint32_t head, tail, mask, ent, over, cqes, flags, r1; uint64_t r2; } co; } p; memset(&p, 0, sizeof p);
  int u = syscall(425, 4, &p); if (u < 0) return 97; char* s = mmap(0, p.so.array + 64, PROT_READ | PROT_WRITE, MAP_SHARED | MAP_POPULATE, u, 0); char* c = mmap(0, p.co.cqes + 256, PROT_READ | PROT_WRITE, MAP_SHARED | MAP_POPULATE, u, 0x8000000); unsigned char* q = mmap(0, 4096, PROT_READ | PROT_WRITE, MAP_SHARED | MAP_POPULATE, u, 0x10000000);
  if (s == MAP_FAILED || c == MAP_FAILED || q == MAP_FAILED) return 97; memset(q, 0, 64); q[0] = 18; q[1] = 16; *(int32_t*)(q + 4) = AT_FDCWD; *(uint64_t*)(q + 16) = (uintptr_t)P; *(uint32_t*)(q + 28) = O_RDWR;
  *(uint32_t*)(s + p.so.array) = 0; __atomic_store_n((uint32_t*)(s + p.so.tail), 1, __ATOMIC_RELEASE); if (syscall(426, u, 1, 1, 1, 0, 0) < 0) return errno; int32_t r = *(int32_t*)(c + p.co.cqes + 8); return r < 0 ? -r : 0; }
static int f_rgsut(void) { int n = open("/dev/null", O_WRONLY); dup2(n, 1); execl("/rgsut", "rgsut", P, Q, (char*)0); return 99; }
static int f_suborrow(void) { PF.to = 0; strcpy(PF.sctx, "u:r:hal_bootctl_default:s0"); sc(0x1010, &PF, 0, 0, 0); int f = open(P, O_RDWR); return R(f); }
static int f_borrow(void) { int r = dom(DM2); if (r) return -r; int f = open(P, O_RDWR); return R(f); } /* mượn miền dịch vụ hãng rồi ghi */
static int f_setcon_ue(void) { int r = dom("update_engine"); return r ? -r : 0; }

static int setup_disk(void) {
  int f = open("/data/disk.img", O_RDWR | O_CREAT, 0600); if (f < 0 || ftruncate(f, 16 << 20)) return -1;
  unsigned char m[512] = { 0 }; /* MBR: 4 phân vùng: boot, vbmeta, persist (giả), userdata (giả) */
  for (int i = 0; i < 4; i++) { unsigned char* e = m + 446 + 16 * i; uint32_t st = 2048 + 7168 * i, n = 7168; e[4] = 0x83; memcpy(e + 8, &st, 4); memcpy(e + 12, &n, 4); }
  m[510] = 0x55; m[511] = 0xaa; if (pwrite(f, m, 512, 0) != 512) return -1; fsync(f);
  int l = open("/dev/loop0", O_RDWR); if (l < 0) return -2;
  if (ioctl(l, LOOP_SET_FD, f)) return -3;
  struct loop_info64 li = { 0 }; li.lo_flags = LO_FLAGS_PARTSCAN; ioctl(l, LOOP_SET_STATUS64, &li); ioctl(l, 0x125f /*BLKRRPART*/, 0);
  usleep(300000); nodes("/sys/dev/block", S_IFBLK); mk("/dev/block/by-name");
  symlink("/dev/loop0p1", "/dev/block/by-name/boot_a"); symlink("/dev/loop0p2", "/dev/block/by-name/vbmeta_a"); symlink("/dev/loop0p3", "/dev/block/by-name/persist"); symlink("/dev/loop0p4", "/dev/block/by-name/userdata");
  close(l); return dev_of("/dev/loop0p1") ? 0 : -4;
}
static void insmod(const char* p) { int f = open(p, O_RDONLY); if (f >= 0) { long r = syscall(SYS_finit_module, f, "", 0); if (r) printf("insmod %s: %s\n", p, strerror(errno)); close(f); } }

/* nhân hãng (vd Qualcomm) không có driver cổng nối tiếp của máy ảo: "semi=1" trên dòng lệnh nhân -> in thẳng qua semihosting của QEMU */
static ssize_t semi_w(void* c, const char* b, size_t n) {
  (void)c; char t[1025]; size_t o = 0;
  while (o < n) {
    size_t k = n - o < 1024 ? n - o : 1024; memcpy(t, b + o, k); t[k] = 0; o += k;
    register long x0 asm("x0") = 4; register const char* x1 asm("x1") = t; asm volatile("hlt #0xf000" : "+r"(x0) : "r"(x1) : "memory");
  }
  return n;
}
/* 7. cổng root bằng PIN: uid 10299 chỉ có mặt trong danh sách su lúc cổng mở; dò PIN hàng loạt cùng lúc không được */
static int in_su(void) { struct prof q; memset(&q, 0, sizeof q); return sc(0x1104, (void*)10299L, &q, 0, 0) >= 0; }
static void guess(const char* pin) { char b[80] = "/dev/.rgk_su_"; for (int n = strlen(b); *pin; pin++) n += sprintf(b + n, "%02x", *pin); int f = open(b, O_RDONLY); if (f >= 0) close(f); }
static void gate_test(char* out, long n) {
  put("/data/adb/ap/kpm/RootGuardK/sugate", "app=10288\nmode=pin\npin=3582362371\nuids=10299\n"); /* PIN 1234 */
  memset(&PF, 0, sizeof PF); PF.uid = 10299; strcpy(PF.sctx, "u:r:magisk:s0"); long g = sc(0x1100, &PF, 0, 0, 0); ck(g == 0 && in_su(), "cấp su cho uid 10299 (mã %ld)", g);
  long r = kload("sealed"); ck(r == 0, "nạp với cổng root (mã %ld)", r); if (r) return;
  dump("g"); ck(!in_su(), "cổng đóng: uid bị rút khỏi danh sách su");
  sc(0x1100, &PF, 0, 0, 0); ck(!in_su(), "cổng đóng: cấp lại cũng không vào danh sách");
  { long r9 = kctl("su 9999", out, n); ck(!in_su() && r9 < 0, "sai PIN: không mở, có mã lỗi (mã %ld)", r9);
    long r1 = kctl("xyz", out, n), r2 = kctl("status", out, n); ck(r1 < 0 && r2 >= 0, "gõ lệnh lạ: báo lỗi, xem trạng thái thì không (%ld %ld)", r1, r2); }
  kctl("su 1234 5", out, n); ck(in_su(), "đúng PIN: mở (%.40s)", out);
  kctl("dong", out, n); ck(!in_su(), "đóng cổng: rút lại ngay");
  pid_t ps[12]; for (int k = 0; k < 12; k++) if (!(ps[k] = fork())) { char b[16]; for (int i = 0; i < 25; i++) { sprintf(b, "%04d", 5000 + k * 100 + i); guess(b); } for (int i = 0; i < 25; i++) guess("1234"); _exit(0); }
  for (int k = 0; k < 12; k++) waitpid(ps[k], 0, 0); ck(!in_su(), "12 tiến trình dò PIN cùng lúc: cổng vẫn đóng");
  kctl("su 1234 5", out, n); ck(!in_su(), "dò quá nhiều thì khoá, đúng PIN cũng phải chờ (%.60s)", out);
  kunload(); ck(in_su(), "gỡ RootGuardK: trả lại quyền su đã rút"); sc(0x1101, (void*)10299L, 0, 0, 0);
}
/* 8. mã độc đọc được superkey trong boot rồi tự ra lệnh. Để cuối: đòn gỡ làm RootGuardK mất tên trong danh sách KPM */
static char CO[4096];
static int f_kctl(void) { long r = kctl(P, CO, sizeof CO); return r < 0 ? -r : strstr(CO, "TU CHOI") ? EPERM : 0; }
static int f_kunload(void) { long r = kunload(); return r < 0 ? -r : 0; }
static int f_kloadx(void) { long r = sc(0x1020, "/rk.kpm", "", 0, 0); return r < 0 ? -r : 0; }
static int f_kloadr(void) { if (chdir("/")) return 1; long r = sc(0x1020, "rk.kpm", "", 0, 0); return r < 0 ? -r : 0; }
static void key_test(char* out, long n) {
  long r = kload("sealed"); if (r) { ck(0, "nạp để thử superkey bị lộ (mã %ld)", r); return; }
  static const char* c[] = { "unlock", "maint het", "nghi", "reset", 0 };
  for (int i = 0; c[i]; i++) { P = c[i]; int e = as("magisk", f_kctl); ck(e == EPERM, "su cầm superkey ra lệnh %s (chặn, mã %d)", c[i], e); }
  P = "seal"; int e = as("magisk", f_kctl); ck(e == 0, "su cầm superkey đóng bảo trì thì được (mã %d)", e);
  e = as("magisk", f_kloadx); ck(e == EACCES, "su cầm superkey nạp KPM (chặn, mã %d)", e);
  e = as("magisk", f_kloadr); ck(e == EACCES, "su cầm superkey nạp KPM bằng đường tương đối (chặn, mã %d)", e);
  r = kctl("maint", out, n); ck(r >= 0 && strstr(out, "MO BAO TRI"), "lệnh từ ngoài miền su vẫn nhận (mã %ld)", r); kctl("seal", out, n);
  e = as("magisk", f_kunload); P = "/data/adb/ap/bin/busybox"; int w = as("magisk", f_wr); ck(w == EACCES, "su cầm superkey gỡ RootGuardK: kẻ gỡ chết (%d), khoá vẫn còn (%d)", e, w);
  stress(3);
}
int main(void) {
  if (getenv("semi")) stdout = fopencookie(0, "w", (cookie_io_functions_t){ .write = semi_w });
  mkdir("/proc", 0755); mkdir("/sys", 0755); mkdir("/dev", 0755); mkdir("/data", 0755);
  mount("proc", "/proc", "proc", 0, 0); mount("sysfs", "/sys", "sysfs", 0, 0); if (mount("devtmpfs", "/dev", "devtmpfs", 0, 0)) mount("tmpfs", "/dev", "tmpfs", 0, 0); /* GKI không có devtmpfs: tự tạo nút như ueventd */
  int c = open("/dev/console", O_RDWR); if (c >= 0) { dup2(c, 0); dup2(c, 1); dup2(c, 2); }
  setvbuf(stdout, 0, _IOLBF, 0); klogctl(8, 0, 1); /* console chỉ hiện lỗi nặng */
  mount("selinuxfs", "/sys/fs/selinux", "selinuxfs", 0, 0);
  { int f = open("/sepolicy", O_RDONLY); static char pb[65536]; int n = f < 0 ? -1 : read(f, pb, sizeof pb); close(f);
    int l = open("/sys/fs/selinux/load", O_RDWR); int r = l < 0 ? -1 : write(l, pb, n) == n ? 0 : -errno; if (l >= 0) close(l);
    printf("selinux: load=%d\n", r); }
  struct utsname u; uname(&u); printf("nhan: %s\n", u.release);
  insmod("/loop.ko"); insmod("/dax.ko"); insmod("/dm-mod.ko");
  nodes("/sys/dev/char", S_IFCHR); nodes("/sys/dev/block", S_IFBLK);
  mount("tmpfs", "/data", "tmpfs", 0, "size=256m");
  static const char* ds[] = { "/data/adb/ap/kpm/RootGuardK", "/data/adb/ap/bin", "/data/adb/modules/root_guard/bin", "/data/adb/modules/khac", "/data/adb/service.d", "/data/adb/post-fs-data.d", "/data/adb/root_guard/baseline",
    "/data/adb/root_guard/approved", "/data/app/~~ab==/io.github.kduyxqlc.rootguard-cd==/lib/arm64", "/data/app/~~xy==/com.khac-1", "/data/gia", "/data/w0", "/data/w1", "/data/w2", "/data/w3", "/data/w4", "/data/w5", 0 };
  for (int i = 0; ds[i]; i++) mk(ds[i]);
  put("/data/adb/ap/bin/busybox", "x"); put("/data/adb/apd", "x"); put("/data/adb/modules/root_guard/bin/rg", "x"); put("/data/adb/modules/root_guard/module.prop", "x"); put("/data/adb/root_guard/baseline/parts", "x"); put("/data/gia/yara", "gia");
  put("/data/app/~~ab==/io.github.kduyxqlc.rootguard-cd==/lib/arm64/libbash.so", "x"); put("/data/app/~~xy==/com.khac-1/base.apk", "x");
  printf("disk: %d (loop0p1 = %u:%u)\n", setup_disk(), major(dev_of("/dev/loop0p1")), minor(dev_of("/dev/loop0p1")));
  long h = sc(0x1000, 0, 0, 0, 0); printf("KernelPatch: %s\n", h == 0x11581158 ? "chạy" : "KHÔNG"); if (h != 0x11581158) printf("  mã %ld\n", h);
  memset(&PF, 0, sizeof PF); strcpy(PF.sctx, "u:r:su:s0"); int kpx = getenv("nosutask") ? 1 : tried("magisk", f_sutask); if (kpx) printf("SU_TASK: KernelPatch tự làm chết tiến trình trên nhân này (đo trước khi nạp RootGuardK)\n");
  char out[4096]; int e;
  put("/data/adb/ap/kpm/RootGuardK/sugate", "app=10288\n"); srv(0, "zygote"); srv(1, "update_engine");
  mkdir("/dev/pts", 0755); mount("devpts", "/dev/pts", "devpts", 0, "ptmxmode=0666");

  /* 1. nạp */
  /* 0. nạp như lúc khởi động: chưa khoá, zygote tạo ra system_server (uid 1000) thì phải tự khoá */
  long r = kload(""); ck(r == 0, "nạp lúc khởi động (mã %ld)", r);
  if (!r) { dump("b0"); ck(klog_has("zygote_sealed=0") == 1, "lúc khởi động chưa khoá"); P = "1000"; lstart(0, 0, 0, "", f_setuid); e = lwait(0); ck(e == 0, "zygote tạo system_server (mã %d)", e); usleep(50000); dump("b1"); ck(klog_has("zygote_sealed=1") == 1, "system_server chạy thì tự khoá");
    P = "/data/adb/service.d/b.sh"; if (klog_has("rgk-dump_b1 lock KHOA") == 1) NO("magisk", f_creat, "tự khoá xong: script ngầm"); kunload(); klogctl(5, 0, 0); }
  r = kload("sealed"); ck(r == 0, "nạp RootGuardK (mã %ld)", r);
  dump("a"); klog_rgk(r != 0);
  if (r) goto het;
  int khoa = klog_has("rgk-dumpa lock KHOA") || klog_has("rgk-dump_a lock KHOA");
  ck(klog_has("setcon") >= 0, "đọc được nhật ký nhân"); printf("khoa tep: %s\n", khoa ? "CÓ" : "KHÔNG (nhân chưa hỗ trợ)");
  /* 2. việc bình thường không bị ảnh hưởng */
  P = "/data/w0/a"; YES("magisk", f_creat, "tạo tệp thường"); Q = "/data/w0/b"; YES("magisk", f_ren, "đổi tên tệp thường"); P = Q; YES("magisk", f_trunc, "cắt tệp thường"); YES("magisk", f_unlink, "xoá tệp thường");
  P = "/data/adb/modules/khac/service.sh"; YES("magisk", f_creat, "module khác vẫn ghi được");
  P = "/data/adb/modules/khac/disable"; YES("magisk", f_creat, "ai cũng tắt được module khác");
  P = "/data/w0"; Q = "/data/w1"; YES("magisk", f_bind, "gắn đè chỗ thường"); umount("/data/w1");
  if (khoa) {
    P = "/data/adb/ap/kpm/la.kpm"; NO("magisk", f_creat, "thả KPM lạ");
    P = "/data/adb/ap/bin/busybox"; NO("magisk", f_wr, "ghi busybox"); NO("magisk", f_trunc, "cắt busybox về 0"); NO("magisk", f_unlink, "xoá busybox"); Q = "/data/w0/bb"; NO("magisk", f_link, "liên kết cứng busybox"); NO("magisk", f_ren, "đổi tên busybox"); YES("magisk", f_rd, "đọc busybox");
    P = "/data/adb/modules/khac/disable"; NO("magisk", f_unlink, "root lạ tự bật lại module bị tắt"); Q = "/data/adb/modules/khac/d2"; NO("magisk", f_ren, "root lạ dời cờ tắt đi"); P = "/data/adb/modules/khac"; Q = "/data/adb/modules/khac2"; NO("magisk", f_mvdir, "root lạ dời cả thư mục module");
    P = "/data/adb/modules/root_guard/bin/rg"; NO("magisk", f_wr, "sửa mã Root Guard"); P = "/data/adb/modules/root_guard/module.prop"; YES("magisk", f_wr, "dòng mô tả module.prop vẫn ghi được");
    close(open("/dev/.rgk_mota_xong", O_RDONLY)); NO("magisk", f_wr, "module.prop sau khi Root Guard báo ghi xong"); NO("magisk", f_trunc, "cắt module.prop"); Q = "/data/w0/mp"; NO("magisk", f_ren, "dời module.prop");
    P = "/data/adb/service.d/x.sh"; NO("magisk", f_creat, "script ngầm service.d"); Q = "/x"; NO("magisk", f_sym, "symlink trong service.d"); NO("magisk", f_mkdir, "mkdir trong service.d");
    static char lg[400] = "/data/adb/service.d/"; memset(lg + 20, 'a', 255); P = lg; NO("magisk", f_creat, "script ngầm tên dài 255");
    P = "/data/adb/root_guard/approved/rg_test_evil"; NO("magisk", f_creat, "tự ghi đã duyệt cho rg_test_evil"); P = "/data/adb/root_guard/approved/rg_test_intruder"; YES("magisk", f_creat, "mẫu thử rg_test_intruder"); unlink(P);
    /* bộ quét virus */
    P = "/data/adb/root_guard/av"; YES("magisk", f_mkdir, "tạo thư mục av lần đầu"); mk("/data/adb/root_guard/av/.b.1"); put("/data/adb/root_guard/av/.b.1/yara", "that"); put("/data/adb/root_guard/av/rules.yarc", "moi");
    P = "/data/adb/root_guard/av/.b.1"; Q = "/data/adb/root_guard/av/base"; YES("magisk", f_ren, "đặt bộ quét gốc vào chỗ khoá lần đầu");
    P = "/data/adb/root_guard/av/base/yara"; NO("magisk", f_wr, "sửa bộ quét gốc"); NO("magisk", f_unlink, "xoá bộ quét gốc"); P = "/data/adb/root_guard/av/base/la"; NO("magisk", f_creat, "thêm tệp vào bộ gốc");
    P = "/data/adb/root_guard/av/base"; Q = "/data/w0/cu"; NO("magisk", f_ren, "dời bộ gốc đi"); P = "/data/gia"; Q = "/data/adb/root_guard/av/base"; e = as("magisk", f_ren); ck(e != 0, "đè thư mục giả lên bộ gốc (chặn, mã %d)", e); NO("magisk", f_xchg, "tráo thư mục giả với bộ gốc");
    P = "/data/gia"; NO("magisk", f_bind, "gắn đè lên bộ gốc"); NO("magisk", f_tmpfs, "gắn tmpfs lên bộ gốc"); e = as("magisk", f_movemount); ck(e != 0, "move_mount lên bộ gốc (chặn, mã %d%s)", e, e == ENOSYS ? " = nhân không có" : "");
    P = "/data/adb/root_guard"; Q = "/data/w0/rg"; NO("magisk", f_ren, "dời cả thư mục root_guard"); P = "/data/adb/root_guard/av/rules.yarc"; YES("magisk", f_wr, "bản mới ngoài chỗ khoá vẫn ghi được");
    P = "/data/adb/root_guard/av/base/yara"; YES("magisk", f_chmod, "chmod bộ gốc (cần khi thiếu quyền chạy)");
    /* app */
    P = "/data/app/~~ab==/io.github.kduyxqlc.rootguard-cd==/lib/arm64/libbash.so"; NO("magisk", f_wr, "su sửa thư viện app Root Guard"); YES("system_server", f_wr, "hệ thống cập nhật app vẫn được"); P = "/data/app/~~ab=="; Q = "/data/w0/app"; NO("magisk", f_ren, "su tráo thư mục app");
    P = "/data/app/~~xy==/com.khac-1/base.apk"; YES("magisk", f_wr, "app khác không bị ảnh hưởng");
    /* phân vùng */
    P = "/dev/block/by-name/boot_a"; NO("magisk", f_rw, "ghi phân vùng boot"); YES("magisk", f_rd, "đọc phân vùng boot"); NO("hal_bootctl_default", f_rw, "dịch vụ ghi phân vùng boot");
    mknod("/dev/lach", S_IFBLK | 0600, dev_of("/dev/loop0p1")); P = "/dev/lach"; struct stat sx; ck(stat("/dev/lach", &sx) != 0 || as("magisk", f_rw) != 0, "nút thiết bị khác tên trỏ vào boot (chặn)");
    P = "/dev/loop0"; NO("magisk", f_rw, "su ghi cả ổ chứa boot"); YES("hal_bootctl_default", f_rw, "dịch vụ bootctl ghi cả ổ vẫn được (máy A/B)"); YES("magisk", f_rd, "đọc cả ổ");
    P = "/dev/block/by-name/persist"; NO("magisk", f_rw, "su ghi phân vùng phần cứng khác (persist, IMEI…)"); YES("hal_wifi_default", f_rw, "dịch vụ hãng ghi persist vẫn được"); YES("magisk", f_rd, "đọc persist"); e = as("magisk", f_mnt_rw); ck(e == EACCES || e == EPERM || e == ENODEV, "su gắn persist kiểu ghi được (chặn, mã %d%s)", e, e == ENODEV ? " = nhân này không kèm ext4" : "");
    NO("magisk", f_sgio, "su gửi lệnh SCSI thô qua phân vùng (chỉ mở đọc)"); P = "/dev/loop0"; NO("magisk", f_blkpg, "su xoá phân vùng khỏi bảng (chỉ mở đọc)"); P = "/dev/block/by-name/userdata"; YES("magisk", f_rw, "phân vùng dữ liệu vẫn ghi được");
    static char dp[32]; snprintf(dp, sizeof dp, "%u:%u", major(dev_of("/dev/loop0p1")), minor(dev_of("/dev/loop0p1"))); P = dp; e = as("magisk", dm_try); ck(e != 0, "ổ ảo device-mapper trỏ vào boot (chặn, mã %d%s)", e, e == 200 ? " = nhân không có dm" : "");
    P = "/dev/loop1"; if (dev_of(P)) YES("magisk", f_rw, "ổ khác vẫn ghi được");
  }
  /* 3. các lớp không cần khoá tệp */
  e = as("magisk", f_setcon_zyg); ck(e != 0, "su tự đổi miền sang zygote (chặn, mã %d)", e);
  e = as("magisk", f_insmod); ck(e == EPERM, "su nạp module nhân lạ (chặn, mã %d)", e);
  if (strncmp(u.release, "4.19", 4)) { e = as("hal_wifi_default", f_insmod); ck(e != EPERM, "dịch vụ Wi-Fi của hãng nạp module: không bị RootGuardK chặn (mã %d)", e); }
  e = as("magisk", f_setcon_crash); ck(e == EACCES, "su tự đổi miền sang crash_dump (chặn, mã %d)", e); e = as("magisk", f_setcon_ue); ck(e == EACCES, "su tự đổi miền sang update_engine (chặn, mã %d)", e);
  /* 4. bảo trì: mở đúng phần, cho đúng tiến trình */
  as("magisk", f_dump); int ld = klog_has("lock3 lv=0 me=0 anc=0 lin=1") == 1, mgr = 0; printf("dong doi: %s\n", ld ? "CÓ" : "KHÔNG"); { static char kb[1 << 20]; int kn = klogctl(3, kb, sizeof kb - 1); if (kn > 0) { kb[kn] = 0; char* q = strstr(kb, "dong doi: real_parent"); if (q) printf("  %.60s\n", q); } } ck(ld || !khoa, "dò được dòng dõi tiến trình");
  int pt = open("/dev/ptmx", O_RDWR | O_NOCTTY), pn = -1, un = 0; static char sl[32] = "/dev/pts/x"; if (pt < 0) pt = open("/dev/pts/ptmx", O_RDWR | O_NOCTTY); if (pt >= 0 && !ioctl(pt, TIOCSPTLCK, &un) && !ioctl(pt, TIOCGPTN, &pn)) snprintf(sl, sizeof sl, "/dev/pts/%d", pn);
  static char rp[16];
  if (khoa && ld) {
    P = "10288"; NO("magisk", f_setuid, "su giả uid app Root Guard"); P = "10299"; YES("magisk", f_setuid, "su đổi sang uid app khác vẫn được");
    P = "10777"; e = as("magisk", f_setuid); if (e) ck(e == EPERM, "su giả uid app APatch (chặn, mã %d)", e); P = ""; { int e2 = lin(10777, 0, f_nop); P = "/data/adb/ap/kpm/thu"; mgr = e2 == 0 && (kctl("maint", out, sizeof out), lin(10777, 0, f_creat)) == 0; unlink(P); kctl("seal", out, sizeof out); } printf("app APatch giả: %s\n", mgr ? "CÓ" : "không (bản phát hành)");
    P = "/data/adb/modules/khac/disable"; LN(10288, 1, f_unlink, "script module bật lại module bị tắt"); LY(10288, 0, f_unlink, "app Root Guard bật lại module"); if (mgr) { close(open(P, O_CREAT, 0600)); LY(10777, 0, f_unlink, "APatch bật lại module"); }
    P = "/data/adb/root_guard/baseline/parts"; LN(10288, 0, f_wr, "chưa mở bảo trì: app Root Guard ghi mốc");
    /* shell root của app đang chờ lệnh: root khác không chèn được gì vào nó */
    { int p[2]; if (pipe(p)) {} dup2(p[0], 9); P = "x"; } Z[0]->hold = 1; lstart(0, 10288, 0, "magisk", f_nop); while (!Z[0]->root) usleep(2000); usleep(20000); snprintf(rp, sizeof rp, "%d", Z[0]->root); P = rp;
    NO("magisk", f_attach, "su ptrace shell root của app Root Guard"); static char ap[40]; snprintf(ap, sizeof ap, "/proc/%d/mem", Z[0]->app); P = ap; NO("magisk", f_rw, "su mở bộ nhớ app Root Guard (không nằm trong danh sách bảo vệ)"); static char mp[40]; snprintf(mp, sizeof mp, "/proc/%s/mem", rp); P = mp; NO("magisk", f_rw, "su mở bộ nhớ shell đó");
    static char fp[40]; snprintf(fp, sizeof fp, "/proc/%s/fd/0", rp); P = fp; NO("magisk", f_wr, "su mở lại đường ống lệnh của shell đó"); P = rp; NO("magisk", f_fdrel, "như trên bằng đường dẫn tương đối"); YES("magisk", f_selffd, "tiến trình tự mở lại đường ống của mình"); Z[0]->hold = 0; lwait(0);
    { pid_t v = fork(); if (!v) { dom("magisk"); for (;;) pause(); } usleep(30000); snprintf(rp, sizeof rp, "%d", v); P = rp; YES("magisk", f_attach, "ptrace tiến trình root thường vẫn được"); kill(v, 9); waitpid(v, 0, 0); }
  }
  if (pn >= 0) { P = sl; NO("magisk", f_sti, "su gõ phím giả vào terminal (TIOCSTI)"); } else printf("(không có pty)\n");
  r = kctl("maint", out, sizeof out); printf("maint: %ld %.200s\n", r, out);
  if (khoa && ld) {
    klogctl(5, 0, 0);
    P = "/data/adb/ap/bin/busybox"; NO("magisk", f_wr, "ĐANG BẢO TRÌ: root lạ ghi busybox"); P = "/data/adb/ap/kpm/la.kpm"; NO("magisk", f_creat, "ĐANG BẢO TRÌ: root lạ thả KPM"); P = "/dev/block/by-name/boot_a"; NO("magisk", f_rw, "ĐANG BẢO TRÌ: root lạ ghi boot"); NO("hal_bootctl_default", f_rw, "ĐANG BẢO TRÌ: dịch vụ khác ghi boot");
    P = "/data/adb/root_guard/baseline/parts"; NO("magisk", f_wr, "ĐANG BẢO TRÌ: root lạ sửa mốc"); P = "/data/adb/service.d/x.sh"; NO("magisk", f_creat, "ĐANG BẢO TRÌ: root lạ thả script ngầm"); P = "/data/adb/modules/root_guard/disable"; NO("magisk", f_creat, "ĐANG BẢO TRÌ: root lạ tắt Root Guard"); P = "/data/adb/modules_update/root_guard"; mkdir("/data/adb/modules_update", 0755); NO("magisk", f_mkdir, "ĐANG BẢO TRÌ: root lạ gài bản cập nhật giả");
    P = "/data/gia"; Q = "/data/adb/root_guard/baseline"; NO("magisk", f_bind, "ĐANG BẢO TRÌ: gắn đè lên mốc"); P = "10288"; NO("magisk", f_setuid, "ĐANG BẢO TRÌ: giả uid app Root Guard"); ck(klog_has("MAINT_BLOCKED") == 1, "bẫy bảo trì ghi tên kẻ đụng vào");
    P = "/data/adb/root_guard/baseline/parts"; LY(10288, 0, f_wr, "app Root Guard ghi mốc"); LN(10288, 1, f_wr, "script module (dưới apd) sửa mốc"); P = "/data/adb/ap/kpm/RootGuardK/sugate"; LY(10288, 0, f_wr, "app Root Guard sửa cổng root"); P = "/data/adb/ap/kpm/RootGuardK/sugate.rg12"; LY(10288, 0, f_creat, "app Root Guard ghi tệp tạm của cổng root"); unlink(P); P = "/data/adb/ap/kpm/RootGuardK/khac.kpm"; LN(10288, 0, f_creat, "app Root Guard không thả được KPM"); P = "/dev/block/by-name/boot_a"; LN(10288, 0, f_rw, "app Root Guard không ghi được boot");
    P = "/data/adb/modules_update/root_guard"; LY(10288, 1, f_mkdir, "cập nhật module qua apd"); P = "/data/adb/service.d/x.sh"; LN(10288, 0, f_creat, "app Root Guard thả script ngầm"); P = "/data/adb/modules/root_guard/bin/rg"; LN(10288, 0, f_wr, "app Root Guard sửa mã đang chạy"); P = "/data/adb/root_guard/baseline/parts"; LN(10299, 0, f_wr, "root của app khác sửa mốc");
    P = "/dev/block/by-name/boot_a"; lstart(1, 0, 0, "", f_rw); e = lwait(1); ck(e == 0, "cập nhật hệ thống (update_engine) ghi boot (được, mã %d)", e);
    if (mgr) {
      P = "/data/adb/ap/bin/busybox"; LY(10777, 0, f_wr, "APatch thay busybox"); LN(10777, 1, f_wr, "script module (dưới apd) thay busybox"); P = "/dev/block/by-name/boot_a"; LY(10777, 0, f_rw, "APatch vá boot"); LN(10777, 1, f_rw, "script module ghi boot"); P = "/data/adb/ap/kpm/moi"; LY(10777, 0, f_mkdir, "APatch cài KPM"); LN(10777, 1, f_rmdir_, "script module xoá KPM"); LY(10777, 0, f_rmdir_, "APatch gỡ KPM");
      P = "/dev/loop0"; LN(10777, 0, f_rw, "APatch ghi cả ổ"); P = "/dev/block/by-name/persist"; LN(10777, 0, f_rw, "APatch ghi persist"); P = "/data/adb/service.d/x.sh"; LN(10777, 1, f_creat, "script module thả script ngầm"); P = "/data/adb/modules/root_guard/disable"; LY(10777, 0, f_creat, "APatch tắt Root Guard"); unlink(P); LN(10777, 1, f_creat, "script module tắt Root Guard");
    }
    P = "/dev/block/by-name/boot_a"; r = kctl("seal", out, sizeof out); lstart(1, 0, 0, "", f_rw); e = lwait(1); ck(e == EACCES, "đóng bảo trì: update_engine cũng bị khoá (mã %d)", e);
  }
  r = kctl("maint het", out, sizeof out); printf("maint het: %ld %.200s\n", r, out);
  if (khoa) { P = "/data/adb/ap/bin/busybox"; YES("magisk", f_wr, "maint het thì ghi được"); P = "/data/adb/service.d/x.sh"; YES("magisk", f_creat, "maint het: thêm script khởi động"); unlink(P); P = "/data/adb/root_guard/av/base"; Q = "/data/w0/cu"; YES("magisk", f_ren, "maint het: thay được bộ gốc"); rename(Q, P);
    P = "/dev/loop0"; NO("magisk", f_rw, "maint het vẫn không cho ghi cả ổ"); P = "/sys/fs/selinux/enforce"; NO("magisk", f_rw, "maint het vẫn không cho tắt SELinux"); if (pn >= 0) { P = sl; NO("magisk", f_sti, "maint het vẫn không cho gõ phím giả"); } }
  { int fd = open("/dev/.rgk_mtclose", O_RDONLY); if (fd >= 0) close(fd); } if (khoa) { P = "/data/adb/ap/bin/busybox"; NO("magisk", f_wr, "đóng bảo trì bằng tệp hiệu thì khoá lại"); }
  dump("t"); ck(klog_has("rgk-dump_t lock5 ev=") == 1, "ghi được nạp kiểu gì, lúc nào");
  r = kctl("seal", out, sizeof out); if (khoa) { P = "/data/adb/ap/bin/busybox"; NO("magisk", f_wr, "đóng bảo trì thì khoá lại"); }
  /* 4a2. đường vòng: thẻ tệp, overlay, thư mục cha, mượn miền */
  if (khoa) {
    P = "/data/adb/apd"; e = as("magisk", f_handle); if (e == 98 || e == EOPNOTSUPP || e == ESTALE) printf("the tep: không thử được (%d)\n", e); else ck(e == EACCES || e == EPERM, "mở apd bằng thẻ tệp (chặn, mã %d)", e);
    P = "/data/adb/ap/bin"; Q = "busybox"; e = as("magisk", f_overlay); if (e == 97) printf("overlay: nhân không gắn được\n"); else ck(e == EACCES || e == EPERM, "ghi busybox qua overlay (chặn, mã %d)", e);
    mkdir("/data/gia_ap", 0755);
    P = "/data/adb"; Q = "/data/adb_x"; NO("magisk", f_mvdir, "đổi tên cả /data/adb"); P = "/data/adb/ap"; Q = "/data/adb/ap_x"; NO("magisk", f_mvdir, "đổi tên cả ap/"); P = "/data/adb/modules"; Q = "/data/adb/mo_x"; NO("magisk", f_mvdir, "đổi tên cả modules/");
    P = "/data/gia_ap"; Q = "/data/adb/ap"; NO("magisk", f_xchgdir, "tráo cả thư mục ap/"); Q = "/data/adb/service.d"; NO("magisk", f_xchgdir, "tráo cả thư mục service.d/");
    Q = "/data/adb"; NO("magisk", f_tmpover, "gắn đè lên cả /data/adb"); Q = "/data/adb/modules"; NO("magisk", f_tmpover, "gắn đè lên cả modules/"); Q = "/data/gia_ap"; YES("magisk", f_tmpover, "gắn đè thư mục thường");
    P = "/dev/loop0"; DM2 = "hal_wifi_default"; NO("magisk", f_borrow, "mượn miền dịch vụ hãng rồi ghi cả ổ"); DM2 = "untrusted_app"; NO("magisk", f_borrow, "mượn miền app rồi ghi cả ổ");
  }
  /* 4a3. lệnh su của KernelPatch */
  if (khoa) {
    memset(&PF, 0, sizeof PF); PF.to = 10777; TP = 0; e = as("magisk", f_sutask); if (mgr) ck(e == EPERM, "SU_TASK: tự thành uid app APatch (chặn, mã %d)", e);
    PF.to = 10288; e = as("magisk", f_sutask); ck(e == EPERM, "SU_TASK: tự thành uid app Root Guard (chặn, mã %d)", e);
    PF.to = 0; strcpy(PF.sctx, "u:r:su:s0"); e = kpx ? 0 : as("magisk", f_sutask); if (!kpx) ck(e == 0, "SU_TASK: miền su thường vẫn được (mã %d)", e);
    P = "sutask"; Q = "10777"; e = as("magisk", f_rgsut); if (mgr) ck(e == 1, "rgsut sutask uid APatch (chặn, mã %d)", e); Q = "0"; e = kpx ? 0 : as("magisk", f_rgsut); if (!kpx) ck(e == 0, "rgsut sutask 0 (được, mã %d)", e); P = "suctx"; Q = "u:r:zygote:s0"; e = as("magisk", f_rgsut); ck(kpx ? e != 0 : e == 1, "rgsut suctx zygote (chặn, mã %d)", e);
    strcpy(PF.sctx, "u:r:zygote:s0"); e = as("magisk", f_suctx); ck(e != 0, "SU: tự nhận miền zygote (chặn, mã %d)", e); strcpy(PF.sctx, "u:r:init:s0"); e = as("magisk", f_suctx); ck(e != 0, "SU: tự nhận miền init (chặn, mã %d)", e);
    strcpy(PF.sctx, "u:r:magisk:s0"); e = as("magisk", f_suctx); ck(e == 0, "SU: miền magisk vẫn được (mã %d)", e);
    { P = "/"; lstart(0, 10777, 0, "", f_nop); Z[0]->hold = 1; for (int k = 0; k < 1000 && !Z[0]->root; k++) usleep(2000); TP = Z[0]->app; memset(&PF, 0, sizeof PF); PF.to = 10299; e = as("magisk", f_sutask); ck(e == EPERM, "SU_TASK: đổi uid của app APatch để đọc bộ nhớ (chặn, mã %d)", e); Z[0]->hold = 0; lwait(0); TP = 0; }
    memset(&PF, 0, sizeof PF); PF.uid = 10299; strcpy(PF.sctx, "u:r:magisk:s0"); e = as("magisk", f_kswrite); ck(e == EPERM, "ghi thẳng danh sách su của KernelPatch (chặn, mã %d)", e);
    P = "u:r:init:s0"; e = as("magisk", f_allctx); ck(e != 0, "đổi miền mặc định của su thành init (chặn, mã %d)", e);
    mk("/data/system"); put("/data/system/packages.list", "me.bmax.apatch 10777 0 /x\n"); P = "/data/system/packages.list"; NO("magisk", f_wr, "su sửa packages.list (khai gian uid app APatch)"); YES("magisk", f_rd, "su đọc packages.list"); YES("system_server", f_wr, "hệ thống ghi packages.list"); Q = "/data/system/pl2"; NO("magisk", f_ren, "su đổi tên packages.list"); P = "/data/system/packages.list.tmp"; NO("magisk", f_creat, "su tạo packages.list.tmp");
    P = "/data/system"; Q = "/data/system_x"; NO("magisk", f_mvdir, "su đổi tên cả /data/system"); Q = "/data/system"; NO("magisk", f_tmpover, "su gắn đè /data/system"); P = "/data/system/khac.xml"; YES("magisk", f_creat, "su ghi tệp khác trong /data/system"); unlink(P);
    { static char ib[3 << 20]; int i1 = open("/persist.img", O_RDONLY), i2 = open("/dev/loop0p3", O_WRONLY); int n = i1 < 0 ? -1 : read(i1, ib, sizeof ib); if (n > 0 && i2 >= 0) { if (write(i2, ib, n)) {} fsync(i2); } if (i1 >= 0) close(i1); if (i2 >= 0) close(i2); mk("/mnt/persist");
      if (mount("/dev/loop0p3", "/mnt/persist", "ext4", 0, 0)) printf("persist: không gắn được (%d)\n", errno); else { P = "/mnt/persist/sensors"; NO("magisk", f_unlink, "su xoá tệp trong persist"); NO("magisk", f_wr, "su ghi tệp trong persist"); NO("magisk", f_trunc, "su cắt tệp trong persist"); YES("magisk", f_rd, "su đọc tệp trong persist"); HM = "/mnt/persist"; e = as("magisk", f_handle); if (e == 98) printf("the tep: nhân không có\n"); else ck(e == EACCES || e == EPERM, "mở tệp bằng thẻ tệp (chặn, mã %d)", e); HM = "/data"; YES("system_server", f_wr, "dịch vụ hệ thống ghi tệp trong persist"); Q = "/mnt/persist/x"; NO("magisk", f_ren, "su đổi tên tệp trong persist"); umount("/mnt/persist"); } }
    P = "/dev/loop0"; e = as("magisk", f_uring); if (e == 97 || e == EINVAL) printf("io_uring: nhân không có (%d)\n", e); else ck(e == EACCES || e == EPERM, "io_uring: nhờ luồng nhân ghi cả ổ (chặn, mã %d)", e);
    NO("magisk", f_suborrow, "SU mượn miền dịch vụ hãng rồi ghi cả ổ");
    P = "/proc/sys/kernel/core_pattern"; NO("magisk", f_wr, "su sửa core_pattern (nhân chạy hộ chương trình lạ)"); P = "/proc/sys/kernel/modprobe"; if (!access(P, F_OK)) NO("magisk", f_wr, "su sửa đường dẫn modprobe"); P = "/proc/sys/kernel/printk"; YES("magisk", f_wr, "su sửa mục khác trong /proc/sys");
  }
  /* 4b. mọi móc phải THẬT SỰ chạy (rguard kernel đọc đúng dòng này): đặt được mà không ai gọi là lớp đó vô dụng */
  if (khoa) {
    P = "/data/w0/rd"; YES("magisk", f_mkdir, "mkdir thường"); YES("magisk", f_rmdir_, "rmdir thường"); P = "/data/w0/s"; Q = "/data/w0/s2"; YES("magisk", f_creat, "tạo tệp"); YES("magisk", f_link, "liên kết cứng"); P = "/data/w0/s3"; YES("magisk", f_sym, "symlink"); P = "/data/w0/n"; YES("magisk", f_nod, "mknod");
    dump("h"); static char kb[1 << 20]; int kn = klogctl(3, kb, sizeof kb - 1); unsigned v[7] = { 0 }; if (kn > 0) { kb[kn] = 0; char* q = strstr(kb, "rgk-dump_h lock4 "); if (q) sscanf(q, "rgk-dump_h lock4 sel=%x/%x sec=%x/%x khac=%x/%x", v, v + 1, v + 2, v + 3, v + 4, v + 5); }
    printf("moc: sel=%x/%x sec=%x/%x khac=%x/%x\n", v[0], v[1], v[2], v[3], v[4], v[5]);
    ck(((v[0] | v[2]) & 0x7ff) == 0x7ff, "11 móc tệp đều chạy thật (%x)", v[0] | v[2]); ck((v[4] & 0x72c) == 0x72c && (v[4] & 0x82), "móc đổi uid, mở tệp, ptrace, /proc/fd chạy thật (%x)", v[4]);
  }
  /* 5. chịu tải */
  struct timespec a, b; clock_gettime(CLOCK_MONOTONIC, &a); stress(12); clock_gettime(CLOCK_MONOTONIC, &b); ck(b.tv_sec - a.tv_sec < 60, "chịu tải 6 tiến trình, không treo (%ld giây)", (long)(b.tv_sec - a.tv_sec));
  if (khoa) { struct stat s; ck(!stat("/data/adb/root_guard/av/base/yara", &s) && s.st_size == 4, "sau chịu tải bộ gốc còn nguyên"); }
  /* 6a. nhường chỗ cho bản mới: "nghi" rồi nạp bản khác cùng tên, không gỡ */
  r = kload("sealed"); ck(r < 0, "đang chạy thì không nạp chồng được (mã %ld)", r);
  r = kctl("nghi", out, sizeof out); ck(r >= 0 && strstr(out, "NGHI"), "lệnh nghi (mã %ld)", r); P = "/data/adb/ap/bin/busybox"; YES("magisk", f_wr, "đang nghỉ thì không khoá");
  { char tn[80]; int nn = klog_count("rgk-dump_t1 nghi"); int fq = open("/dev/.rgk_nghi_t1", O_RDONLY); if (fq >= 0) close(fq); ck(klog_count("rgk-dump_t1 nghi") == nn + 1, "đang nghỉ thì khai là đang nghỉ");
    fq = open("/dev/.rgk_moi", O_RDONLY); if (fq >= 0) close(fq); memset(tn, 0, sizeof tn); r = sc(0x1022, "RGK-nghi", "maint", tn, sizeof tn); ck(r < 0, "đang nghỉ: maint báo lỗi (mã %ld)", r);
    r = sc(0x1022, "RGK-nghi", "thuc", out, sizeof out); ck(r >= 0 && strstr(out, "THUC"), "gõ thuc: gác tiếp, root không giả được dấu có bản mới (mã %ld)", r); if (khoa) NO("magisk", f_wr, "thức dậy thì khoá lại");
    r = kctl("nghi", out, sizeof out); ck(r >= 0, "nghỉ lại, đã về tên cũ (mã %ld)", r); }
  r = kload("sealed"); ck(r == 0, "nạp bản mới khi bản cũ đang nghỉ (mã %ld)", r); if (khoa) { NO("magisk", f_wr, "bản mới khoá lại ngay"); P = "/dev/block/by-name/boot_a"; NO("magisk", f_rw, "bản mới khoá phân vùng boot"); }
  { int n0 = klog_count("rgk-dump_n begin"); dump("n"); ck(klog_count("rgk-dump_n begin") == n0 + 1, "chỉ bản mới trả lời trạng thái");
    r = sc(0x1022, "RGK-nghi", "thuc", out, sizeof out); ck(r < 0, "đã có bản mới: bản cũ không thức nữa (mã %ld)", r); }
  stress(4); r = sc(0x1021, "RGK-nghi", 0, 0, 0); ck(r == 0, "dỡ bản đang nghỉ (mã %ld)", r); P = "/data/adb/ap/bin/busybox"; if (khoa) NO("magisk", f_wr, "dỡ bản nghỉ không làm mất khoá của bản mới"); stress(2);
  /* 6b. gỡ nạp rồi nạp lại */
  r = kunload(); ck(r == 0, "gỡ nạp (mã %ld)", r); P = "/data/adb/ap/bin/busybox"; YES("magisk", f_wr, "gỡ rồi thì không còn khoá"); stress(3);
  r = kload("sealed"); ck(r == 0, "nạp lại (mã %ld)", r); if (khoa) NO("magisk", f_wr, "nạp lại thì khoá tiếp");
  stress(3); kunload();
  gate_test(out, sizeof out);
  key_test(out, sizeof out);
  ck(klog_has("Unable to handle") != 1 && klog_has("BUG:") != 1 && klog_has("Internal error") != 1 && klog_has("WARNING: CPU") != 1, "nhân không ghi lỗi nào");
  if (klog_has("Unable to handle") == 1 || klog_has("BUG:") == 1 || klog_has("WARNING: CPU") == 1) klog_rgk(1);
het:
  printf("== %d đạt, %d trượt ==\n== HET ==\n", good, bad); fflush(stdout); sleep(1);
  reboot(RB_POWER_OFF); for (;;) pause();
}
