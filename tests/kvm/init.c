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
  char out[4096]; int e;

  /* 1. nạp */
  long r = kload("sealed"); ck(r == 0, "nạp RootGuardK (mã %ld)", r);
  dump("a"); klog_rgk(r != 0);
  if (r) goto het;
  int khoa = klog_has("rgk-dumpa lock KHOA") || klog_has("rgk-dump_a lock KHOA");
  ck(klog_has("setcon") >= 0, "đọc được nhật ký nhân"); printf("khoa tep: %s\n", khoa ? "CÓ" : "KHÔNG (nhân chưa hỗ trợ)");
  /* 2. việc bình thường không bị ảnh hưởng */
  P = "/data/w0/a"; YES("magisk", f_creat, "tạo tệp thường"); Q = "/data/w0/b"; YES("magisk", f_ren, "đổi tên tệp thường"); P = Q; YES("magisk", f_trunc, "cắt tệp thường"); YES("magisk", f_unlink, "xoá tệp thường");
  P = "/data/adb/modules/khac/service.sh"; YES("magisk", f_creat, "module khác vẫn ghi được");
  P = "/data/w0"; Q = "/data/w1"; YES("magisk", f_bind, "gắn đè chỗ thường"); umount("/data/w1");
  if (khoa) {
    P = "/data/adb/ap/kpm/la.kpm"; NO("magisk", f_creat, "thả KPM lạ");
    P = "/data/adb/ap/bin/busybox"; NO("magisk", f_wr, "ghi busybox"); NO("magisk", f_trunc, "cắt busybox về 0"); NO("magisk", f_unlink, "xoá busybox"); Q = "/data/w0/bb"; NO("magisk", f_link, "liên kết cứng busybox"); NO("magisk", f_ren, "đổi tên busybox"); YES("magisk", f_rd, "đọc busybox");
    P = "/data/adb/modules/root_guard/bin/rg"; NO("magisk", f_wr, "sửa mã Root Guard"); P = "/data/adb/modules/root_guard/module.prop"; YES("magisk", f_wr, "dòng mô tả module.prop vẫn ghi được");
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
  /* 4. bảo trì */
  r = kctl("maint", out, sizeof out); printf("maint: %ld %.200s\n", r, out);
  if (khoa) { P = "/data/adb/ap/bin/busybox"; YES("magisk", f_wr, "mở bảo trì thì ghi được"); P = "/data/adb/root_guard/av/base"; Q = "/data/w0/cu"; YES("magisk", f_ren, "mở bảo trì thì thay được bộ gốc"); rename(Q, P); }
  r = kctl("seal", out, sizeof out); if (khoa) { P = "/data/adb/ap/bin/busybox"; NO("magisk", f_wr, "đóng bảo trì thì khoá lại"); }
  /* 5. chịu tải */
  struct timespec a, b; clock_gettime(CLOCK_MONOTONIC, &a); stress(12); clock_gettime(CLOCK_MONOTONIC, &b); ck(b.tv_sec - a.tv_sec < 60, "chịu tải 6 tiến trình, không treo (%ld giây)", (long)(b.tv_sec - a.tv_sec));
  if (khoa) { struct stat s; ck(!stat("/data/adb/root_guard/av/base/yara", &s) && s.st_size == 4, "sau chịu tải bộ gốc còn nguyên"); }
  /* 6a. nhường chỗ cho bản mới: "nghi" rồi nạp bản khác cùng tên, không gỡ */
  r = kload("sealed"); ck(r < 0, "đang chạy thì không nạp chồng được (mã %ld)", r);
  r = kctl("nghi", out, sizeof out); ck(r >= 0 && strstr(out, "NGHI"), "lệnh nghi (mã %ld)", r); P = "/data/adb/ap/bin/busybox"; YES("magisk", f_wr, "đang nghỉ thì không khoá");
  r = kload("sealed"); ck(r == 0, "nạp bản mới khi bản cũ đang nghỉ (mã %ld)", r); if (khoa) { NO("magisk", f_wr, "bản mới khoá lại ngay"); P = "/dev/block/by-name/boot_a"; NO("magisk", f_rw, "bản mới khoá phân vùng boot"); }
  { int n0 = klog_count("rgk-dump_n begin"); dump("n"); ck(klog_count("rgk-dump_n begin") == n0 + 1, "chỉ bản mới trả lời trạng thái"); }
  stress(4); r = sc(0x1021, "RGK-nghi", 0, 0, 0); ck(r == 0, "dỡ bản đang nghỉ (mã %ld)", r); P = "/data/adb/ap/bin/busybox"; if (khoa) NO("magisk", f_wr, "dỡ bản nghỉ không làm mất khoá của bản mới"); stress(2);
  /* 6b. gỡ nạp rồi nạp lại */
  r = kunload(); ck(r == 0, "gỡ nạp (mã %ld)", r); P = "/data/adb/ap/bin/busybox"; YES("magisk", f_wr, "gỡ rồi thì không còn khoá"); stress(3);
  r = kload("sealed"); ck(r == 0, "nạp lại (mã %ld)", r); if (khoa) NO("magisk", f_wr, "nạp lại thì khoá tiếp");
  stress(3); kunload();
  ck(klog_has("Unable to handle") != 1 && klog_has("BUG:") != 1 && klog_has("Internal error") != 1 && klog_has("WARNING: CPU") != 1, "nhân không ghi lỗi nào");
  if (klog_has("Unable to handle") == 1 || klog_has("BUG:") == 1 || klog_has("WARNING: CPU") == 1) klog_rgk(1);
het:
  printf("== %d đạt, %d trượt ==\n== HET ==\n", good, bad); fflush(stdout); sleep(1);
  reboot(RB_POWER_OFF); for (;;) pause();
}
