/* SPDX-License-Identifier: GPL-2.0-or-later */
/*
 * Root Guard Kernel (RootGuardK) - giai đoạn 2: THEO DÕI + CHẶN.
 *
 * Chặn (khi ở chế độ khoá, mặc định):
 *   - chuyển sang UID trình quản lý APatch từ tiến trình không thuộc miền SELinux zygote
 *   - ptrace attach/seize và mở /proc/<pid>/mem của zygote
 * Mở khoá: chỉ qua ctl0 (cần superkey / app APatch) hoặc khởi động lại (KPM nạp tay sẽ mất).
 *
 * Ghi nhật ký (dmesg, tiền tố "rgk:") và giữ 32 sự kiện gần nhất cho:
 *   - tiến trình đổi sang UID của trình quản lý APatch (đường giả danh APatch)
 *   - mở dữ liệu của app APatch bởi tiến trình khác (nơi có super_key_enc)
 *   - mở để ghi trong /data/adb/ap (kpm, bin, cấu hình)
 *   - mở để ghi phân vùng boot/vbmeta/recovery/dtbo qua by-name
 *   - mở /proc/<pid>/mem của tiến trình khác, ptrace attach/seize
 *
 * Lớp dự phòng: chỉ chạy trên đúng phiên bản KernelPatch đã kiểm tra; khác phiên bản -> từ chối nạp.
 */

#include <compiler.h>
#include <hook.h>
#include <kpmodule.h>
#include <kputils.h>
#include <linux/cred.h>
#include <linux/kernel.h>
#include <linux/printk.h>
#include <linux/sched.h>
#include <linux/string.h>
#include <asm/current.h>
#include <asm/ptrace.h>
#include <asm/processor.h>
#include <syscall.h>
#include <common.h>
#include <symbol.h>

KPM_NAME("RootGuardK");
KPM_VERSION(MYKPM_VERSION);
KPM_LICENSE("GPL v2");
KPM_AUTHOR("user");
#define RGK_MOTA "Gac may root: chan gia danh app quan ly, doc trom bo nho, sua tep khoi dong. Lenh: maint, maint het, seal, su dong. Go sai lenh la bao loi."
#define RGK_MOTA_NGHI "DANG NGHI, MAY KHONG DUOC GAC. Go: thuc (hoac khoi dong lai) de gac tiep. Tu thuc sau 10 phut neu chua nap ban moi."
KPM_DESCRIPTION(RGK_MOTA);
_Static_assert(sizeof(RGK_MOTA_NGHI) <= sizeof(RGK_MOTA), "mo ta luc nghi phai vua cho");

#define logk(fmt, ...) printk("rgk: " fmt, ##__VA_ARGS__)

#define RGK_EXPECT_KPVER VERSION(0, 14, 0)

extern uint32_t kpver;
extern int is_trusted_manager_uid_android(uid_t uid);

/* ---------- sự kiện ---------- */
enum {
  EV_SETUID_OK = 1,  /* zygote chuyển sang UID APatch (bình thường) */
  EV_SETUID_SUS,     /* tiến trình khác chuyển sang UID APatch (đáng ngờ) */
  EV_APDATA,         /* mở dữ liệu app APatch */
  EV_APWRITE,        /* mở để ghi trong /data/adb/ap */
  EV_BLKWRITE,       /* mở để ghi phân vùng quan trọng */
  EV_PROCMEM,        /* mở /proc/<pid>/mem tiến trình khác */
  EV_PTRACE,         /* ptrace attach/seize */
  EV_SETUID_BLK,     /* đã chặn chuyển sang UID APatch */
  EV_ZYG_BLK,        /* đã chặn ptrace / mem vào zygote */
  EV_SETCON,         /* ghi /proc/../attr/current (đổi miền SELinux) */
  EV_SETCON_BLK,     /* đã chặn tự đổi sang miền được bảo vệ */
  EV_VMWRITE_BLK,    /* đã chặn process_vm_writev vào miền được bảo vệ */
  EV_LOCK_BLK,       /* đã chặn ghi vào kpm/bin/apd hoặc phân vùng boot (khoá bảo trì) */
  EV_MEM_BLK,        /* đã chặn đọc/ghi bộ nhớ app APatch (nơi giữ superkey) */
  EV_KMOD_BLK,       /* đã chặn nạp kernel module từ tiến trình không phải hệ thống */
  EV_SU_GATED,       /* app trong danh sách cần mật khẩu xin root khi cổng đang đóng */
  EV_SU_GRANT,       /* uid MỚI được thêm vào danh sách su sau khi máy lên (APatch cấp root / supercall) */
  EV_MAINT_BLK,      /* 0.21: đã chặn kẻ lạ đụng vùng khoá TRONG LÚC đang mở bảo trì */
  EV_MAX
};
static const char *ev_name[EV_MAX] = { "?", "setuid_apatch_ok", "SETUID_APATCH_SUS", "apatch_data", "ap_write",
                                       "BLOCK_WRITE", "proc_mem", "ptrace",
                                       "SETUID_BLOCKED", "ZYGOTE_BLOCKED", "SETCON",
                                       "SETCON_BLOCKED", "VMWRITE_BLOCKED", "LOCK_BLOCKED",
                                       "MEM_BLOCKED", "KMOD_BLOCKED", "SU_GATED", "SU_GRANT", "MAINT_BLOCKED" };

struct rgk_ev {
  uint32_t seq;
  uint8_t kind;
  int pid;
  uint32_t uid;
  uint32_t extra;
  char comm[16];
  char path[56];
};

#define RING 128
static struct rgk_ev ring[RING];
static uint32_t seq;
static uint32_t counts[EV_MAX];
static int printk_budget = 300; /* tránh ngập dmesg */
/* SU_GRANT có hạn mức riêng: Root Guard chờ dòng này trong dmesg để báo ngay, kẻ tấn công không được
 * làm cạn hạn mức chung bằng sự kiện rác rồi mới tự cấp root */
static int su_grant_budget = 64;
/* chỉ in ngay ra dmesg những sự kiện đáng ngờ; còn lại xem bằng bản kết xuất */
static const uint8_t ev_loud[EV_MAX] = { 0, 0, 1, 1, 0, 1, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1 };
/* như trên: bẫy lúc bảo trì phải luôn kêu được, đặt lại mỗi lần mở */
static int maint_budget;

#ifdef RGK_TEST_MGR /* chỉ cho máy ảo thử: ở đó không có app APatch thật để KernelPatch nhận ra */
#define IS_MGR(u) (ksu ? ksu_is_mgr(u) : (u) == RGK_TEST_MGR)
#else
#define IS_MGR(u) (ksu ? ksu_is_mgr(u) : is_trusted_manager_uid_android(u))
#endif
/* 0.24: root do SukiSU / KernelSU quản lý (nhân dựng sẵn, KPM nạp qua bản KernelPatch của SukiSU). Ở đó không có danh sách su của KernelPatch và
 * không có superkey, nên bốn hàm su của APatch tra lúc nạp thay vì gọi thẳng: gọi thẳng thì thiếu tên là cả KPM bị từ chối. */
static int ksu;
static int (*su_ok_fn)(uid_t uid);
static int (*su_prof_fn)(int is_user, uid_t uid, void* profile);
static int (*su_add_fn)(uid_t uid, uid_t to_uid, const char* scontext);
static int (*su_del_fn)(uid_t uid);
static _Bool (*ksu_mgr_fn)(uid_t uid);
static _Bool (*ksu_ok_fn)(uid_t uid);
static uid_t* ksu_mgr_app; /* KernelSU gốc không có hàm hỏi, chỉ có biến */
static void *ksu_esc_fn, *ksu_prof_fn, *ksu_ioc_fn, *ksu_rb_fn, *ksu_ini_fn, *ksu_adb_fn, *ksu_nm_fn;
/* SukiSU nhận app quản lý bằng chứng chỉ trong APK, không xét nội dung: đặt bản chép APK thật vào /data/app dưới tên gói khác rồi gỡ app thật là gói đó
 * thành app quản lý. Vì vậy uid của app quản lý được ghim trong tệp cổng root (mgr=), khác uid đó thì không tin. */
static uint32_t sg_mgr;
static inline int ksu_raw_mgr(uid_t u) {
#ifdef RGK_TEST_MGR
  if (u == RGK_TEST_MGR) return 1;
#endif
  if (ksu_mgr_fn) return ksu_mgr_fn(u);
  return ksu_mgr_app && (int)*ksu_mgr_app >= 10000 && *ksu_mgr_app == u % 100000;
}
static inline int ksu_is_mgr(uid_t u) { return ksu_raw_mgr(u) && (!sg_mgr || sg_mgr == u % 100000); }
static int enforce = 1; /* 1 = chặn, 0 = chỉ theo dõi */
/* Zygisk (zygiskd) phải chèn mã vào zygote ngay khi zygote vừa chạy. Cho phép can thiệp zygote
 * cho tới khi zygote tạo ra system_server (zygote chuyển sang UID 1000) - sau mốc đó mới khoá. */
static int zyg_sealed;
static int lock_active(void);
static int mota_khoa(void);
static int mota_xong;
static int cur_is_su_dom(void);
static int cur_pid(void);
#include "rg_pbkdf2.h"
/* #4 neo nhật ký: Root Guard gửi mã băm từng dòng guard.log; nhân giữ đầu chuỗi
 * h = sha256(hex(h) || hex(băm dòng)) và số dòng. Tiến trình root thêm được dòng nhưng không lùi/xoá được. */
static char lg_head[65] = "0000000000000000000000000000000000000000000000000000000000000000";
static uint32_t lg_n;
static void rg_tohex(const unsigned char* b, int n, char* o) {
  static const char hx[] = "0123456789abcdef";
  for (int i = 0; i < n; i++) { o[2 * i] = hx[b[i] >> 4]; o[2 * i + 1] = hx[b[i] & 15]; }
  o[2 * n] = 0;
}
static int64_t (*ktime_sec_fn)(void);
static int64_t sg_until, sg_lock_until;
static int sg_n, sg_loaded, sg_hooked, sg_fail, sg_busy, sg_lerr, sg_v2, sg_slen, sg_total_fail, sg_hard;
static uint32_t sg_iter;
static int sg_has_totp, sg_mode; /* sg_mode: 0=pin 1=totp 2=pin+totp */
static unsigned char sg_totp_key[32];
static int sg_totp_len;
static int64_t sg_totp_last; /* bước TOTP đã dùng gần nhất - chống dùng lại mã */
static int64_t sg_pin_ok_until; /* chế độ pin+totp: PIN đã đúng, chờ mã 6 số (mở cổng 2 giai đoạn) */
static int sg_pin_only(const char* a);
static int64_t (*real_sec_fn)(void);
#define PA_MAX 16
static uint32_t pa_app[PA_MAX]; /* app id (uid % 100000) của app người dùng chọn bảo vệ bộ nhớ */
static int pa_n;
static int sg_unlock(const char* a, char* msg, int cap);
static void sg_apply(void);
static unsigned char sg_salt[16], sg_hash[32];
#define SG_SET() (sg_pin || sg_v2 || sg_has_totp)
static int64_t sg_next_try;
static uint32_t sg_pin;
/* uid của app Root Guard (dòng app= trong sugate): được gửi PIN mở cổng, nhận kết quả qua mã lỗi */
static uint32_t sg_app_uid;
static int sg_open_left(void);
static void sg_load(void);
static void prot_parts_setup(void);
static inline uint32_t cred_id(void* cred, int16_t off);
static int maint_left(void);
static int ndisk;
static int bdev_hooked;
static int lsm_hooks;
/* 0.20.1 "nghi": nhường chỗ cho bản mới mà không cần Dỡ bỏ. Nút Dỡ bỏ của APatch xoá luôn bản đã cài kèm tệp sugate (PIN), nên khởi động lại
 * không còn bản cũ. Bản đang nghỉ đứng yên trong bộ nhớ (mọi móc trả về ngay), đổi tên để KernelPatch cho nạp bản khác cùng tên. */
static int idle;
/* 0.24.11: đang nghỉ mà không ai nạp bản mới thì tự thức sau 10 phút (gõ nhầm "nghi" không làm máy mất lớp gác tới lần khởi động sau). Bản mới nạp
 * xong mở /dev/.rgk_moi để bản đang nghỉ biết mà nằm yên luôn. */
#ifndef RGK_NGHI_S
#define RGK_NGHI_S 600
#endif
static int idle_moi, thuc_busy;
static int64_t idle_at;
static void thuc_day(void);
/* 0.21: móc nào THẬT SỰ được gọi (đặt được chưa chắc đã chạy: trình biên dịch có thể nhúng hàm). "rguard kernel" làm vài việc vô hại rồi đọc lại.
 * hk[0] = selinux_*, hk[1] = security_* theo thứ tự lhooks; hk[2] = các móc khác: 0 commit_creds, 1 cap_task_fix_setuid, 2 do_filp_open,
 * 3 ptrace_access_check, 4 setprocattr, 5 proc_fd_link, 6 blkdev, 7 security_task_fix_setuid,
 * 8 file_open, 9 set_security_override_from_ctx, 10 memdup_user (9, 10: chỉ chạy khi có lệnh su) */
static uint32_t hk[3], hk_set[3];
/* chỉ ghi lần đầu: các móc này chạy liên tục trên mọi lõi, ghi mãi vừa tốn vừa có thể đè mất dấu của móc khác */
static void hit(void* u) {
  uintptr_t n = (uintptr_t)u;
  if (!n || n >= 97) return;
  uint32_t *p = &hk[(n - 1) >> 5], b = 1u << ((n - 1) & 31);
  if (!(*(volatile uint32_t*)p & b)) __atomic_fetch_or(p, b, __ATOMIC_RELAXED);
}
static void* hku(int grp, int bit) { hk_set[grp] |= 1u << bit; return (void*)(uintptr_t)(grp * 32 + bit + 1); }
static int file_off_ok, nprot, lock_hooks, vmr_hooked, rdev_ok, prot_err, kmod_hooked;
static void* setprocattr_fn;
static void* fdl_fn;
static int maint_now(void);
static int lock_on(void);
static void* ptac_fn;
static int vmw_hooked;

static int starts(const char* s, const char* p) {
  while (*p) {
    if (*s++ != *p++) return 0;
  }
  return 1;
}

/* ---------- hàm kernel lấy qua kallsyms ---------- */
static void (*task_getsecid_fn)(void* task, uint32_t* secid);
static void* secid_to_secctx_fn;
static void* release_secctx_fn;
static void (*abort_creds_fn)(void* cred);
static void (*cred_getsecid_fn)(const void* cred, uint32_t* sid);
static void* (*find_task_fn)(int pid);
static void (*rcu_lock_fn)(void);
static void (*rcu_unlock_fn)(void);
static int (*task_pid_nr_ns_fn)(void* task, int type, void* ns);

/* sid -> chữ. Từ nhân 6.14 hai hàm này nhận struct lsm_context (16 byte) thay cho cặp (ctx, len), và trả về ĐỘ DÀI khi thành công;
 * gọi kiểu cũ là nhân ghi lố 8 byte vào ngăn xếp. Mọi chỗ cần chữ phải đi qua hai hàm dưới, không gọi thẳng. */
struct rg_lsmctx { char* s; uint32_t len; int id; };
#define RG_LSM_SELINUX 101 /* LSM_ID_SELINUX, nhân chỉ trả bộ nhớ khi đúng số này */
static int sid_ctx(uint32_t sid, char** ctx, uint32_t* len) {
  if (!secid_to_secctx_fn) return -1;
  if (kver < VERSION(6, 14, 0)) return ((int (*)(uint32_t, char**, uint32_t*))secid_to_secctx_fn)(sid, ctx, len);
  struct rg_lsmctx c = { 0, 0, 0 };
  if (((int (*)(uint32_t, struct rg_lsmctx*))secid_to_secctx_fn)(sid, &c) < 0 || !c.s || c.id != RG_LSM_SELINUX) return -1;
  *ctx = c.s;
  *len = c.len;
  return 0;
}
static void ctx_free(char* ctx, uint32_t len) {
  if (!release_secctx_fn) return;
  if (kver < VERSION(6, 14, 0)) { ((void (*)(char*, uint32_t))release_secctx_fn)(ctx, len); return; }
  struct rg_lsmctx c = { ctx, len, RG_LSM_SELINUX };
  ((void (*)(struct rg_lsmctx*))release_secctx_fn)(&c);
}
/* từ nhân 6.13 hàm hỏi nhãn trả struct lsm_prop (sid của SELinux nằm đầu; phần sau tuỳ cấu hình) thay cho một số */
static void (*task_getprop_fn)(void* task, void* prop);
static void task_getprop_sid(void* t, uint32_t* sid) {
  uint64_t p[4]; /* đủ cho nhân bật cả SELinux, Smack, AppArmor, BPF. Gán từng ô: "= {0}" làm trình dịch gọi memset, KernelPatch không có -> không nạp được */
  p[0] = p[1] = p[2] = p[3] = 0;
  task_getprop_fn(t, p);
  *sid = (uint32_t)p[0];
}

/* miền được phép chuyển sang UID APatch: zygote (mở app) và installd (dexopt chạy dưới UID của app).
 * Đây cũng là các miền được bảo vệ: không ai được tự đổi sang, ptrace, hay ghi bộ nhớ của chúng. */
static int ctx_is(const char* c, int len, const char* want) {
  int n = 0;
  while (want[n]) n++;
  if (len < n || !starts(c, want)) return 0;
  return len == n || c[n] == 0 || c[n] == '\n';
}
static int is_guarded_ctx(const char* c, int len) {
  return ctx_is(c, len, "u:r:zygote:s0") || ctx_is(c, len, "u:r:installd:s0");
}

/* miền SELinux của tiến trình hiện tại: 1 = được phép, 0 = khác, -1 = không xác định được */
static int cur_is_zygote_domain(char* out, int cap) {
  if (out && cap) out[0] = 0;
  if (!task_getsecid_fn || !secid_to_secctx_fn) return -1;
  uint32_t sid = 0, len = 0;
  char* ctx = 0;
  task_getsecid_fn(current, &sid);
  if (!sid || sid_ctx(sid, &ctx, &len) || !ctx) return -1;
  int i = 0;
  if (out)
    for (; i < cap - 1 && i < (int)len && ctx[i]; i++) out[i] = ctx[i];
  if (out) out[i] = 0;
  /* miền được phép: zygote (mở app) và installd (dexopt/profman chạy dưới UID của app) */
  int z = is_guarded_ctx(ctx, len);
  ctx_free(ctx, len);
  return z;
}

/* pid cần bảo vệ: 1 = miền zygote/installd, 2 = app APatch (bộ nhớ giữ superkey),
 * 3 = app người dùng chọn bảo vệ (ví, ngân hàng...), 0 = không */
/* đọc sid SELinux + uid của một task (người gọi giữ RCU hoặc tham chiếu tới task) */
static int rc_off; /* vị trí real_cred, xem cred_setup */
static void task_ident(void* t, uint32_t* sid, uint32_t* tuid) {
  *sid = 0;
  *tuid = (uint32_t)-1;
  if (!t) return;
  if (task_getsecid_fn) task_getsecid_fn(t, sid);
  if (rc_off > 0) {
    void* c = *(void**)((uintptr_t)t + rc_off);
    if (c) *tuid = cred_id(c, cred_offset.uid_offset);
  }
}
/* ---------- 0.21: dòng dõi tiến trình ----------
 * Lúc mở bảo trì, "có root" không đủ: phải là tiến trình con/cháu của app APatch (1) hoặc app Root Guard (2). Bộ nhớ hai app đó đã được
 * bảo vệ, không ai tự đổi sang uid của chúng được (commit_creds), nên root lạ không giả được. Tiến trình mồ côi (cha đã chết, về
 * tay init) không có dòng dõi. Dưới "apd" (trình cài module) là script của module: tính riêng (anc) vì mã đó không phải của bạn viết.
 *
 * Vị trí real_parent trong task_struct khác nhau theo nhân: dò theo hình dạng (pid, tgid, [canary], real_parent == parent) rồi
 * đối chiếu với kết quả của chính lệnh getppid. Không khớp thì thôi, không đoán. */
static int rp_off, pid_off, lin_try;
static long (*getppid_fn)(void*);
static int kptr(uint64_t v) { return ((v >> 48) & 0xff) == 0xff && (v >> 60) == 0xf && !(v & 7); }
static void lin_setup(void) {
  if (rp_off || lin_try > 64 || !getppid_fn || !task_pid_nr_ns_fn || rc_off <= 0) return;
  uint8_t* t = (uint8_t*)current;
  int pid = cur_pid();
  if (pid <= 1) return;
  lin_try++;
  int pp = (int)getppid_fn(0);
  if (pp <= 0) return;
  for (int o = 64; o < task_struct_offset.comm_offset - 64; o += 8) {
    uint64_t a = *(uint64_t*)(t + o), b = *(uint64_t*)(t + o + 8);
    if (a != b || !kptr(a) || a == (uint64_t)t) continue;
    int po = *(int*)(t + o - 8) == pid ? o - 8 : *(int*)(t + o - 16) == pid ? o - 16 : 0;
    if (!po || !kptr(*(uint64_t*)(t + o + 48))) continue; /* +48: group_leader */
    if (*(int*)((uint8_t*)a + po + 4) != pp) continue;    /* tgid của cha */
    pid_off = po;
    rp_off = o;
    logk("dong doi: real_parent=%x pid=%x\n", o, po);
    return;
  }
}
/* người gọi giữ RCU. 0 = không rõ nguồn gốc */
/* 0.24.3: ksud của SukiSU 3.0.0 cấp / thu quyền root bằng một tiến trình con gọi setresuid(uid app quản lý, 0, 0). SukiSU chỉ nhìn uid thật nên coi đó là app
 * quản lý. App thật không bao giờ có euid 0, nên phân biệt được: "mượn danh" = uid thật là app quản lý mà euid = 0. Cho mượn để thu quyền root
 * hết hạn (tiến trình canh giờ không còn dòng dõi), nhưng RootGuardK không coi là app quản lý ở bất cứ chỗ nào. */
static inline int half_id(void* c) { return ksu && c && cred_id(c, cred_offset.uid_offset) && !cred_id(c, cred_offset.euid_offset); }
static int cur_half(void) { return ksu && rc_off > 0 && half_id(*(void**)((uintptr_t)current + rc_off)); }
#define CUR_MGR() (IS_MGR(current_uid()) && !cur_half())
static int is_ksud(void* t) {
  const char* c = (const char*)((uintptr_t)t + task_struct_offset.comm_offset);
  return starts(c, "lib") || !strcmp(c, "ksud");
}
static int lin_walk(void* t, int* anc) {
  *anc = 0;
  int lib = 0;
  for (int i = 0; rp_off && t && i < 24; i++) {
    void* c = *(void**)((uintptr_t)t + rc_off);
    uint32_t uid = c ? cred_id(c, cred_offset.uid_offset) : 0;
    if (IS_MGR(uid) && !half_id(c)) {
      *anc |= lib;
      return 1;
    }
    if (sg_app_uid && uid == sg_app_uid) return 2;
    if (i && !strcmp((const char*)((uintptr_t)t + task_struct_offset.comm_offset), ksu ? "ksud" : "apd")) *anc = 1;
    /* app SukiSU chạy trình cài module từ tệp lib….so của nó (bản chính thức đặt tên ngẫu nhiên) */
    if (i && ksu && starts((const char*)((uintptr_t)t + task_struct_offset.comm_offset), "lib")) lib = 1;
    void* p = *(void**)((uintptr_t)t + rp_off);
    if (!kptr((uint64_t)p) || p == t || *(int*)((uintptr_t)p + pid_off) <= 1) break;
    t = p;
  }
  return 0;
}
static int cur_lin(int* anc) {
  *anc = 0;
  if (!rp_off) lin_setup();
  if (!rcu_lock_fn || !rcu_unlock_fn) return 0;
  rcu_lock_fn();
  int w = lin_walk(current, anc);
  rcu_unlock_fn();
  return w;
}
static int cur_trusted(void) {
  int anc, w = cur_lin(&anc);
  return anc ? 0 : w;
}
/* "Phiếu" cấp root: ksud do chính app quản lý gọi (dòng dõi sạch, không phải script module) mở ghi temporary-root/state.lock ngay trước khi đẻ tiến trình con
 * mượn danh. Nhớ đúng tiến trình đó; chỉ con ruột của nó mới được cấp root. Không dựa vào tên tiến trình (ai cũng tự đổi được). */
static void* tk_task;
static int tk_pid;
static int ksud_child(void) {
  int ok = 0, anc;
  if (!rp_off || !tk_task || !rcu_lock_fn || !rcu_unlock_fn) return 0;
  rcu_lock_fn();
  void* p = *(void**)((uintptr_t)current + rp_off);
  if (p == tk_task && *(int*)((uintptr_t)p + pid_off) == tk_pid) ok = lin_walk(p, &anc) == 1 && !anc;
  rcu_unlock_fn();
  return ok;
}
static int ident_guard(uint32_t sid, uint32_t tuid) {
  uint32_t len = 0;
  char* ctx = 0;
  if (tuid != (uint32_t)-1 && IS_MGR(tuid)) return 2;
  if (sg_app_uid && tuid == sg_app_uid) return 3; /* 0.21: app Root Guard (nơi gõ PIN) luôn được bảo vệ, không phụ thuộc danh sách, không tắt được */
  if (tuid != (uint32_t)-1 && tuid >= 10000)
    for (int i = 0; i < pa_n; i++)
      if (pa_app[i] == tuid % 100000) return 3;
  if (!sid || !secid_to_secctx_fn || sid_ctx(sid, &ctx, &len) || !ctx) return 0;
  int z = is_guarded_ctx(ctx, len);
  ctx_free(ctx, len);
  return z ? 1 : 0;
}
/* 0.24.8: Android chạy lại zygote giữa chừng (system_server sập, khởi động mềm). Zygisk theo dõi init từ lúc khởi động, phải gắn vào zygote MỚI;
 * nó đã dừng zygote trước khi gắn, ta từ chối là zygote đứng mãi và máy treo. Nên: ai đã gắn vào init/zygote TRƯỚC khi khoá thì được nhớ lại
 * (cùng tiến trình cha còn sống), sau đó chỉ kẻ đó và con nó được gắn, và chỉ vào zygote chưa mở app nào. zygote đang chạy vẫn khoá với mọi kẻ. */
#define N_QUEN 8
struct task_key { void* t; int pid; };
static struct task_key quen[N_QUEN], zyg_cu[N_QUEN];
static int n_quen, i_zyg;
static int tsk_pid(void* t) { return pid_off ? *(int*)((uintptr_t)t + pid_off) : 0; }
static void* tk_cha(void* t) { void* p = rp_off ? *(void**)((uintptr_t)t + rp_off) : 0; return p && kptr((uint64_t)p) ? p : 0; }
/* luồng bất kỳ -> luồng chính (group_leader nằm sau real_parent 48 byte, lin_setup đã kiểm) */
static void* tsk_dau(void* t) { void* g = rp_off ? *(void**)((uintptr_t)t + rp_off + 48) : 0; return g && kptr((uint64_t)g) ? g : t; }
static int tk_co(struct task_key* k, int n, void* t) {
  for (int i = 0; t && i < n; i++) if (k[i].t == t && k[i].pid == tsk_pid(t)) return 1;
  return 0;
}
static void quen_nho(void) { /* gọi lúc chưa khoá, khi root gắn vào init hoặc zygote */
  lin_setup();
  if (!rp_off || !rcu_lock_fn || !rcu_unlock_fn) return;
  rcu_lock_fn();
  void* t = tsk_dau(current);
  for (int i = 0; t && i < 2; i++, t = tk_cha(t)) {
    if (tsk_pid(t) <= 1) break;
    if (!tk_co(quen, n_quen, t) && n_quen < N_QUEN) { quen[n_quen].t = t; quen[n_quen].pid = tsk_pid(t); n_quen++; }
  }
  rcu_unlock_fn();
}
static int quen_cur(void) { /* tiến trình hiện tại là kẻ đã nhớ, hoặc con cháu gần của nó */
  int ok = 0;
  if (!n_quen || !rp_off || !rcu_lock_fn || !rcu_unlock_fn) return 0;
  rcu_lock_fn();
  void* t = tsk_dau(current);
  for (int i = 0; !ok && t && i < 4 && tsk_pid(t) > 1; i++, t = tk_cha(t)) ok = tk_co(quen, n_quen, t);
  rcu_unlock_fn();
  return ok;
}
static void zyg_da_dung(void) { /* zygote vừa đẻ ra system_server hay một app: từ nay khoá hẳn */
  lin_setup();
  if (!rp_off || !rcu_lock_fn || !rcu_unlock_fn) return;
  rcu_lock_fn();
  void* t = tk_cha(tsk_dau(current));
  if (t && tsk_pid(t) > 1 && !tk_co(zyg_cu, N_QUEN, t)) { zyg_cu[i_zyg].t = t; zyg_cu[i_zyg].pid = tsk_pid(t); i_zyg = (i_zyg + 1) % N_QUEN; }
  rcu_unlock_fn();
}
/* t: zygote (đã biết miền). Gọi khi đang giữ RCU hoặc t còn được giữ */
static int zyg_moi(void* t) { void* c = tk_cha(t); return c && tsk_pid(c) == 1 && !tk_co(zyg_cu, N_QUEN, t); }
static int pid_guard(int pid, uint32_t* tu_out) {
  if (!find_task_fn || !rcu_lock_fn || !rcu_unlock_fn || pid <= 0) return 0;
  uint32_t sid, tuid;
  int anc, lin = 0;
  rcu_lock_fn();
  void* t = find_task_fn(pid);
  task_ident(t, &sid, &tuid);
  if (t && !tuid && zyg_sealed) lin = lin_walk(t, &anc) || tk_co(quen, n_quen, t);
  rcu_unlock_fn();
  if (tu_out) *tu_out = tuid;
  int g = ident_guard(sid, tuid);
  return g ? g : lin ? 4 : 0;
}
/* loại bảo vệ g (đã biết) + uid đích tu: tiến trình hiện tại có bị cấm chạm vào không */
static int guard_deny(int g, uint32_t tu) {
  if (!g) return 0;
  if (g == 2 && CUR_MGR()) return 0; /* APatch tự chạm vào chính nó thì được */
  if (g == 4) /* shell root do APatch / app Root Guard mở: chèn mã vào đó là mượn được dòng dõi của nó */
    return cur_is_su_dom() && !cur_trusted() && !quen_cur();
  if (g == 3) {
    /* chính app đó (cùng app id) được chạm vào mình. Trình ghi lỗi crash_dump chạy bằng uid của app bị lỗi nên cũng rơi vào đây;
     * không miễn theo tên miền nữa (0.21): root tự đổi sang miền crash_dump là đọc được bộ nhớ app. */
    return current_uid() % 100000 != tu % 100000;
  }
  if (g == 1 && !zyg_sealed) return 0; /* giai đoạn Zygisk chèn mã lúc khởi động */
  if (g == 1) {
    /* crash_dump (trình ghi tombstone của Android) chỉ đọc để ghi báo cáo lỗi, không chèn được mã.
     * Chặn nó làm hỏng báo cáo lỗi của hệ thống. Vẫn chặn với app APatch. */
    char dom[40];
    if (cur_is_zygote_domain(dom, sizeof(dom)) >= 0 && ctx_is(dom, 40, "u:r:crash_dump:s0")) return 0;
  }
  return 1;
}
static int guard_hit(int pid, int* kind) {
  uint32_t tu = (uint32_t)-1;
  *kind = pid_guard(pid, &tu);
  if (!guard_deny(*kind, tu)) return 0;
  if (*kind == 1 && zyg_sealed && quen_cur()) {
    rcu_lock_fn();
    void* t = find_task_fn(pid);
    int moi = t && zyg_moi(t);
    rcu_unlock_fn();
    if (moi) return 0;
  }
  return 1;
}

/* tên tiến trình của pid khác (đọc an toàn dưới RCU); 0 nếu không đọc được */
static int pid_comm(int pid, char* out) {
  out[0] = 0;
  if (!find_task_fn || !rcu_lock_fn || !rcu_unlock_fn || pid <= 0) return 0;
  rcu_lock_fn();
  void* t = find_task_fn(pid);
  if (t) {
    const char* c = (const char*)((uintptr_t)t + task_struct_offset.comm_offset);
    int i;
    for (i = 0; i < 15 && c[i]; i++) out[i] = c[i];
    out[i] = 0;
  }
  rcu_unlock_fn();
  return out[0] != 0;
}


/* KernelPatch trên máy này không tính pid_offset, nên lấy PID qua hàm của kernel */
static int cur_pid(void) {
  if (task_pid_nr_ns_fn) return task_pid_nr_ns_fn(current, 0 /* PIDTYPE_PID */, 0);
  if (task_struct_offset.pid_offset > 0) return *(int*)((uintptr_t)current + task_struct_offset.pid_offset);
  return -1;
}
static inline const char* cur_comm(void) {
  return (const char*)((uintptr_t)current + task_struct_offset.comm_offset);
}
static inline uint32_t cred_id(void* cred, int16_t off) {
  return *(uint32_t*)((uintptr_t)cred + off);
}

static void record(uint8_t kind, uint32_t uid, uint32_t extra, const char* path) {
  if (kind >= EV_MAX) return;
  uint32_t n = ++seq;
  counts[kind]++;
  struct rgk_ev* e = &ring[n % RING];
  e->seq = n;
  e->kind = kind;
  e->pid = cur_pid();
  e->uid = uid;
  e->extra = extra;
  const char* c = cur_comm();
  int i;
  /* ký tự điều khiển (\n…) thành '?': tên tệp/tiến trình do kẻ tấn công đặt không chèn được dòng giả vào dmesg */
  for (i = 0; i < 15 && c[i]; i++) e->comm[i] = (unsigned char)c[i] < 0x20 || c[i] == 0x7f ? '?' : c[i];
  e->comm[i] = 0;
  i = 0;
  if (path)
    for (; i < (int)sizeof(e->path) - 1 && path[i]; i++)
      e->path[i] = (unsigned char)path[i] < 0x20 || path[i] == 0x7f ? '?' : path[i];
  e->path[i] = 0;
  int pr = 0;
  if (ev_loud[kind]) {
    if (printk_budget > 0) { printk_budget--; pr = 1; }
    else if (kind == EV_SU_GRANT && su_grant_budget > 0) { su_grant_budget--; pr = 1; }
    else if (kind == EV_MAINT_BLK && maint_budget > 0) { maint_budget--; pr = 1; }
  }
  if (pr) {
    logk("%s pid=%d comm=%s uid=%u extra=%u %s\n", ev_name[kind], e->pid, e->comm, uid, extra, e->path);
  }
}

/* ---------- 1. giả danh UID APatch: commit_creds ---------- */
static void* commit_creds_fn;
/* KernelPatch không phải lúc nào cũng dò được real_cred (nhân 4.19 của Debian: trỏ nhầm sang ô khác, nên bảo vệ bộ nhớ app im lặng mất tác dụng).
 * real_cred nằm ngay trước cred và bình thường hai ô trỏ cùng một chỗ: kiểm trên tiến trình hiện tại, sai thì lấy ô trước cred. */
static void cred_setup(void) {
  uint8_t* t = (uint8_t*)current;
  int c = task_struct_offset.cred_offset;
  rc_off = task_struct_offset.real_cred_offset;
  if (c <= 8) return;
  void* p = *(void**)(t + c);
  if (rc_off > 0 && *(void**)(t + rc_off) == p && rc_off != c) return;
  int old = rc_off;
  rc_off = *(void**)(t + c - 8) == p ? c - 8 : c;
  logk("real_cred: %x -> %x (cred %x)\n", old, rc_off, c);
}

/* 0.21: nhân dựng bằng LTO (GKI 5.10) nhúng commit_creds vào setresuid nên móc ở đó không thấy gì. cap_task_fix_setuid(new, old, flags) được gọi qua
 * con trỏ của bảng LSM ở mọi đường setuid/setreuid/setresuid/setfsuid nên không nhúng được. Giữ cả hai: su của KernelPatch gọi thẳng
 * commit_creds. */
static void* fixsu_fn;
/* 0.22: trên Red Magic 5G (4.19) cap_task_fix_setuid móc được mà không chạy lần nào, dù cùng nhân đó trong máy ảo thì chạy. Móc thêm
 * security_task_fix_setuid (nhân gọi thẳng). Một trong ba chốt chạy là đủ chặn; chỉ chốt ngoài cùng ghi sự kiện để khỏi trùng. */
static void* secsu_fn;
static char load_ev[24] = "-";
static int64_t maint_until;
static int maint_now(void);
static int load_at = -1;
static int hooked_hit(uint32_t m) { return (*(volatile uint32_t*)&hk[2] & m) != 0; }
/* 1 = phải từ chối */
static int cred_check(void* newc, int main) {
  if (idle || !newc) return 0;
  uint32_t nu = cred_id(newc, cred_offset.uid_offset);
  uint32_t ne = cred_id(newc, cred_offset.euid_offset);
  uint32_t nf = cred_id(newc, cred_offset.fsuid_offset);
  if (nu >= 1000 && !current_uid()) { /* con của zygote đổi sang uid app */
    char d1[40];
    if (cur_is_zygote_domain(d1, sizeof(d1)) == 1 && starts(d1, "u:r:zygote:s0")) zyg_da_dung();
  }
  if (!zyg_sealed && nu == 1000) {
    char d0[40];
    if (cur_is_zygote_domain(d0, sizeof(d0)) == 1 && starts(d0, "u:r:zygote:s0")) {
      zyg_sealed = 1;
      logk("system_server da tao - khoa zygote tu day\n");
    }
  }
  uint32_t target = 0;
  if (IS_MGR(nu))
    target = nu;
  else if (IS_MGR(ne))
    target = ne;
  else if (IS_MGR(nf))
    target = nf;
  uint32_t cu = current_uid();
  if (!target) {
    /* 0.21: uid của app Root Guard cũng không ai tự đổi sang được (dòng dõi ở trên dựa vào nó). Chỉ xét tiến trình su. */
    uint32_t a = sg_app_uid;
    if (!a || !zyg_sealed || !enforce || !abort_creds_fn || cu == a || (nu != a && ne != a && nf != a)) return 0;
    if (!cur_is_su_dom() || cur_trusted()) return 0;
    record(EV_SETUID_BLK, cu, a, "(uid app Root Guard)");
    return 1;
  }
  if (IS_MGR(cu) && !cur_half()) return 0; /* đã là APatch */
  if (ksu && target == nu && !ne && !nf && (!cu || cur_half())) return 0; /* ksud mượn danh: không được tin, xem half_id */
  char dom[56];
  int z = cur_is_zygote_domain(dom, sizeof(dom));
  if (z == 1) {
    const char* c = cur_comm();
    int normal = !strcmp(c, "main") || !strcmp(c, "usap64") || !strcmp(c, "usap32") || !strcmp(c, "zygote64") ||
                 !strcmp(c, "zygote") || starts(c, "installd") || starts(c, "dex2oat") || starts(c, "profman") ||
                 starts(c, "dexoptanalyzer");
    if (main) record(normal ? EV_SETUID_OK : EV_SETUID_SUS, cu, target, dom);
    return 0;
  }
  /* không xác định được miền -> không chặn (tránh khoá nhầm), chỉ ghi */
  if (enforce && z == 0 && abort_creds_fn) {
    record(EV_SETUID_BLK, cu, target, dom);
    return 1;
  }
  if (main) record(EV_SETUID_SUS, cu, target, dom);
  return 0;
}
static void commit_creds_before(hook_fargs1_t* args, void* udata) { hit(udata);
  if (!cred_check((void*)args->arg0, !hooked_hit(0x82))) return;
  abort_creds_fn((void*)args->arg0);
  args->skip_origin = 1;
  args->ret = (uint64_t)(long)-1; /* -EPERM */
}
static void fix_setuid_before(hook_fargs4_t* args, void* udata) { hit(udata);
  if (!cred_check((void*)args->arg0, !hooked_hit(0x80))) return;
  args->skip_origin = 1; /* người gọi tự abort_creds khi nhận mã lỗi */
  args->ret = (uint64_t)(long)-1;
}
static void sec_setuid_before(hook_fargs4_t* args, void* udata) { hit(udata);
  if (!cred_check((void*)args->arg0, 1)) return;
  args->skip_origin = 1;
  args->ret = (uint64_t)(long)-1;
}

/* ---------- kết xuất: root mở /dev/.rgk_status_<mã> -> in toàn bộ vào dmesg ---------- */
static void dump_events(const char* tag) {
  printk("rgk-dump%s begin RootGuardK %s\n", tag, MYKPM_VERSION);
  printk("rgk-dump%s mode %s domain_fn=%d task_fn=%d setprocattr=%d vm_writev=%d vm_readv=%d\n", tag,
         enforce ? "CHAN" : "THEO_DOI", (task_getsecid_fn && secid_to_secctx_fn && abort_creds_fn) ? 1 : 0,
         (find_task_fn && rcu_lock_fn) ? 1 : 0, setprocattr_fn ? 1 : 0, vmw_hooked, vmr_hooked);
  printk("rgk-dump%s lock %s maint_left=%d file_off=%d boot_parts=%d hooks=%d\n", tag,
         !lock_hooks ? "KHONG" : lock_active() ? "KHOA" : "MO", maint_left(), file_off_ok, nprot, lock_hooks);
  {
    int anc, w = cur_lin(&anc);
    printk("rgk-dump%s lock3 lv=%d me=%d anc=%d lin=%d fd=%d uid=%d self=%d\n", tag, lock_on() ? maint_now() : 0, w, anc, rp_off ? 1 : 0, fdl_fn ? 1 : 0, fixsu_fn || secsu_fn ? 1 : 0, sg_app_uid ? 1 : 0);
  }
  printk("rgk-dump%s lock4 sel=%x/%x sec=%x/%x khac=%x/%x kp=%x fs=%x/%x\n", tag, hk[0], hk_set[0], hk[1], hk_set[1], hk[2], hk_set[2], kpver,
         fixsu_fn ? *(uint32_t*)fixsu_fn : 0, secsu_fn ? *(uint32_t*)secsu_fn : 0); /* fs = lệnh đầu của hai hàm: 58000051 (hoặc 14…, 17…) là đã rẽ sang móc */
  printk("rgk-dump%s lock5 ev=%s at=%d now=%d\n", tag, load_ev, load_at, ktime_sec_fn ? (int)ktime_sec_fn() : -1); /* nạp kiểu gì, từ giây thứ mấy */
  printk("rgk-dump%s loghead n=%u h=%s\n", tag, lg_n, lg_head);
  printk("rgk-dump%s lock2 rdev=%d prot_err=%d zygote_sealed=%d kmod=%d ptac=%d av=%d disks=%d dm=%d hw=%d lsm=%d mota=%d nghi=1\n", tag, rdev_ok, prot_err, zyg_sealed, kmod_hooked, ptac_fn ? 1 : 0, lock_hooks ? 1 : 0, ndisk, bdev_hooked, rdev_ok && nprot && ndisk, lsm_hooks, mota_khoa() ? 2 : 1);
  {
    char pl[128];
    int pos = 0;
    pl[0] = 0;
    for (int i = 0; i < pa_n && pos < 110; i++) pos += sprintf(pl + pos, i ? ",%u" : "%u", pa_app[i]);
    printk("rgk-dump%s protect n=%d apps=%s\n", tag, pa_n, pa_n ? pl : "-");
  }
  printk("rgk-dump%s sugate hooked=%d loaded=%d err=%d uids=%d pin=%s totp=%d mode=%s open_left=%d sai=%d khoa_cung=%d pin_ok=%d cho=%d app=%u\n", tag,
         sg_hooked, sg_loaded, sg_lerr, sg_n, sg_v2 ? "pbkdf2" : (sg_pin ? "cksum" : "0"), sg_has_totp,
         sg_mode == 2 ? "pin+totp" : sg_mode == 1 ? "totp" : "pin", sg_open_left(), sg_total_fail, sg_hard,
         (sg_pin_ok_until && ktime_sec_fn && sg_pin_ok_until > ktime_sec_fn()) ? (int)(sg_pin_ok_until - ktime_sec_fn()) : 0,
         (sg_lock_until && ktime_sec_fn && sg_lock_until > ktime_sec_fn()) ? (int)(sg_lock_until - ktime_sec_fn()) : 0, sg_app_uid);
  printk("rgk-dump%s counts setuid_ok=%u SETUID_SUS=%u apatch_data=%u ap_write=%u BLOCK_WRITE=%u proc_mem=%u ptrace=%u "
         "SETUID_BLOCKED=%u ZYGOTE_BLOCKED=%u SETCON=%u SETCON_BLOCKED=%u VMWRITE_BLOCKED=%u LOCK_BLOCKED=%u "
         "MEM_BLOCKED=%u KMOD_BLOCKED=%u SU_GATED=%u SU_GRANT=%u MAINT_BLOCKED=%u\n",
         tag, counts[1], counts[2], counts[3], counts[4], counts[5], counts[6], counts[7], counts[8], counts[9],
         counts[10], counts[11], counts[12], counts[13], counts[14], counts[15], counts[16], counts[17], counts[18]);
  uint32_t last = seq;
  uint32_t first = last > RING ? last - RING + 1 : 1;
  for (uint32_t n = first; n && n <= last; n++) {
    struct rgk_ev* e = &ring[n % RING];
    if (e->seq != n) continue;
    printk("rgk-dump%s #%u %s pid=%d comm=%s uid=%u x=%u %s\n", tag, e->seq, ev_name[e->kind], e->pid, e->comm, e->uid,
           e->extra, e->path);
  }
  printk("rgk-dump%s end\n", tag);
}

/* ---------- 2-5. mở file: do_filp_open ---------- */
struct filename_hdr {
  const char* name;
  const char* uptr; /* NULL = nhân tự mở, không phải lệnh của chương trình */
};
struct open_flags_hdr {
  int open_flag;
};
static void* do_filp_open_fn;

#define RGK_O_WRITE (00000001 | 00000002 | 00000100 | 00001000) /* WRONLY|RDWR|CREAT|TRUNC */

static int is_crit_block(const char* p) {
  const char* q = 0;
  if (starts(p, "/dev/block/by-name/"))
    q = p + 19;
  else if (starts(p, "/dev/block/bootdevice/by-name/"))
    q = p + 30;
  if (!q) return 0;
  return !strcmp(q, "boot") || !strcmp(q, "vbmeta") || !strcmp(q, "recovery") || !strcmp(q, "dtbo") ||
         !strcmp(q, "boot_a") || !strcmp(q, "boot_b") || !strcmp(q, "vbmeta_a") || !strcmp(q, "vbmeta_b");
}


/* 0.22: superkey nằm dạng chữ thường trong boot đã vá, root nào cũng đọc được. Có superkey là ra lệnh "unlock", "maint het", gỡ RootGuardK hay
 * nạp KPM khác được. Từ khi máy lên, các lệnh đó chỉ nhận từ chính app APatch (nó gọi thẳng bằng uid của mình) hoặc từ shell do app APatch /
 * app Root Guard mở; tiến trình su khác cầm đúng superkey cũng không được. */
static int key_thief(void) { return enforce && zyg_sealed && !CUR_MGR() && cur_is_su_dom() && !cur_trusted(); }
/* thanh ghi lúc vào lệnh gọi. Nhân 6.18 bỏ bớt trường: struct pt_regs còn 320 byte (BTF nhân Red Magic 12 Pro), KernelPatch 0.14 vẫn tính 336 nên lệch 16 byte.
 * Xét khoảng cách tới đỉnh ngăn xếp để bản KernelPatch sau có tự sửa thì cũng không cộng thừa. */
static struct pt_regs* cur_regs(void) {
  uintptr_t r = (uintptr_t)_task_pt_reg(current);
  if (r && kver >= VERSION(6, 18, 0) && kver < VERSION(6, 19, 0) && ((r + 336) & (thread_size - 1)) == 0) r += 16;
  return (struct pt_regs*)r;
}
static int cur_sysno(void) {
  struct pt_regs* r = cur_regs();
  return r ? *(int*)((uintptr_t)r + 280) : -1; /* user_pt_regs (272), orig_x0, syscallno: như nhau từ 4.4 tới 6.12 */
}
/* SukiSU: tiến trình uid 0 nào cũng xin được cửa điều khiển của nó (gọi reboot với số bí mật có sẵn trong mã nguồn) rồi nạp / gỡ KPM, thêm luật
 * SELinux, tự khai mình là app quản lý. Từ khi máy lên, các lệnh đó chỉ nhận từ app quản lý hoặc shell do nó / app Root Guard mở. Không xét miền
 * SELinux: root lạ chèn mã vào một dịch vụ uid 0 (vold…) là mang miền của dịch vụ đó. ksud làm xong phần của nó trước khi zygote bị khoá. */
static int maint_now(void);
static void ksu_ioctl_b(hook_fargs2_t* a, void* u) {
  uint32_t c = (uint32_t)(kptr(a->arg0 & ~7ull) ? a->arg1 : a->arg0), /* SukiSU: (tệp, mã, …); KernelSU gốc: (mã, …) */
           n = c & 0xff;
  if (idle || !enforce || !zyg_sealed || ((c >> 8) & 0xff) != 'K') return;
  if (n != 4 && n != 12 && n != 14 && n != 44 && n != 103 && n != 200) return; /* sepolicy, hồ sơ app, tính năng, phần mở rộng, hai số cũ */
  if (CUR_MGR() || cur_trusted() || maint_now() == 2) return;
  if (n == 12 && (sg_hooked & 16) && cur_half()) return; /* xét ở ksu_prof_b, trên bản đã chép vào nhân */
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-1;
  record(EV_LOCK_BLK, current_uid(), n, "(lenh SukiSU tu root la)");
}
/* 0.24.6: cấu hình SuSFS của app SukiSU nằm trong script module, chạy sau khi đã khoá. Đánh dấu cây tiến trình mà init chạy ra (ksud lúc khởi động) bằng một
 * bit trong thread_info.flags: con cháu thừa kế khi fork, kể cả khi mồ côi; su của app không có, root lạ không tự đặt được (không mượn được miền init). Bit 47:
 * nhân dùng tới 27, SuSFS 33-35. */
#define RGK_TIF_BOOT (1ull << 47)
static void ksu_init_b(hook_fargs0_t* a, void* u) { if (!idle) __atomic_fetch_or((uint64_t*)current, RGK_TIF_BOOT, __ATOMIC_RELAXED); }
/* 0.24.5: nhân có SuSFS. Lệnh của nó đi qua reboot(MAGIC1, 0xFAFAFAFA, lệnh) và chỉ đòi uid 0: root lạ dùng được là giấu tệp khỏi bộ quét, hoặc tráo tệp
 * mà rguard đọc (open_redirect). Lệnh chỉ xem (0x555e.) thì cho. Script module cấu hình SuSFS lúc khởi động (trước khi khoá) vẫn chạy như cũ. */
static void ksu_reboot_b(hook_fargs4_t* a, void* u) {
  if (idle || !enforce || !zyg_sealed || (uint32_t)a->arg1 != 0xFAFAFAFAu || ((uint32_t)a->arg2 >> 4) == 0x555e) return;
  if (CUR_MGR() || cur_trusted() || maint_now() == 2) return;
  if ((*(volatile uint64_t*)current & RGK_TIF_BOOT) && (uint32_t)a->arg2 != 0x555c0) return; /* script module do init chạy: trừ lệnh tráo tệp */
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-1;
  record(EV_LOCK_BLK, current_uid(), 7, "(lenh SuSFS tu root la)");
}
/* 0.24.7: nhân dựng sẵn NoMount (tráo đường dẫn không cần mount). Nó chỉ đòi CAP_SYS_ADMIN: root lạ dùng được là tráo hay giấu tệp hệ thống với mọi app.
 * nomount_gac(lệnh): chỉ gọi cho lệnh đổi luật, lệnh xem thì không. Nhân dựng NoMount bản gốc không có hàm đó: chặn cả cửa (nm_key_preparse, báo ENODEV). */
static int nm_la(void) {
  if (idle || !enforce || !zyg_sealed || CUR_MGR() || cur_trusted() || maint_now() == 2) return 0;
  return !(*(volatile uint64_t*)current & RGK_TIF_BOOT);
}
static void nm_gac_b(hook_fargs1_t* a, void* u) {
  if (!nm_la()) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)(u ? -19 : -1);
  record(EV_LOCK_BLK, current_uid(), 8, "(luat NoMount tu root la)");
}
static void do_filp_open_before(hook_fargs3_t* args, void* udata) { hit(udata);
  if (idle) {
    struct filename_hdr* fi = (struct filename_hdr*)args->arg1;
    if (idle_moi) return;
    if (fi && fi->name && starts(fi->name, "/dev/.rgk_") && current_uid() == 0) {
      if (!fi->uptr && !strcmp(fi->name, "/dev/.rgk_moi")) idle_moi = 1; /* chỉ nhận lần mở từ trong nhân */
      else if (starts(fi->name, "/dev/.rgk_nghi_")) printk("rgk-dump_%s nghi %d\n", fi->name + 15, ktime_sec_fn ? (int)(idle_at + RGK_NGHI_S - ktime_sec_fn()) : 0);
      return;
    }
    if (!ktime_sec_fn || ktime_sec_fn() < idle_at + RGK_NGHI_S) return;
    thuc_day();
    return;
  }
  struct filename_hdr* fn = (struct filename_hdr*)args->arg1;
  struct open_flags_hdr* op = (struct open_flags_hdr*)args->arg2;
  if (!fn || !fn->name) return;
  if (!fn->uptr && cur_sysno() == 45 && key_thief()) { /* KernelPatch mở hộ tệp KPM để nạp */
    args->skip_origin = 1;
    args->ret = (uint64_t)(long)-13;
    record(EV_LOCK_BLK, current_uid(), 1, "(nap KPM bang superkey)");
    return;
  }
  if (fn->name[0] != '/') return;
  const char* p = fn->name;
  int wr = op ? (op->open_flag & RGK_O_WRITE) : 0;
  if (sg_until && ktime_sec_fn && !sg_busy && ktime_sec_fn() >= sg_until) {
    sg_busy = 1;
    sg_until = 0;
    sg_apply(); /* hết thời gian mở cổng: rút uid khỏi danh sách su */
    sg_busy = 0;
  }
  if (!sg_loaded && !sg_busy && ktime_sec_fn && current_uid() == 0) {
    int64_t now = ktime_sec_fn();
    if (now >= sg_next_try) {
      sg_next_try = now + 1;
      sg_busy = 1;
      sg_load();
      sg_busy = 0;
    }
  }

  if (p[1] == 'd' && starts(p, "/data/")) {
    if (starts(p, "/data/data/me.bmax.apatch") || starts(p, "/data/user/0/me.bmax.apatch") ||
        starts(p, "/data/user_de/0/me.bmax.apatch")) {
      uint32_t cu = current_uid();
      if (CUR_MGR() || cu == 1000) return;
      /* chỉ báo chỗ nhạy cảm (shared_prefs chứa super_key_enc); bỏ qua cache/main.jar của dịch vụ root APatch */
      const char* q = p + 6;
      while (*q && !starts(q, "me.bmax.apatch")) q++;
      if (*q) q += 14; /* q -> sau tên gói */
      if (starts(q, "/shared_prefs") || starts(q, "/databases") || starts(q, "/files") || starts(q, "/no_backup"))
        record(EV_APDATA, cu, wr ? 1 : 0, p);
      return;
    }
    /* 0.22: KernelPatch tìm uid app APatch bằng cách TỰ đọc packages.list ngay trong tiến trình vừa gọi "kp event" / "reload-cfg". Root lạ
     * dựng /data giả (không gian mount riêng, chroot) rồi gọi là khai được uid của mình thành APatch. Hệ thống đổi packages.list thì
     * KernelPatch đọc lại trong system_server, nên bỏ lần đọc hộ tiến trình su không mất gì. */
    if (!fn->uptr && enforce && zyg_sealed && (!strcmp(p, "/data/system/packages.list") || !strcmp(p, "/data/system/packages.list.tmp")) &&
        cur_is_su_dom()) {
      args->skip_origin = 1;
      args->ret = (uint64_t)(long)-13;
      return;
    }
    if (wr && starts(p, "/data/adb/ap/") && !starts(p, "/data/adb/ap/log/")) {
      record(EV_APWRITE, current_uid(), 1, p);
    }
    return;
  }
  if (wr && p[1] == 'd' && starts(p, "/dev/block/") && is_crit_block(p)) {
    /* khi khoá, lớp sau (do_filp_open_after) sẽ chặn; ở đây chỉ ghi lại khi đang mở bảo trì / mở khoá */
    if (!lock_active() || !file_off_ok) record(EV_BLKWRITE, current_uid(), 1, p);
    return;
  }
  if (p[1] == 'd' && starts(p, "/dev/.rgk_su_") &&
      (current_uid() == 0 || (sg_app_uid && current_uid() == sg_app_uid))) {
    /* kênh mở cổng cho tiến trình root (WebUI) và app Root Guard: /dev/.rgk_su_<hex của "bí mật [phút]"> */
    int is_app = current_uid() != 0;
    char arg[160];
    const char* q = p + 13;
    int n = rg_unhex(&q, (unsigned char*)arg, sizeof(arg) - 1);
    arg[n] = 0;
    char m[96];
    if (!sg_loaded && !is_app) sg_load();
    if (!sg_loaded && is_app) {
      for (int i = 0; i < n; i++) {
        arg[i] = 0;
        asm volatile("" ::: "memory");
      }
      args->skip_origin = 1;
      args->ret = (uint64_t)(long)-11; /* EAGAIN: chưa nạp cấu hình cổng */
      return;
    }
    int rc = sg_unlock(arg, m, sizeof(m));
    for (int i = 0; i < n; i++) {
      arg[i] = 0;
      asm volatile("" ::: "memory");
    }
    if (is_app) {
      /* app không đọc được dmesg: trả kết quả bằng mã lỗi của lệnh open */
      int64_t now = ktime_sec_fn ? ktime_sec_fn() : 0;
      long e = rc == 0 ? -17 /* EEXIST: đã mở */ : rc == -2 ? -11 /* EAGAIN */ : !SG_SET() ? -19 /* ENODEV: chưa cài */
               : sg_hard ? -1 /* EPERM: khoá tới khi khởi động lại */
               : (sg_lock_until && now < sg_lock_until) ? -16 /* EBUSY: đang khoá tạm */ : -13 /* EACCES: sai */;
      args->skip_origin = 1;
      args->ret = (uint64_t)e;
    }
    return;
  }
  if (p[1] == 'd' && starts(p, "/dev/.rgk_sp_") && current_uid() == 0) {
    char arg[80];
    const char* q = p + 13;
    int n = rg_unhex(&q, (unsigned char*)arg, sizeof(arg) - 1);
    arg[n] = 0;
    if (!sg_loaded) sg_load();
    sg_pin_only(arg);
    for (int i = 0; i < n; i++) {
      arg[i] = 0;
      asm volatile("" ::: "memory");
    }
    return;
  }
  if (p[1] == 'd' && starts(p, "/dev/.rgk_log_") && current_uid() == 0) {
    const char* q = p + 14;
    unsigned char lh[32], d[32];
    if (rg_unhex(&q, lh, 32) == 32 && !*q) {
      char buf[129];
      for (int i = 0; i < 64; i++) buf[i] = lg_head[i];
      rg_tohex(lh, 32, buf + 64);
      rg_sha256 c;
      rg_sha256_init(&c);
      rg_sha256_update(&c, (const unsigned char*)buf, 128);
      rg_sha256_final(&c, d);
      rg_tohex(d, 32, lg_head);
      lg_n++;
      /* in ra dmesg để console-ramoops (pstore) giữ đầu chuỗi qua lần khởi động lại. Mức KERN_ERR (3): sau khi init
       * chạy, console_loglevel thường là 4 (printk "4 4 1 4") nên dòng ở mức mặc định (4) không tới console/pstore
       * (0.16 chỉ giữ được neo đầu phiên). */
      printk("\0013rgk: loghead n=%u h=%s\n", lg_n, lg_head);
    }
    return;
  }
  if (p[1] == 'd' && !strcmp(p, "/dev/.rgk_sgclose") &&
      (current_uid() == 0 || (sg_app_uid && current_uid() == sg_app_uid))) {
    sg_pin_ok_until = 0;
    sg_until = 0;
    sg_apply();
    return;
  }
  if (p[1] == 'd' && !strcmp(p, "/dev/.rgk_mota_xong") && current_uid() == 0) {
    mota_xong = 1;
    return;
  }
  if (p[1] == 'd' && !strcmp(p, "/dev/.rgk_mtclose") && current_uid() == 0) { /* chỉ ĐÓNG được bảo trì (như seal), không mở được */
    if (maint_now()) logk("BAO_TRI dong\n");
    maint_until = 0;
    return;
  }
  if (p[1] == 'd' && !strcmp(p, "/dev/.rgk_sgreload") && current_uid() == 0) {
    sg_loaded = 0;
    sg_load();
    return;
  }
  if (p[1] == 'd' && starts(p, "/dev/.rgk_status") && current_uid() == 0) {
    if (!nprot && file_off_ok && lock_hooks) prot_parts_setup();
    if (!sg_loaded) sg_load();
    dump_events(p + 16);
    return;
  }
  if (p[1] == 'p' && starts(p, "/proc/") && p[6] >= '0' && p[6] <= '9') {
    const char* q = p + 6;
    int target = 0;
    while (*q >= '0' && *q <= '9') target = target * 10 + (*q++ - '0');
    if (!strcmp(q, "/mem") && target != cur_pid()) {
      char tc[16];
      int gk;
      pid_comm(target, tc);
      if (guard_hit(target, &gk) && enforce) {
        args->skip_origin = 1;
        args->ret = (uint64_t)(long)-13; /* ERR_PTR(-EACCES) */
        record(gk >= 2 ? EV_MEM_BLK : EV_ZYG_BLK, current_uid(), target, p);
        return;
      }
      record(EV_PROCMEM, current_uid(), target, p);
      return;
    }
    return;
  }
}

/* ---------- 7. tự đổi miền SELinux: security_setprocattr ----------
 * kernel < 5.1: (name, value, size); từ 5.1: (lsm, name, value, size) */
static int spa_has_lsm;
/* miền không ai được tự nhận */
static int no_take_ctx(const char* v, int i) {
  return is_guarded_ctx(v, i) || ctx_is(v, i, "u:r:init:s0") || ctx_is(v, i, "u:r:kernel:s0") || ctx_is(v, i, "u:r:vendor_modprobe:s0") ||
         ctx_is(v, i, "u:r:modprobe:s0") || ctx_is(v, i, "u:r:ueventd:s0") || ctx_is(v, i, "u:r:update_engine:s0") ||
         ctx_is(v, i, "u:r:crash_dump:s0");
}
static int su_ctx(const char* d);
static int borrowed(const char* d);
static int bor_name(const char* d, char* o);
static void bor_add(const char* v);
#define RGK_NBOR 24
static int nbor;
static char bor[RGK_NBOR][32];
static void setprocattr_before(hook_fargs4_t* args, void* udata) { hit(udata);
  args->local.data0 = 0;
  if (idle) return;
  const char* name = (const char*)(spa_has_lsm ? args->arg1 : args->arg0);
  const char* val = (const char*)(spa_has_lsm ? args->arg2 : args->arg1);
  long size = (long)(spa_has_lsm ? args->arg3 : args->arg2);
  if (!name || !val || size <= 0) return;
  int cur = !strcmp(name, "current"), ex = !strcmp(name, "exec");
  if (!cur && !ex) return;
  char v[48];
  int i;
  for (i = 0; i < (int)sizeof(v) - 1 && i < size && val[i]; i++) v[i] = val[i];
  v[i] = 0;
  uint32_t cu = current_uid();
  if (no_take_ctx(v, i)) {
    /* chỉ init được đưa tiến trình vào zygote/installd (khi khởi động/khởi động lại dịch vụ) */
    char dom[48];
    cur_is_zygote_domain(dom, sizeof(dom));
    if (ctx_is(dom, 48, "u:r:init:s0")) return;
    if (enforce) {
      args->skip_origin = 1;
      args->ret = (uint64_t)(long)-13; /* -EACCES */
      record(EV_SETCON_BLK, cu, ex, v);
      return;
    }
  }
  if (cu == 0) {
    /* init đặt miền cho dịch vụ nó khởi chạy (setexeccon) - bình thường, không ghi */
    char dom2[48];
    cur_is_zygote_domain(dom2, sizeof(dom2));
    if (ctx_is(dom2, 48, "u:r:init:s0") || ctx_is(dom2, 48, "u:r:vendor_init:s0")) return;
    record(EV_SETCON, cu, ex, v);
  }
  if (!su_ctx(v) && !borrowed(v) && cur_is_su_dom()) {
    if (nbor >= RGK_NBOR && enforce) { /* bảng đầy: đổ rác cho đầy rồi mới mượn miền thật cũng không được */
      args->skip_origin = 1;
      args->ret = (uint64_t)(long)-13;
      record(EV_SETCON_BLK, cu, ex, v);
      return;
    }
    args->local.data0 = 1;
  }
}
static void setprocattr_after(hook_fargs4_t* args, void* udata) {
  if (!args->local.data0 || (long)args->ret <= 0) return; /* miền không có thật thì nhân trả lỗi: không ghi */
  const char* val = (const char*)(spa_has_lsm ? args->arg2 : args->arg1);
  long size = (long)(spa_has_lsm ? args->arg3 : args->arg2);
  char v[48];
  int i;
  for (i = 0; i < (int)sizeof(v) - 1 && i < size && val[i]; i++) v[i] = val[i];
  v[i] = 0;
  bor_add(v);
}

/* ---------- 7b. lệnh su của KernelPatch (0.22) ----------
 * Supercall SU, SU_TASK và "kp -Z <miền> -u <uid>" cho MỌI tiến trình root (không cần superkey) tự chọn uid và miền SELinux. SU_TASK còn ghi thẳng
 * vào cred của tiến trình đích, không qua commit_creds. Không chặn thì root lạ thành "app APatch" rồi ra lệnh tắt RootGuardK. Chỉ app APatch
 * thật được miễn. Các hàm dưới đây của nhân được KernelPatch gọi trên đường đó. */
static void *ovr_fn, *s2s_fn, *mdup_fn;
static void (*kfree_fn)(const void*);
/* 1 = từ chối; 0 = cho, và nhớ miền đã mượn */
static int take_ctx(const char* c) {
  char v[48], dom[40];
  int i;
  if (!c || !enforce || idle || CUR_MGR()) return 0;
  for (i = 0; i < 47 && c[i]; i++) v[i] = c[i];
  v[i] = 0;
  if (cur_is_zygote_domain(dom, sizeof(dom)) >= 0 && (ctx_is(dom, 40, "u:r:init:s0") || ctx_is(dom, 40, "u:r:kernel:s0"))) return 0;
  if (no_take_ctx(v, i)) {
    record(EV_SETCON_BLK, current_uid(), 2, v);
    return 1;
  }
  if (!su_ctx(v) && !borrowed(v) && starts(v, "u:r:")) {
    if (nbor >= RGK_NBOR) return 1;
    bor_add(v);
  }
  return 0;
}
static void ovr_ctx_b(hook_fargs2_t* a, void* u) { hit(u); /* set_security_override_from_ctx(cred, ctx) */
  if (!take_ctx((const char*)a->arg1)) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-1;
}
static void sctx_sid_b(hook_fargs3_t* a, void* u) { /* security_secctx_to_secid(ctx, len, sid): "đổi miền mặc định của su" đi qua đây */
  if (idle || !a->arg0 || !cur_is_su_dom() || !take_ctx((const char*)a->arg0)) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-1;
}
/* struct su_profile { uid, to_uid, scontext[96] }: KernelPatch chép từ chương trình bằng memdup_user. Xét bản đã chép (không đổi được nữa) */
static void mdup_after(hook_fargs2_t* a, void* u) {
  if ((uint32_t)a->arg1 != 104 || idle || !enforce) return;
  struct pt_regs* r = cur_regs();
  if (!r || r->regs[8] != 45) return;
  uint32_t cmd = (uint32_t)r->regs[1] & 0xffff, cu = current_uid();
  uint32_t* p = (uint32_t*)a->ret;
  if (!p || (uintptr_t)p >= (uintptr_t)-4095 || (cmd != 0x1010 && cmd != 0x1011 && cmd != 0x1041 && cmd != 0x1100) || CUR_MGR()) return;
  hit(u);
  int gk, bad = 0;
  const char* why = "(lenh su cua KernelPatch: uid)";
  if (cmd == 0x1041) { /* KSTORAGE_WRITE vào nhóm 0 = tự thêm uid vào danh sách su, né cổng root và cảnh báo */
    bad = !r->regs[2];
    why = "(ghi thang danh sach su)";
  } else {
    bad = IS_MGR(p[1]) || (sg_app_uid && p[1] == sg_app_uid);
    if (!bad && cmd == 0x1011 && (int)r->regs[2] != cur_pid() && guard_hit((int)r->regs[2], &gk)) {
      bad = 1;
      why = "(lenh su cua KernelPatch: doi tien trinh duoc bao ve)";
    }
  }
  if (!bad) return;
  if (kfree_fn) kfree_fn(p);
  a->ret = (uint64_t)(long)-1;
  record(EV_SETUID_BLK, cu, cmd, why);
}

/* ---------- 8. process_vm_writev vào miền được bảo vệ ---------- */
#define RGK_NR_process_vm_writev 271
static void vm_rw(hook_fargs6_t* args, int is_write) {
  if (idle) return;
  int pid = (int)(long)syscall_argn(args, 0);
  int gk;
  if (pid <= 0 || pid == cur_pid() || !guard_hit(pid, &gk)) return;
  if (!is_write && gk < 2) return; /* đọc zygote không nguy hiểm; đọc APatch / app được bảo vệ thì có */
  char tc[16];
  pid_comm(pid, tc);
  if (enforce) {
    args->skip_origin = 1;
    args->ret = (uint64_t)(long)-1; /* -EPERM */
    record(gk >= 2 ? EV_MEM_BLK : EV_VMWRITE_BLK, current_uid(), pid, tc);
  } else {
    record(EV_PTRACE, current_uid(), pid, tc);
  }
}
static void vm_writev_before(hook_fargs6_t* args, void* udata) { vm_rw(args, 1); }
#define RGK_NR_process_vm_readv 270
static void vm_readv_before(hook_fargs6_t* args, void* udata) { vm_rw(args, 0); }

/* ---------- 8b. chốt chung của nhân cho mọi đường chạm vào bộ nhớ tiến trình khác (0.18) ----------
 * ptrace, /proc/<pid>/mem, process_vm_* đều phải qua security_ptrace_access_check(task, mode). Các lớp ở trên nhìn
 * đường dẫn / số hiệu lệnh gọi nên lọt: mở "mem" bằng đường tương đối (cd /proc/<pid>), /proc/<pid>/task/<tid>/mem,
 * symlink, tiến trình 32-bit. Lớp này nhìn thẳng tiến trình đích. Chỉ xét mode ATTACH: đọc thông tin thường (ps…) không bị động. */
#define RGK_PTRACE_MODE_ATTACH 0x02
static void ptac_before(hook_fargs2_t* args, void* udata) { hit(udata);
  if (idle) return;
  if (!((uint32_t)args->arg1 & RGK_PTRACE_MODE_ATTACH) || !args->arg0) return;
  uint32_t sid, tu;
  /* nhân đang giữ task_lock(task) nhưng đã nhả RCU trước khi gọi hàm này: tự giữ RCU khi đọc cred của đích */
  if (!rcu_lock_fn || !rcu_unlock_fn) return;
  int anc, lin = 0;
  rcu_lock_fn();
  task_ident((void*)args->arg0, &sid, &tu);
  if (!tu && zyg_sealed) lin = lin_walk((void*)args->arg0, &anc) || tk_co(quen, n_quen, (void*)args->arg0);
  int moi = zyg_sealed && zyg_moi((void*)args->arg0);
  rcu_unlock_fn();
  int g = ident_guard(sid, tu);
  if (!g && lin) g = 4;
  if (!guard_deny(g, tu) || (g == 1 && moi && quen_cur())) return;
  if (!enforce) {
    record(EV_PTRACE, current_uid(), tu, "(chot chung)");
    return;
  }
  args->skip_origin = 1;
  args->ret = (uint64_t)(long)-1; /* -EPERM */
  record(g >= 2 ? EV_MEM_BLK : EV_ZYG_BLK, current_uid(), tu, "(chot chung: ptrace/mem)");
}

/* ---------- 9. khoá bảo trì: kpm/, bin/, apd và phân vùng boot ----------
 * Khi khoá (mặc định), không ai được tạo/ghi/xoá/đổi tên trong các chỗ trên.
 * Mở cửa sổ bảo trì 15 phút qua ctl0 "maint" (cần superkey / app APatch) trước khi cập nhật APatch hay cài KPM. */
/* ktime_sec_fn khai báo ở đầu */
static int64_t maint_until;
static int maint_lv; /* 1 = "maint" (đúng phần, đúng người), 2 = "maint het" (mở gần hết, 5 phút) */
static ssize_t (*kernel_read_fn)(void* f, void* buf, size_t n, loff_t* pos);
/* trước 4.14 thứ tự tham số khác: kernel_read(file, vị trí, vùng nhớ, cỡ). 0.21 gọi kiểu mới trên nhân 4.4 / 4.9 nên không đọc được cấu hình cổng root */
static ssize_t kread(void* f, void* buf, size_t n, loff_t* pos) {
  if (kver >= VERSION(4, 14, 0)) return kernel_read_fn(f, buf, n, pos);
  int r = ((int (*)(void*, loff_t, char*, unsigned long))(void*)kernel_read_fn)(f, *pos, (char*)buf, n);
  if (r > 0) *pos += r;
  return r;
}
static char* (*dentry_path_raw_fn)(void* dentry, char* buf, int len);
static void (*fput_fn)(void* f);
static void* (*filp_open_fn)(const char* name, int flags, int mode);
static int (*filp_close_fn)(void* f, void* id);
static void* (*override_creds_fn)(void* c);
static void (*revert_creds_fn)(void* c);
static void* init_cred_p;
#define RGK_NPROT 24
static void* prot_file[RGK_NPROT];
static void* prot_dent[RGK_NPROT];
/* struct file xếp lại trường ở nhân 6.5, 6.12 và 6.18. Số lấy từ BTF của nhân GKI Google phát hành (tests/kvm/btf.py), không đoán:
 *            f_path.dentry  f_inode  f_mode
 *   < 6.5         24           32      68     (4.19, 5.x, 6.1)
 *   6.6          176          184      20     (android15-6.6)
 *   6.12          72           40      12     (android16-6.12)
 *   6.18          72           32       4     (android17-6.18, nhân gốc Red Magic 12 Pro)
 * Đời khác từ 6.5 trở lên: chưa biết chắc -> không đọc, không khoá tệp. */
static struct { int dentry, inode, mode; } fo = { 24, 32, 68 };
static int file_layout(void) {
  if (kver < VERSION(6, 5, 0)) return 1;
  if (kver >= VERSION(6, 6, 0) && kver < VERSION(6, 7, 0)) { fo.dentry = 176; fo.inode = 184; fo.mode = 20; return 1; }
  if (kver >= VERSION(6, 12, 0) && kver < VERSION(6, 13, 0)) { fo.dentry = 72; fo.inode = 40; fo.mode = 12; return 1; }
  if (kver >= VERSION(6, 18, 0) && kver < VERSION(6, 19, 0)) { fo.dentry = 72; fo.inode = 32; fo.mode = 4; return 1; }
  return 0;
}
#define F_DENTRY(f) (*(void**)((uintptr_t)(f) + fo.dentry))
#define F_MODE(f) (*(uint32_t*)((uintptr_t)(f) + fo.mode))
#define F_INODE(f) (*(void**)((uintptr_t)(f) + fo.inode))
#define D_INODE(d) (*(void**)((uintptr_t)(d) + 48)) /* struct dentry.d_inode, kiểm lại lúc nạp (dino_ok) */
static int dino_ok;
#define I_MODE(i) (*(uint16_t*)((uintptr_t)(i) + 0))
#define I_RDEV(i) (*(uint32_t*)((uintptr_t)(i) + 76))

static uint32_t prot_rdev[RGK_NPROT];
/* ổ đĩa CHỨA các phân vùng trên (vd sde): ghi thẳng vào cả ổ thì tới được phân vùng boot mà không mở nó */
#define RGK_NDISK 4
static uint32_t prot_disk[RGK_NDISK];
static int is_prot_disk(uint32_t d) {
  if (!d) return 0;
  for (int i = 0; i < ndisk; i++)
    if (prot_disk[i] == d) return 1;
  return 0;
}
/* Tiến trình lấy root qua su (APatch/KernelSU/Magisk). Chỉ chặn đúng nhóm này ở vài chỗ: dịch vụ của hãng (bootctl, update_engine)
 * cũng ghi cả ổ để đánh dấu "khởi động tốt" trên máy A/B, chặn nhầm là hỏng máy. */
static char bor[RGK_NBOR][32]; /* tên miền (phần giữa "u:r:" và ":s0") su đã mượn */
static int nbor;
static int su_ctx(const char* d) { return starts(d, "u:r:magisk:") || starts(d, "u:r:su:") || starts(d, "u:r:ksu:"); }
static int bor_name(const char* d, char* o) { /* "u:r:vold:s0" -> "vold" */
  int i = 0;
  if (!starts(d, "u:r:")) return 0;
  for (d += 4; *d && *d != ':' && i < 31; i++) o[i] = *d++;
  o[i] = 0;
  return i && *d == ':';
}
static void bor_add(const char* v) {
  char n[32];
  if (!bor_name(v, n) || borrowed(v)) return;
  int k = __atomic_fetch_add(&nbor, 1, __ATOMIC_RELAXED);
  if (k >= RGK_NBOR) return;
  for (int i = 31; i >= 0; i--) bor[k][i] = n[i];
}
static int borrowed(const char* d) {
  char n[32];
  if (!nbor || !bor_name(d, n)) return 0;
  for (int i = 0; i < nbor && i < RGK_NBOR; i++)
    if (!strcmp(bor[i], n)) return 1;
  return 0;
}
static uint32_t cur_euid(void) { return rc_off > 0 ? cred_id(*(void**)((uintptr_t)current + rc_off), cred_offset.euid_offset) : current_uid(); }
static int cur_is_su_dom(void) {
  char dom[48];
  /* đang làm hộ bằng quyền của tiến trình khác (luồng io_uring của nhân 5.10 cũ): xét cả quyền đang mượn, không chỉ chủ luồng */
  if (rc_off > 0 && cred_getsecid_fn && secid_to_secctx_fn) {
    void* c = *(void**)((uintptr_t)current + task_struct_offset.cred_offset);
    if (c && c != *(void**)((uintptr_t)current + rc_off)) {
      uint32_t sid = 0, len = 0;
      char* ctx = 0;
      cred_getsecid_fn(c, &sid);
      if (sid && !sid_ctx(sid, &ctx, &len) && ctx) {
        int s = len > 8 && su_ctx(ctx);
        ctx_free(ctx, len);
        if (s) return 1;
      }
    }
  }
  if (cur_is_zygote_domain(dom, sizeof(dom)) < 0) return 0;
  if (su_ctx(dom)) return 1;
  /* io_uring của nhân 5.10 đời đầu: luồng của nhân (tên do nhân đặt) mở tệp hộ bằng miền "kernel", mất dấu người nhờ. Dịch vụ thật chỉ nhờ
   * đọc/ghi trên tệp đã mở, không nhờ mở phân vùng. Chương trình tự đặt tên này thì chỉ bị chặn thêm. */
  if (ctx_is(dom, 48, "u:r:kernel:s0") && starts(cur_comm(), "io_wqe")) return 1;
  /* 0.22: tiến trình su tự đổi sang miền khác (runcon u:r:<dịch vụ>:s0 …) để lách các chốt "chỉ chặn su". Miền của app và adb shell không bao
   * giờ có uid 0 theo lẽ thường; miền khác thì nhớ lại miền nào đã bị su mượn. Chỉ xét uid 0 để dịch vụ thật chạy uid khác không bị vạ lây. */
  if (current_uid() && cur_euid()) return 0; /* setresuid(1000, 0, 0) vẫn còn nguyên quyền root */
  if (starts(dom, "u:r:untrusted_app") || starts(dom, "u:r:shell:") || starts(dom, "u:r:platform_app:") || starts(dom, "u:r:priv_app:") ||
      starts(dom, "u:r:isolated_app"))
    return 1;
  return borrowed(dom);
}
/* tệp cài đặt của app Root Guard và app APatch trong /data/app: sửa lib/dex ở đó là app thật chạy mã của kẻ khác (bắt PIN, chạy
 * bằng root khi mở terminal). Cài/cập nhật bình thường do installd/system_server làm nên không vướng. */
static int app_path_protected(const char* p, uint32_t op) {
  if (!strcmp(p, "/app")) return op == 9 || op == 12;
  if (!starts(p, "/app/")) return 0;
  const char* q = p + 5;
  if (q[0] == '~' && q[1] == '~') { /* Android 11+: /app/~~<ngẫu nhiên>/<gói>-<ngẫu nhiên>/ */
    while (*q && *q != '/') q++;
    if (!*q) return op == 9 || op == 12; /* tráo cả thư mục ngoài */
    q++;
  }
  return starts(q, "io.github.kduyxqlc.rootguard-") || starts(q, "me.bmax.apatch-") || (ksu && (starts(q, "com.sukisu.") || starts(q, "me.weishu.kernelsu-")));
}
static int is_prot_rdev(uint32_t d) {
  if (!rdev_ok || !d) return 0;
  for (int i = 0; i < nprot; i++)
    if (prot_rdev[i] == d) return 1;
  return 0;
}
#define IS_ERRP(x) ((unsigned long)(x) >= (unsigned long)-4095)

static int lock_on(void) { return enforce && !idle; }
static int maint_now(void) { return maint_until && ktime_sec_fn && ktime_sec_fn() < maint_until ? maint_lv : 0; }
static int lock_active(void) { return lock_on() && !maint_now(); }
/* 0.21: vùng khoá chia theo việc. Mở bảo trì KHÔNG còn là mở hết cho mọi tiến trình root: mã độc nằm chờ đúng lúc đó vẫn bị chặn. */
enum { Z_HARD = 1, /* SELinux, cả ổ đĩa, lệnh thô, gõ phím giả: maint nào cũng không mở (chỉ "unlock") */
       Z_FULL,     /* phân vùng phần cứng, script khởi động, mã Root Guard, tệp app, gắn đè, cờ nhật ký: cần "maint het" */
       Z_BOOT,     /* boot/vbmeta/dtbo…: chỉ APatch */
       Z_AP,       /* ap/kpm, apd, busybox, kptools: chỉ APatch */
       Z_RG,       /* mốc, danh sách duyệt, bộ quét gốc, tệp cổng root, cờ bật/tắt module: APatch hoặc app Root Guard */
       Z_UPD };    /* bản cập nhật module Root Guard: như trên, kể cả qua trình cài của apd */
static int zone_of(int k, const char* p, uint32_t op) {
  if (k == 3) return Z_HARD;
  if (k == 2) return Z_BOOT;
  if (k == 4 || op == 12) return Z_FULL;
  if (starts(p, "/adb/ap/kpm/RootGuardK/")) {
    const char* q = p + 23;
    if (!strcmp(q, "sugate") || starts(q, "sugate.rg") || !strcmp(q, "disable")) return Z_RG; /* .rg<pid>: tệp tạm của rguard */
  }
  if (starts(p, "/adb/ap/") || !strcmp(p, "/adb/apd")) return Z_AP;
  if (ksu) {
    if (starts(p, "/adb/kpm/RootGuardK/")) {
      const char* q = p + 20;
      if (!strcmp(q, "sugate") || starts(q, "sugate.rg") || !strcmp(q, "disable")) return Z_RG;
    }
    if (!strcmp(p, "/adb/kpm/RootGuardK")) return Z_RG; /* app Root Guard tạo thư mục này khi đặt cổng PIN lần đầu */
    if (starts(p, "/adb/kpm") || starts(p, "/adb/ksu")) return Z_AP; /* kể cả /adb/ksud */
  }
  if (starts(p, "/adb/modules_update/root_guard")) return Z_UPD;
  if (!strcmp(p, "/adb/modules/root_guard/module.prop")) return Z_RG;
  if (starts(p, "/adb/modules/root_guard/")) {
    const char* q = p + 24;
    return !strcmp(q, "disable") || !strcmp(q, "remove") || !strcmp(q, "update") ? Z_RG : Z_FULL;
  }
  if (starts(p, "/adb/root_guard")) return Z_RG;
  return Z_FULL;
}
static int zone_open(int z) {
  if (!lock_on()) return 1;
  int lv = maint_now();
  if (!lv || z == Z_HARD) return 0;
  if (lv == 2) return 1;
  if (z == Z_FULL) return 0;
  int anc, w = cur_lin(&anc);
  if (!rp_off) return 1; /* nhân này không dò được dòng dõi: chỉ còn lớp "đúng phần" (rguard check có báo) */
  if (!w) { /* cập nhật hệ thống (OTA) ghi khe boot kia: dịch vụ của Android, chỉ init đưa được tiến trình vào miền này */
    if (!sg_app_uid && z >= Z_RG) return 1; /* chưa liên kết app Root Guard (lần cài đầu, hoặc không dùng app): chưa có ai để nhận ra */
    char dom[40];
    return z == Z_BOOT && cur_is_zygote_domain(dom, sizeof(dom)) >= 0 && ctx_is(dom, 40, "u:r:update_engine:s0");
  }
  if (z == Z_UPD) return 1;
  if (anc) return 0;
  return z == Z_RG || w == 1;
}
/* 0.24.12: app nào đứng sau tiến trình root này (uid app gần nhất theo dòng dõi), để cảnh báo gọi được tên app. Không thấy (script lúc khởi động, tiến
 * trình đã tách ra) thì giữ uid hiện tại. Chỉ để ghi, không dùng để cho phép. */
static uint32_t goc_uid(void) {
  uint32_t r = current_uid();
  if (r || !rp_off || rc_off <= 0 || !rcu_lock_fn || !rcu_unlock_fn) return r;
  rcu_lock_fn();
  void* t = current;
  for (int i = 0; t && i < 24; i++) {
    void* c = *(void**)((uintptr_t)t + rc_off);
    uint32_t u = c ? cred_id(c, cred_offset.uid_offset) : 0;
    if (u % 100000 >= 10000 && !half_id(c)) { r = u; break; }
    void* p = *(void**)((uintptr_t)t + rp_off);
    if (!kptr((uint64_t)p) || p == t || *(int*)((uintptr_t)p + pid_off) <= 1) break;
    t = p;
  }
  rcu_unlock_fn();
  return r;
}
static void lock_rec(uint32_t op, const char* pth) { record(maint_now() ? EV_MAINT_BLK : EV_LOCK_BLK, goc_uid(), op, pth); }
static int maint_left(void) {
  if (!maint_until || !ktime_sec_fn) return 0;
  int64_t l = maint_until - ktime_sec_fn();
  return l > 0 ? (int)l : 0;
}
/* init thật: pid 1 và đúng miền (trong không gian pid riêng thì ai cũng tự thành pid 1 được) */
static int init_self(void) {
  char dom[40];
  return cur_pid() == 1 && cur_is_zygote_domain(dom, sizeof(dom)) >= 0 && (ctx_is(dom, 40, "u:r:init:s0") || ctx_is(dom, 40, "u:r:kernel:s0"));
}
/* 0.24.9: cờ "disable" của mô-đun. Người dùng bật lại trong app quản lý thì Root Guard coi là đã duyệt, nên root lạ không được tự gỡ cờ (hay dời cả
 * thư mục mô-đun đi rồi đặt lại) để giả vờ như vậy. Tắt thì ai cũng tắt được như cũ. */
static int mod_flag(const char* p, uint32_t op) {
  if ((op != 4 && op != 9) || !starts(p, "/adb/modules/")) return 0;
  const char *q = p + 13, *s = q;
  while (*s && *s != '/') s++;
  if (s == q || (s - q == 16 && starts(q, "rg_test_intruder"))) return 0;
  if (*s ? strcmp(s, "/disable") : op != 9) return 0;
  int w = cur_trusted();
  return rp_off && !w; /* nhân không dò được dòng dõi: đừng chặn nhầm app quản lý */
}
/* 0.24.12: module.prop của Root Guard (dòng mô tả và địa chỉ cập nhật). service.sh ghi xong lúc khởi động thì mở /dev/.rgk_mota_xong: từ đó tới lần
 * khởi động sau chỉ app quản lý và app Root Guard sửa được. Kẻ khác báo sớm cũng chỉ làm khoá sớm. Module bản cũ không biết báo: tự khoá sau 20 phút. */
static int mota_khoa(void) { return mota_xong || (ktime_sec_fn && ktime_sec_fn() > 1200); }
/* đường dẫn trong phân vùng /data (dentry_path_raw tính từ gốc của /data) */
static int data_path_protected(const char* p, uint32_t op) {
  /* apd tự xoá/tạo lại các symlink trong ap/bin mỗi lần cài module, LSPosed cũng thêm symlink vào đó,
   * nên chỉ khoá 2 file thật mà apd và APatch chạy bằng root: busybox (chạy mọi script module), kptools (vá boot) */
  /* lối thoát an toàn: chốt chặn khởi động của Root Guard đặt file "disable" để KernelPatch bỏ qua KPM
   * này lần sau. Chỉ cho phép trước khi system_server chạy (lúc chốt chặn chạy); sau đó cần "maint". */
  if (!strcmp(p, "/adb/ap/kpm/RootGuardK/disable")) return zyg_sealed;
  if (starts(p, "/adb/ap/kpm")) return 1;
  if (ksu) {
    if (!strcmp(p, "/adb/kpm/RootGuardK/disable")) return zyg_sealed;
    if (!strcmp(p, "/adb/kpm") || starts(p, "/adb/kpm/") || !strcmp(p, "/adb/ksud") || !strcmp(p, "/adb/ksu/bin/busybox") || !strcmp(p, "/adb/ksu/bin/resetprop")) return 1;
    /* ai được su, app nào là app quản lý, shell su chạy sẵn gì: sửa tệp là lần khởi động sau có hiệu lực. SukiSU ghi các tệp này bằng chính init
     * (pid 1), app quản lý thì ghi qua shell của nó: hai nơi đó được phép, không cần mở bảo trì */
    if (zyg_sealed && (starts(p, "/adb/ksu/.allowlist") || starts(p, "/adb/ksu/.dynamic_managers") || starts(p, "/adb/ksu/.feature_config") ||
                       !strcmp(p, "/adb/ksu/.ksurc")))
      return !init_self() && cur_trusted() != 1;
    /* ksud chạy bằng root lúc khởi động, trước khi máy khoá: lệnh trong kmods/manifest.json, script của "metamodule", luật SELinux trong profile/… */
    static const char* const bt[] = { "/adb/kmods", "/adb/metamodule", "/adb/ksu/profile", "/adb/ksu/zygisk", 0 };
    if (zyg_sealed) {
      for (int i = 0; bt[i]; i++) {
        int n = strlen(bt[i]);
        if (starts(p, bt[i]) && (!p[n] || p[n] == '/')) return cur_trusted() != 1;
      }
      if (starts(p, "/adb/ksu/.extension_config") || starts(p, "/adb/ksu/.builtin_zygisk") || starts(p, "/adb/ksu/.umount")) return cur_trusted() != 1;
    }
  }
  /* tự bảo vệ: sau khi máy lên, không ai sửa/tắt/gỡ được Root Guard và các thư mục script chạy ngầm.
   * Trước mốc đó apd cần cập nhật module và tạo thư mục lúc khởi động. */
  if (zyg_sealed) {
    if (starts(p, "/adb/modules/root_guard/") || !strcmp(p, "/adb/modules/root_guard")) {
      /* Root Guard tự ghi mô tả vào module.prop (sed -i tạo file tạm "sed..." rồi đổi tên) */
      if (!strcmp(p, "/adb/modules/root_guard/module.prop") || starts(p, "/adb/modules/root_guard/sed")) return mota_khoa() && !cur_trusted();
      return 1;
    }
    /* "bản cập nhật" giả của Root Guard sẽ được apd áp dụng lần khởi động sau -> cũng khoá */
    if (starts(p, "/adb/modules_update/root_guard/") || !strcmp(p, "/adb/modules_update/root_guard")) return 1;
    if (!strcmp(p, "/adb/post-fs-data.d/root_guard.sh")) return 1;
    /* 0.12.0: mốc so sánh và danh sách đã duyệt của Root Guard. Không khoá thì tiến trình root có thể tự "tẩy trắng"
     * thay đổi của nó (ghi mốc nhầm không cần người dùng). Ghi mốc/duyệt sau khi máy lên cần "maint".
     * Mẫu thử của bài diễn tập (rg_test_*) được miễn. */
    if (!strcmp(p, "/adb/root_guard/approved/rg_test_intruder")) return 0; /* 0.19.0: đúng một tên, không miễn theo tiền tố */
    if (!strcmp(p, "/adb/root_guard")) return 1; /* #4: không đổi tên/xoá cả thư mục để thay nhật ký giả */
    if (starts(p, "/adb/root_guard/baseline/") || !strcmp(p, "/adb/root_guard/baseline") ||
        starts(p, "/adb/root_guard/approved/") || !strcmp(p, "/adb/root_guard/approved") ||
        !strcmp(p, "/adb/root_guard/su_allowed") || !strcmp(p, "/adb/root_guard/strict"))
      return 1;
    /* 0.19.0: bộ quét virus gốc (base: YARA + luật + mã băm; base-cv: chương trình ClamAV). Bản mới tải về nằm ngoài hai
     * thư mục này và chỉ CỘNG thêm luật, nên kẻ có root sửa bản mới cũng không làm bộ quét gốc bỏ sót. */
    if (!strcmp(p, "/adb/root_guard/av") || starts(p, "/adb/root_guard/av/base/") || starts(p, "/adb/root_guard/av/base-cv/") ||
        !strcmp(p, "/adb/root_guard/av/base") || !strcmp(p, "/adb/root_guard/av/base-cv"))
      return 1;
    if (mod_flag(p, op)) return 1;
    /* 0.22: đổi tên / tráo / gắn đè cả thư mục CHA thì mọi so sánh đường dẫn ở dưới thành vô nghĩa (dời đi, sửa, dời lại) */
    if (op == 9 || op == 12) {
      static const char* const up[] = { "/adb", "/adb/ap", "/adb/ap/bin", "/adb/modules", "/adb/modules_update", "/adb/post-fs-data.d",
                                        "/adb/service.d", "/adb/post-mount.d", "/adb/boot-completed.d", "/adb/ksu", "/adb/ksu/bin" };
      for (int i = 0; i < (int)(sizeof(up) / sizeof(up[0])); i++)
        if (!strcmp(p, up[i])) return 1;
    }
    if (starts(p, "/adb/post-fs-data.d/") || starts(p, "/adb/service.d/") || starts(p, "/adb/post-mount.d/") ||
        starts(p, "/adb/boot-completed.d/"))
      return 1;
  }
  if (!strcmp(p, "/adb/apd")) return 1;
  if (!strcmp(p, "/adb/ap/bin/busybox") || !strcmp(p, "/adb/ap/bin/kptools")) return 1;
  return 0;
}
static uint32_t keep_dev[8];
static int nkeep, sb_ok;
/* 1 = file/thư mục được khoá trong /data, 2 = phân vùng boot; *out = đường dẫn để ghi log */
static int dentry_protected(void* d, char* buf, int len, const char** out, uint32_t op) {
  *out = "";
  if (!d) return 0;
  for (int i = 0; i < nprot; i++)
    if (prot_dent[i] == d) {
      *out = "(phan vung boot/vbmeta/dtbo)";
      return 2;
    }
  if (!dentry_path_raw_fn) return 0;
  char* r = dentry_path_raw_fn(d, buf, len);
  if (!r || IS_ERRP(r)) return 0;
  *out = r;
  /* công tắc SELinux (selinuxfs: đường dẫn trong fs là "/enforce") - không ai được tắt sau khi máy lên */
  if (zyg_sealed && !strcmp(r, "/enforce")) return 3;
  if (zyg_sealed && app_path_protected(r, op) && cur_is_su_dom()) return 4;
  /* KernelPatch lấy uid app APatch từ packages.list; chỉ system_server ghi tệp này */
  if (zyg_sealed && starts(r, "/system") &&
      (!strcmp(r, "/system/packages.list") || !strcmp(r, "/system/packages.list.tmp") || (!strcmp(r, "/system") && (op == 9 || op == 12))) &&
      cur_is_su_dom())
    return 4;
  int k = data_path_protected(r, op);
  if (!k && zyg_sealed && nkeep && D_INODE(d)) { /* tệp TRONG phân vùng cảm biến, sóng: xoá là hỏng máy, chạy lại ROM không cứu được */
    void* sb = *(void**)((uintptr_t)D_INODE(d) + 40);
    uint32_t dv = kptr((uint64_t)sb) ? *(uint32_t*)((uintptr_t)sb + 16) : 0;
    for (int i = 0; dv && i < nkeep; i++)
      if (keep_dev[i] == dv && cur_is_su_dom()) return 4;
  }
  return k;
}
/* tên tệp dài tối đa 255: bộ đệm 128 làm dentry_path_raw báo lỗi và thư mục khoá bị lách bằng một cái tên thật dài */
#define RGK_PBUF 600
static void lock_check(void* fargs, void* d, uint32_t op) {
  if (!lock_on()) return;
  char buf[RGK_PBUF];
  const char* pth;
  int k = dentry_protected(d, buf, sizeof(buf), &pth, op);
  if (!k || zone_open(zone_of(k, pth, op))) return;
  hook_fargs4_t* a = (hook_fargs4_t*)fargs;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-13; /* -EACCES */
  lock_rec(op, pth);
}
/* Lần cài đầu không cần mở bảo trì: cho TẠO thư mục av (mkdir chỉ chạy khi chưa có) và cho đổi tên MỘT thư mục vào chỗ
 * av/base, av/base-cv khi chỗ đó còn trống (rename lên thư mục có nội dung thì nhân tự trả ENOTEMPTY). Đã có thì không thay được. */
static int av_first_place(void* d, int mk) {
  char buf[RGK_PBUF];
  if (!d || !dentry_path_raw_fn) return 0;
  char* r = dentry_path_raw_fn(d, buf, sizeof(buf));
  if (!r || IS_ERRP(r)) return 0;
  if (mk) return !strcmp(r, "/adb/root_guard/av");
  return !strcmp(r, "/adb/root_guard/av/base") || !strcmp(r, "/adb/root_guard/av/base-cv");
}
/* op: 1 mở-ghi, 2 tạo, 3 liên kết, 4 xoá, 5 symlink, 6 mkdir, 7 rmdir, 8 mknod, 9 đổi tên, 10 truncate, 11 gỡ cờ chỉ-ghi-thêm,
 *     12 gắn đè (mount), 13 lệnh thô xuống ổ đĩa */
static void ino_create_b(hook_fargs4_t* a, void* u) { hit(u); lock_check(a, (void*)a->arg1, 2); }
static void ino_link_b(hook_fargs4_t* a, void* u) { hit(u);
  lock_check(a, (void*)a->arg0, 3); /* liên kết cứng TỪ file được khoá rồi ghi qua tên khác */
  if (!a->skip_origin) lock_check(a, (void*)a->arg2, 3);
}
static void ino_unlink_b(hook_fargs4_t* a, void* u) { hit(u); lock_check(a, (void*)a->arg1, 4); }
static void ino_symlink_b(hook_fargs4_t* a, void* u) { hit(u); lock_check(a, (void*)a->arg1, 5); }
static void ino_mkdir_b(hook_fargs4_t* a, void* u) { hit(u);
  if (lock_on() && av_first_place((void*)a->arg1, 1)) return;
  lock_check(a, (void*)a->arg1, 6);
}
static void ino_rmdir_b(hook_fargs4_t* a, void* u) { hit(u); lock_check(a, (void*)a->arg1, 7); }
static void ino_mknod_b(hook_fargs4_t* a, void* u) { hit(u);
  /* tạo nút thiết bị khác tên trỏ tới phân vùng boot */
  if ((((uint32_t)a->arg2) & 0170000) == 0060000 && is_prot_rdev((uint32_t)a->arg3) && !zone_open(Z_BOOT)) {
    a->skip_origin = 1;
    a->ret = (uint64_t)(long)-13;
    lock_rec(8, "(mknod trung phan vung boot)");
    return;
  }
  lock_check(a, (void*)a->arg1, 8);
}
static void ino_rename_b(hook_fargs5_t* a, void* u) { hit(u);
  lock_check(a, (void*)a->arg1, 9);
  /* arg4 = cờ: RENAME_EXCHANGE (2) tráo được thư mục đã có nên không miễn; 0 và NOREPLACE (1) thì được */
  if (!a->skip_origin && !(((uint32_t)a->arg4 & ~1u) == 0 && lock_on() && av_first_place((void*)a->arg3, 0)))
    lock_check(a, (void*)a->arg3, 9);
}
/* selinux_inode_rename không có tham số cờ (thanh ghi thứ 5 là rác): "lần đặt đầu tiên" nhận ra bằng việc chỗ đích chưa có gì (dentry chưa
 * gắn inode). Tráo (RENAME_EXCHANGE) luôn cần đích đã có nên không lọt. Không chắc vị trí d_inode thì không miễn. */
static void sel_rename_b(hook_fargs5_t* a, void* u) { hit(u);
  lock_check(a, (void*)a->arg1, 9);
  if (!a->skip_origin && !(dino_ok && a->arg3 && !D_INODE(a->arg3) && lock_on() && av_first_place((void*)a->arg3, 0)))
    lock_check(a, (void*)a->arg3, 9);
}
/* gắn đè (mount --bind, tmpfs…) lên chỗ đang khoá: tệp thật còn nguyên nhưng ai đọc cũng thấy tệp giả.
 * struct path { mnt; dentry } - cùng bố cục đã kiểm qua F_DENTRY (file_off_ok). */
static void mount_check(void* a, void* path) {
  if (!file_off_ok || !zyg_sealed || !path) return;
  lock_check(a, *(void**)((uintptr_t)path + 8), 12);
}
static void sb_mount_b(hook_fargs5_t* a, void* u) { hit(u); mount_check(a, (void*)a->arg1); }
static void move_mount_b(hook_fargs4_t* a, void* u) { hit(u); mount_check(a, (void*)a->arg1); }
/* chỉ chặn truncate (ATTR_SIZE): chmod/chown không đưa được mã mới vào file, và apd chmod busybox mỗi lần cài module */
static void setattr_check(hook_fargs4_t* a, int sh) {
  const uint32_t* iattr = (const uint32_t*)(sh ? a->arg2 : a->arg1);
  void* d = (void*)(sh ? a->arg1 : a->arg0);
  if (!iattr || !(iattr[0] & (1u << 3))) return; /* ia_valid & ATTR_SIZE */
  lock_check(a, d, 10);
}
/* tham số idmap đứng đầu có từ nhân 6.0 ở security_*, từ 6.9 ở selinux_*: đọc nhầm bố cục là lấy nhầm con trỏ, có thể treo máy */
static void ino_setattr_b(hook_fargs4_t* a, void* u) { hit(u); setattr_check(a, kver >= VERSION(6, 0, 0)); }
static void sel_setattr_b(hook_fargs4_t* a, void* u) { hit(u); setattr_check(a, kver >= VERSION(6, 9, 0)); }

static int hw_block(uint32_t d);
static int raw_disk_cmd(uint32_t c);
static uint32_t parent_disk(uint32_t d);
/* #4: guard.log được đặt cờ chỉ-ghi-thêm (chattr +a) lúc khởi động; sau khi máy lên không ai gỡ cờ được */
static void file_ioctl_b(hook_fargs4_t* a, void* u) { hit(u);
  uint32_t cmd = (uint32_t)a->arg1;
  if (cmd == 0x5412u) { /* TIOCSTI: gõ phím giả vào terminal của người khác (vd shell root trong app Root Guard). Android không dùng */
    if (!zyg_sealed || zone_open(Z_HARD) || !cur_is_su_dom()) return;
    a->skip_origin = 1;
    a->ret = (uint64_t)(long)-1;
    lock_rec(13, "(TIOCSTI: go phim gia vao terminal)");
    return;
  }
  if (raw_disk_cmd(cmd)) {
    if (!zyg_sealed || zone_open(Z_HARD) || !rdev_ok || !nprot || !a->arg0) return;
    void* ino = F_INODE((void*)a->arg0);
    if (!ino) return;
    uint32_t t = I_MODE(ino) & 0170000;
    if (!(t == 0020000 && cmd == 0x2285u) && t != 0060000) return;
    if (!cur_is_su_dom()) return;
    if (t == 0060000 && ksu && !I_RDEV(ino)) { /* tệp bọc của SukiSU (GET_WRAPPER_FD): giấu số thiết bị thật, lệnh vẫn đi thẳng xuống ổ */
    } else if (t == 0060000 && !hw_block(I_RDEV(ino)) && (parent_disk(I_RDEV(ino)) >> 20) <= 7) return; /* cả userdata: lệnh thô không theo ranh giới phân vùng */
    a->skip_origin = 1;
    a->ret = (uint64_t)(long)-13;
    lock_rec(13, "(lenh tho xuong o dia)");
    return;
  }
  if (cmd != 0x40086602u && cmd != 0x40046602u && cmd != 0x401c5820u) return; /* FS_IOC(32)_SETFLAGS, FS_IOC_FSSETXATTR */
  if (!zyg_sealed || zone_open(Z_FULL) || !file_off_ok || !dentry_path_raw_fn || !a->arg0) return;
  char buf[128];
  char* r = dentry_path_raw_fn(F_DENTRY((void*)a->arg0), buf, sizeof(buf));
  if (!r || IS_ERRP(r)) return;
  void* wi = ksu ? F_INODE((void*)a->arg0) : 0; /* tệp bọc của SukiSU: tệp thường mà đường dẫn không bắt đầu bằng thư mục nào */
  if (!starts(r, "/adb/root_guard/guard.log") && !(wi && (I_MODE(wi) & 0170000) == 0100000 && (r[0] != '/' || !r[1]))) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-13;
  lock_rec(11, r);
}

/* Mỗi việc móc ở HAI nơi. Nhân GKI 5.10 và 5.15 (Android 12-14) dựng bằng LTO: trình biên dịch nhúng thẳng security_inode_* vào
 * nơi gọi, hàm gốc còn tên trong kallsyms nhưng không ai gọi, nên móc "thành công" mà không bao giờ chạy. Hàm selinux_* được
 * gọi qua con trỏ trong bảng LSM nên không thể bị nhúng. security_* vẫn giữ cho nhân không có tên selinux_* trong kallsyms. */
struct lockhook {
  const char* sym;  /* security_* */
  const char* ssym; /* selinux_* */
  int nargs;
  void* cb;
  void* scb; /* 0 = dùng cb */
  void* addr;
  void* saddr;
};
static struct lockhook lhooks[] = {
  { "security_inode_create", "selinux_inode_create", 3, ino_create_b },
  { "security_inode_link", "selinux_inode_link", 3, ino_link_b },
  { "security_inode_unlink", "selinux_inode_unlink", 2, ino_unlink_b },
  { "security_inode_symlink", "selinux_inode_symlink", 3, ino_symlink_b },
  { "security_inode_mkdir", "selinux_inode_mkdir", 3, ino_mkdir_b },
  { "security_inode_rmdir", "selinux_inode_rmdir", 2, ino_rmdir_b },
  { "security_inode_mknod", "selinux_inode_mknod", 4, ino_mknod_b },
  { "security_inode_rename", "selinux_inode_rename", 5, ino_rename_b, sel_rename_b },
  { "security_inode_setattr", "selinux_inode_setattr", 2, ino_setattr_b, sel_setattr_b },
  { "security_file_ioctl", "selinux_file_ioctl", 3, file_ioctl_b },
  { "security_sb_mount", "selinux_mount", 5, sb_mount_b },
  { "security_move_mount", "selinux_move_mount", 2, move_mount_b },
};
#define NLH ((int)(sizeof(lhooks) / sizeof(lhooks[0])))
/* Địa chỉ thân hàm. Nhân có CFI (4.x-5.15): tên có thể trỏ vào bảng nhảy (mỗi ô chỉ 2-4 lệnh, ô đầu là "b <thân hàm>", có khi
 * đứng sau "bti c"). Ghi đè lệnh vào bảng đó là hỏng các ô bên cạnh, nên luôn đi theo lệnh nhảy tới thân hàm. */
/* Nhân hãng 4.x-5.15 dựng bằng LTO có thể gắn đuôi vào tên hàm static ("selinux_mount.llvm.123", "$băm"). Nhân 6.x không gặp và đổi kiểu
 * hàm gọi lại từ 6.4, nên chỉ dò ở nhân cũ. Bỏ qua ô bảng nhảy ".cfi_jt". */
struct sfx_find { const char* base; uintptr_t addr; };
static int sfx_cb(void* data, const char* name, struct module* mod, unsigned long addr) {
  struct sfx_find* f = data;
  int i = 0;
  while (f->base[i] && name[i] == f->base[i]) i++;
  if (f->base[i] || (name[i] != '.' && name[i] != '$')) return 0;
  const char* e = name + i;
  while (*e) e++;
  if (e - name > 7 && !strcmp(e - 7, ".cfi_jt")) return 0;
  f->addr = addr;
  return 1;
}
static void* real_fn(const char* sym) {
  uintptr_t a = (uintptr_t)kallsyms_lookup_name(sym);
  if (!a && kver < VERSION(6, 1, 0) && kallsyms_on_each_symbol) {
    struct sfx_find f = { sym, 0 };
    kallsyms_on_each_symbol(sfx_cb, &f);
    a = f.addr;
  }
  for (int i = 0; a && i < 4; i++) {
    const uint32_t* c = (const uint32_t*)a;
    uint32_t w = c[0];
    uintptr_t at = a;
    if (w == 0xd503245fu || w == 0xd50324dfu) { w = c[1]; at = a + 4; } /* bti c / bti jc */
    if ((w & 0xfc000000u) != 0x14000000u) break;
    a = at + (uintptr_t)(((int64_t)(int32_t)(w << 6)) >> 4); /* imm26 * 4 */
  }
  return (void*)a;
}
static void* lock_hook_one(void* f, int nargs, void* cb, int grp, int bit) {
  if (!f) return 0;
  void* u = hku(grp, bit);
  hook_err_t e = nargs == 5 ? hook_wrap5(f, cb, 0, u) : hook_wrap4(f, cb, 0, u);
  if (e) hk_set[grp] &= ~(1u << bit);
  return e ? 0 : f;
}

static int hw_block(uint32_t d);
static int raw_disk_cmd(uint32_t c);
/* mở xong mới biết file thật (kể cả đường dẫn tương đối, symlink, nút thiết bị khác tên) */
/* công tắc khiến NHÂN chạy hộ một chương trình bằng miền "kernel" (không còn là su): core_pattern, modprobe, uevent_helper, release_agent */
static int helper_path(const char* p) {
  if (starts(p, "/sys/kernel/")) {
    p += 12;
    return !strcmp(p, "core_pattern") || !strcmp(p, "modprobe") || !strcmp(p, "hotplug") || !strcmp(p, "poweroff_cmd") || starts(p, "usermodehelper/");
  }
  if (!strcmp(p, "/kernel/uevent_helper")) return 1;
  int n = 0;
  while (p[n]) n++;
  return n >= 14 && !strcmp(p + n - 14, "/release_agent");
}
static void* (*d_find_alias_fn)(void* inode);
static void (*dput_fn)(void* d);
static void* fopen_fn; /* selinux_file_open / security_file_open */
/* 1 = phải từ chối (đã ghi nhật ký) */
static int open_denied(void* f) {
  if (!file_off_ok || !f || IS_ERRP(f)) return 0;
  if (!(F_MODE(f) & 2)) return 0; /* FMODE_WRITE */
  if (!lock_on()) return 0;
  char buf[RGK_PBUF];
  const char* pth;
  int k = dentry_protected(F_DENTRY(f), buf, sizeof(buf), &pth, 1), z = k ? zone_of(k, pth, 1) : 0;
  if (!k && dino_ok && d_find_alias_fn && dput_fn && F_INODE(f) && D_INODE(F_DENTRY(f)) != F_INODE(f)) {
    /* overlay: đường dẫn là của lớp phủ, còn tệp thật (inode) nằm ở thư mục khác */
    void* d = d_find_alias_fn(F_INODE(f));
    if (d) {
      k = dentry_protected(d, buf, sizeof(buf), &pth, 1);
      z = k ? zone_of(k, pth, 1) : 0;
      dput_fn(d);
    }
  }
  if (!k && zyg_sealed && helper_path(pth) && cur_is_su_dom()) {
    k = 2;
    z = Z_FULL;
  }
  if (!k && rdev_ok) {
    void* ino = F_INODE(f);
    if (ino && (I_MODE(ino) & 0170000) == 0060000 && is_prot_rdev(I_RDEV(ino))) {
      k = 2;
      z = Z_BOOT;
      pth = "(nut thiet bi trung phan vung boot)";
    } else if (zyg_sealed && ino && (I_MODE(ino) & 0170000) == 0060000 && cur_is_su_dom() && (k = hw_block(I_RDEV(ino)))) {
      pth = k == 2 ? "(ghi ca o dia phan cung)" : "(ghi phan vung phan cung)";
      z = k == 2 ? Z_HARD : Z_FULL;
      k = 2;
    } else if (zyg_sealed && ino && (I_MODE(ino) & 0170000) == 0020000 && ((I_RDEV(ino) >> 20) == 21 || starts(pth, "/bsg/")) && cur_is_su_dom()) {
      k = 2; /* cổng sg, bsg: gửi lệnh SCSI/UFS thô */
      z = Z_HARD;
      pth = "(cong lenh SCSI tho)";
    }
  }
  if (!k || zone_open(z)) return 0;
  lock_rec(1, pth);
  return 1;
}
static void do_filp_open_after(hook_fargs3_t* args, void* udata) {
  if (hooked_hit(0x100)) return; /* chốt dưới đã xét mọi lần mở */
  if (!open_denied((void*)args->ret)) return;
  fput_fn((void*)args->ret);
  args->ret = (uint64_t)(long)-13;
}
/* 0.22: do_filp_open chỉ thấy lệnh mở theo tên. Mở bằng thẻ tệp (open_by_handle_at) và lần mở tệp thật bên dưới overlay không đi qua đó;
 * chốt này thì mọi lần mở đều qua, và từ chối ngay trước khi mở. */
static void ksud_ticket(void* dentry) {
  char buf[96];
  if (!ksu || !rp_off || !is_ksud(current) || !dentry_path_raw_fn || !dentry) return;
  char* r = dentry_path_raw_fn(dentry, buf, sizeof(buf));
  if (!r || IS_ERRP(r) || strcmp(r, "/adb/ksu/temporary-root/state.lock") || cur_trusted() != 1) return;
  tk_task = current;
  tk_pid = *(int*)((uintptr_t)current + pid_off);
}
static void file_open_b(hook_fargs2_t* a, void* u) { hit(u);
  if (ksu && file_off_ok && a->arg0 && is_ksud(current)) {
    if (!rp_off) lin_setup();
    ksud_ticket(F_DENTRY((void*)a->arg0));
  }
  if (!open_denied((void*)a->arg0)) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-13;
}

static const char* prot_names[] = { "boot",      "boot_a",      "boot_b",      "vbmeta",   "vbmeta_a", "vbmeta_b",
                                    "dtbo",      "dtbo_a",      "dtbo_b",      "recovery", "recovery_a",
                                    "recovery_b", "init_boot_a", "init_boot_b", "vendor_boot_a", "vendor_boot_b",
                                    "abl",       "abl_a",       "abl_b",       "xbl",      "xbl_a",    "xbl_b" };

/* hỏi sysfs xem phân vùng d nằm trên ổ nào: /sys/dev/block/<phân vùng>/../dev -> "8:64" (không dò cấu trúc của nhân); 0 = không phải
 * phân vùng (cả ổ, dm, zram, loop…) */
static uint32_t parent_disk(uint32_t d) {
  if (!kernel_read_fn) return 0;
  char path[64], b[24];
  loff_t pos = 0;
  sprintf(path, "/sys/dev/block/%u:%u/../dev", d >> 20, d & 0xfffffu);
  void* f = filp_open_fn(path, 0, 0);
  if (!f || IS_ERRP(f)) return 0;
  ssize_t n = kread(f, b, sizeof(b) - 1, &pos);
  filp_close_fn(f, 0);
  if (n < 3 || n >= (ssize_t)sizeof(b)) return 0;
  uint32_t v[2] = { 0, 0 };
  int k = 0, dg = 0;
  for (int j = 0; j < n && b[j] != '\n'; j++) {
    if (b[j] == ':' && !k && dg) { k = 1; dg = 0; }
    else if (b[j] >= '0' && b[j] <= '9' && dg < 7) { v[k] = v[k] * 10 + (uint32_t)(b[j] - '0'); dg++; }
    else return 0;
  }
  if (k != 1 || !dg || v[0] > 0xfff || v[1] > 0xfffff) return 0;
  return (v[0] << 20) | v[1];
}
static void prot_disks_setup(void) {
  for (int i = 0; i < nprot && ndisk < RGK_NDISK; i++) {
    uint32_t d = parent_disk(prot_rdev[i]);
    if (!d || is_prot_rdev(d) || is_prot_disk(d)) continue;
    prot_disk[ndisk++] = d;
  }
}

/* 0.20.0: MỌI phân vùng phần cứng (sóng/IMEI, persist, bootloader, system…), không riêng boot. Module độc xoá "modemst1" hay "persist" là
 * mất sóng vĩnh viễn, chạy lại ROM cũng không cứu được. Chỉ áp dụng cho tiến trình su/magisk: dịch vụ của hãng vẫn ghi phân vùng của
 * nó như thường. Phân vùng dữ liệu và "misc" (khởi động vào recovery) được ghi. Ý tưởng danh sách cho phép: dự án Baseband-guard. */
static uint32_t hw_ok[5];
static void hw_ok_setup(void) {
  static const char* const nm[] = { "userdata", "cache", "metadata", "misc", "splash" /* chỉ là ảnh khởi động, rgsplash ghi */ };
  char path[64];
  for (int i = 0; i < 5; i++) {
    sprintf(path, "/dev/block/by-name/%s", nm[i]);
    void* f = filp_open_fn(path, 0, 0);
    if (!f || IS_ERRP(f)) continue;
    if (F_INODE(f)) hw_ok[i] = I_RDEV(F_INODE(f));
    filp_close_fn(f, 0);
  }
}
/* phân vùng có hệ tệp mà tệp bên trong cũng cần giữ */
static void keep_setup(void) {
  static const char* const nm[] = { "persist", "efs", "sec_efs", "nvdata", "nvcfg", "protect1", "protect2", "persist_a" };
  char path[64];
  for (int i = 0; sb_ok && dino_ok && i < 8; i++) {
    sprintf(path, "/dev/block/by-name/%s", nm[i]);
    void* f = filp_open_fn(path, 0, 0);
    if (!f || IS_ERRP(f)) continue;
    if (F_INODE(f) && I_RDEV(F_INODE(f))) keep_dev[nkeep++] = I_RDEV(F_INODE(f));
    filp_close_fn(f, 0);
  }
}
/* 1 = phân vùng phần cứng cần giữ, 2 = cả một ổ phần cứng, 0 = không (dm, zram, tệp gắn qua loop…) */
static int hw_block(uint32_t d) {
  if (!nprot || !d) return 0;
  for (int i = 0; i < 5; i++)
    if (hw_ok[i] == d) return 0;
  if (is_prot_disk(d)) return 2;
  uint32_t m = parent_disk(d);
  if (m) return (m >> 20) != 7 || is_prot_disk(m); /* 7 = loop: ảnh đĩa do người dùng tự gắn */
  char path[64];
  sprintf(path, "/sys/dev/block/%u:%u/device/uevent", d >> 20, d & 0xfffffu); /* ổ thật có thiết bị đứng sau */
  void* f = filp_open_fn(path, 0, 0);
  if (!f || IS_ERRP(f)) return 0;
  filp_close_fn(f, 0);
  return 2;
}
/* lệnh thẳng xuống ổ, không cần mở-ghi: SG_IO/SEND_COMMAND (lệnh SCSI thô), MMC_IOC_*, xoá/sửa bảng phân vùng */
static int raw_disk_cmd(uint32_t c) {
  return c == 0x2285u || c == 1u || c == 0xc048b300u || c == 0xc008b301u || c == 0x1269u || c == 0x125fu;
}

/* Nhân tự mở ổ thay cho tiến trình (device-mapper, md, mount…): không đi qua do_filp_open nên lớp trên không thấy. Ví dụ ổ ảo dm
 * "linear" trỏ vào phân vùng boot rồi ghi qua ổ ảo. Mọi đường đó đều gọi một trong các hàm dưới với (dev_t, mode); mode & 2 = ghi.
 * Kiểu trả về khác nhau theo đời nhân nhưng đều là con trỏ hoặc mã lỗi. */
static void* bdev_fn[3];
static int bdev_zone(uint32_t d) {
  if (is_prot_rdev(d)) return Z_BOOT;
  int h = cur_is_su_dom() ? hw_block(d) : 0;
  return h == 2 ? Z_HARD : h ? Z_FULL : 0;
}
static void bdev_open_b(hook_fargs4_t* a, void* u) { hit(u);
  uint32_t d = (uint32_t)a->arg0;
  if (!((uint32_t)a->arg1 & 2) || !rdev_ok || !zyg_sealed || !lock_on()) return;
  int z = bdev_zone(d);
  if (!z || zone_open(z)) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-13;
  lock_rec(1, "(nhan mo ghi phan vung: dm/md/mount)");
}

/* Nhân 4.x-5.10: mount mở ổ theo đường dẫn mà không qua blkdev_get_by_dev. Kiểm SAU khi mở (con trỏ ổ thật, không lo ai tráo symlink giữa
 * chừng) rồi trả lại bằng blkdev_put. struct block_device của các đời này luôn bắt đầu bằng bd_dev. */
static void *bpath_fn, *bget_fn;
static void (*bdput_fn)(void* bdev);
/* blkdev_get(bdev, mode, holder): thất bại thì chính nó trả tham chiếu tới bdev, nên chặn cũng phải trả */
static void bdev_get_b(hook_fargs4_t* a, void* u) { hit(u);
  void* b = (void*)a->arg0;
  if (!b || !((uint32_t)a->arg1 & 2) || !rdev_ok || !zyg_sealed || !lock_on()) return;
  int z = bdev_zone(*(uint32_t*)b);
  if (!z || zone_open(z)) return;
  bdput_fn(b);
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-13;
  lock_rec(1, "(nhan mo ghi phan vung: dm/swap/mount)");
}
static void (*blkdev_put_fn)(void* bdev, uint32_t mode);
static void bdev_path_after(hook_fargs4_t* a, void* u) {
  void* b = (void*)a->ret;
  uint32_t mode = (uint32_t)a->arg1;
  if (!b || IS_ERRP(b) || !(mode & 2) || !rdev_ok || !zyg_sealed || !lock_on()) return;
  uint32_t d = *(uint32_t*)b;
  int z = bdev_zone(d);
  if (!z || zone_open(z)) return;
  blkdev_put_fn(b, mode);
  a->ret = (uint64_t)(long)-13;
  lock_rec(1, "(gan phan vung kieu ghi duoc)");
}

/* mở (chỉ đọc) các phân vùng boot để nhận diện chúng; gọi lúc nạp, và gọi lại từ tiến trình root
 * (rguard) nếu lúc nạp không thấy - KPM có thể được nạp từ app APatch, nơi không nhìn thấy /dev/block */
static void prot_parts_setup(void) {
  static int tries;
  if (nprot || !file_off_ok || tries >= 20) return;
  tries++;
  /* gọi từ tiến trình root (rguard): dùng quyền của chính nó (miền magisk mở được block device).
   * init_cred mang miền kernel, bị SELinux từ chối (-13) khi mở phân vùng. */
  void* old = 0;
  if (current_uid() != 0 && override_creds_fn && revert_creds_fn && init_cred_p) old = override_creds_fn(init_cred_p);
  static const char* dirs[] = { "/dev/block/by-name/", "/dev/block/bootdevice/by-name/" };
  char path[64];
  for (int d = 0; d < 2 && !nprot; d++)
    for (int i = 0; i < (int)(sizeof(prot_names) / sizeof(prot_names[0])) && nprot < RGK_NPROT; i++) {
      sprintf(path, "%s%s", dirs[d], prot_names[i]);
      void* f = filp_open_fn(path, 0, 0);
      if (!f || IS_ERRP(f)) {
        if (i == 0 || (i == 1 && prot_err == -2)) prot_err = f ? (int)(long)f : -1;
        continue;
      }
      prot_file[nprot] = f;
      prot_dent[nprot] = F_DENTRY(f);
      prot_rdev[nprot] = rdev_ok && F_INODE(f) ? I_RDEV(F_INODE(f)) : 0;
      nprot++;
    }
  if (rdev_ok && nprot) { prot_disks_setup(); hw_ok_setup(); keep_setup(); }
  if (old) revert_creds_fn(old);
  if (nprot || tries <= 2) logk("phan vung boot duoc bao ve: %d (loi lan dau %d, uid %u)\n", nprot, prot_err, current_uid());
}

/* 0.21: /proc/<pid>/fd/<n> cho root mở lại đường ống của tiến trình khác. Lệnh của APatch tới shell root đi qua đường ống đó: ghi vào là chèn
 * được lệnh. Hàm này được gọi qua con trỏ (mở, readlink) và nhìn đúng pid dù đường dẫn tương đối. Chỉ xét app APatch, app Root Guard và
 * shell root do chúng mở; app khác (vd zygiskd xem app của bạn) không động tới. */
static void fd_link_b(hook_fargs2_t* a, void* u) { hit(u);
  if (!lock_on() || !zyg_sealed || !a->arg0 || !dentry_path_raw_fn || !cur_is_su_dom()) return;
  char buf[96];
  char* p = dentry_path_raw_fn((void*)a->arg0, buf, sizeof(buf));
  if (!p || IS_ERRP(p) || *p != '/') return;
  int pid = 0;
  for (p++; *p >= '0' && *p <= '9' && pid < 100000000; p++) pid = pid * 10 + (*p - '0');
  uint32_t tu = (uint32_t)-1;
  int g = pid_guard(pid, &tu);
  if (g < 2 || (g == 3 && tu != sg_app_uid) || cur_trusted()) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-13;
}

static int lock_setup(void) {
  if (!file_layout()) {
    logk("nhan %x: chua ho tro khoa tep (struct file doi bo cuc), cac lop khac van chay\n", kver);
    return -3;
  }
  ktime_sec_fn = (void*)kallsyms_lookup_name("ktime_get_seconds");
  dentry_path_raw_fn = (void*)kallsyms_lookup_name("dentry_path_raw");
  fput_fn = (void*)kallsyms_lookup_name("fput");
  filp_open_fn = (void*)kallsyms_lookup_name("filp_open");
  filp_close_fn = (void*)kallsyms_lookup_name("filp_close");
  override_creds_fn = (void*)kallsyms_lookup_name("override_creds");
  revert_creds_fn = (void*)kallsyms_lookup_name("revert_creds");
  init_cred_p = (void*)kallsyms_lookup_name("init_cred");
  if (!ktime_sec_fn || !dentry_path_raw_fn || !fput_fn || !filp_open_fn || !filp_close_fn) return -1;
  void* old = 0;
  if (override_creds_fn && revert_creds_fn && init_cred_p) old = override_creds_fn(init_cred_p);
  /* kiểm tra vị trí f_path.dentry và f_mode trong struct file bằng /dev/null */
  char buf[64];
  void* w = filp_open_fn("/dev/null", 1 /* O_WRONLY */, 0);
  void* r = filp_open_fn("/dev/null", 0 /* O_RDONLY */, 0);
  if (!IS_ERRP(w) && !IS_ERRP(r) && w && r) {
    char* pw = dentry_path_raw_fn(F_DENTRY(w), buf, sizeof(buf));
    int okpath = pw && !IS_ERRP(pw) && !strcmp(pw, "/null");
    file_off_ok = okpath && (F_MODE(w) & 3) == 2 && (F_MODE(r) & 3) == 1;
    /* /dev/null là thiết bị ký tự 1:3 -> mã kernel (1<<20)|3 */
    void* ino = F_INODE(w);
    dino_ok = file_off_ok && ino && D_INODE(F_DENTRY(w)) == ino;
    rdev_ok = file_off_ok && ino && (I_MODE(ino) & 0170000) == 0020000 && I_RDEV(ino) == ((1u << 20) | 3);
    if (rdev_ok) { /* inode.i_sb, super_block.s_dev: /dev nằm trên hệ tệp không có ổ (số chính 0) */
      void* sb = *(void**)((uintptr_t)ino + 40);
      uint32_t dv = kptr((uint64_t)sb) ? *(uint32_t*)((uintptr_t)sb + 16) : 0;
      sb_ok = dv && !(dv >> 20);
    }
  }
  if (w && !IS_ERRP(w)) filp_close_fn(w, 0);
  if (r && !IS_ERRP(r)) filp_close_fn(r, 0);
  if (old) revert_creds_fn(old);
  if (file_off_ok) prot_parts_setup();
  return file_off_ok ? 0 : -2;
}
static void lock_teardown(void) {
  if (fdl_fn) { hook_unwrap(fdl_fn, fd_link_b, 0); fdl_fn = 0; }
  if (fopen_fn) { hook_unwrap(fopen_fn, file_open_b, 0); fopen_fn = 0; hk[2] &= ~0x100u; }
  for (int i = 0; i < NLH; i++) {
    if (lhooks[i].saddr) hook_unwrap(lhooks[i].saddr, lhooks[i].scb ? lhooks[i].scb : lhooks[i].cb, 0);
    if (lhooks[i].addr) hook_unwrap(lhooks[i].addr, lhooks[i].cb, 0);
    lhooks[i].saddr = lhooks[i].addr = 0;
  }
  lsm_hooks = 0;
  for (int i = 0; i < 3; i++)
    if (bdev_fn[i]) { hook_unwrap(bdev_fn[i], bdev_open_b, 0); bdev_fn[i] = 0; }
  bdev_hooked = 0;
  if (bpath_fn) { hook_unwrap(bpath_fn, 0, bdev_path_after); bpath_fn = 0; }
  if (bget_fn) { hook_unwrap(bget_fn, bdev_get_b, 0); bget_fn = 0; }
  for (int i = 0; i < nprot; i++)
    if (prot_file[i]) filp_close_fn(prot_file[i], 0);
  nprot = 0;
  ndisk = 0;
  nkeep = 0;
}

/* ---------- 10. nạp kernel module: chỉ tiến trình hệ thống (init, modprobe, ueventd) ---------- */
#define RGK_NR_init_module 105
#define RGK_NR_finit_module 273
static void kmod_check(void* fargs) {
  if (!enforce || idle) return;
  char dom[48];
  if (cur_is_zygote_domain(dom, sizeof(dom)) < 0) return; /* không xác định được -> không chặn */
  if (ctx_is(dom, 48, "u:r:init:s0") || ctx_is(dom, 48, "u:r:vendor_modprobe:s0") || ctx_is(dom, 48, "u:r:modprobe:s0") ||
      ctx_is(dom, 48, "u:r:ueventd:s0") || ctx_is(dom, 48, "u:r:kernel:s0") || ctx_is(dom, 48, "u:r:vendor_init:s0"))
    return;
  if (!zyg_sealed) { record(EV_PTRACE, current_uid(), 0, dom); return; } /* lúc khởi động: chỉ ghi lại */
  /* Danh sách trên mới đúng cho máy đã thử (4.19). Máy GKI có dịch vụ riêng của hãng nạp module cảm ứng, Wi-Fi… sau khi zygote chạy: chặn
   * nhầm là máy lên mà không dùng được. Nhân khác thì chỉ chặn đúng nhóm nguy hiểm: tiến trình su, shell và app. */
  if (!(kver >= VERSION(4, 19, 0) && kver < VERSION(4, 20, 0)) && !cur_is_su_dom() && !starts(dom, "u:r:shell:") &&
      !starts(dom, "u:r:untrusted_app") && !starts(dom, "u:r:priv_app:") && !starts(dom, "u:r:platform_app:") &&
      !starts(dom, "u:r:system_app:")) {
    record(EV_PTRACE, current_uid(), 0, dom);
    return;
  }
  hook_fargs4_t* a = (hook_fargs4_t*)fargs;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-1; /* -EPERM */
  record(EV_KMOD_BLK, current_uid(), 0, dom);
}
static void init_module_before(hook_fargs4_t* args, void* udata) { kmod_check(args); }
static void finit_module_before(hook_fargs4_t* args, void* udata) { kmod_check(args); }

/* ---------- 11. cổng root có mật khẩu ----------
 * Các UID trong danh sách (mặc định Termux và adb shell) chỉ xin được root khi cổng đang mở.
 * Mở cổng: APatch > KPModule > RootGuardK > Control: "su <PIN> [phút]". Cấu hình (do Root Guard ghi,
 * nằm trong thư mục KPM đang bị khoá): /data/adb/ap/kpm/RootGuardK/sugate  ->  pin=<cksum>  uids=a,b */
static int su_has(uint32_t uid) { return ksu ? (ksu_ok_fn && ksu_ok_fn(uid)) : su_ok_fn(uid); }
#define SG_FILE (ksu ? "/data/adb/kpm/RootGuardK/sugate" : "/data/adb/ap/kpm/RootGuardK/sugate")
#define SG_MAX 8
static uint32_t sg_uid[SG_MAX];

#define RG_SCTX_LEN 0x60
struct rg_su_profile {
  uint32_t uid, to_uid;
  char sctx[RG_SCTX_LEN];
};
static struct rg_su_profile sg_saved[SG_MAX];
static int sg_saved_ok[SG_MAX];
static int sg_in_apply;
static void* sg_add_fn;
/* CRC theo chuẩn POSIX cksum - giống lệnh `cksum` trên Android, để Root Guard tính được cùng giá trị */
static uint32_t posix_cksum(const char* s, int len) {
  uint32_t crc = 0;
  for (int i = 0; i < len; i++) {
    crc ^= (uint32_t)(uint8_t)s[i] << 24;
    for (int b = 0; b < 8; b++) crc = (crc & 0x80000000u) ? (crc << 1) ^ 0x04C11DB7u : crc << 1;
  }
  for (uint32_t l = len; l; l >>= 8) {
    crc ^= (l & 0xff) << 24;
    for (int b = 0; b < 8; b++) crc = (crc & 0x80000000u) ? (crc << 1) ^ 0x04C11DB7u : crc << 1;
  }
  return ~crc;
}
static uint32_t parse_u32(const char** pp) {
  uint32_t v = 0;
  const char* p = *pp;
  while (*p >= '0' && *p <= '9') v = v * 10 + (*p++ - '0');
  *pp = p;
  return v;
}
static void sg_load(void) {
  if (sg_loaded || !filp_open_fn || !kernel_read_fn || !filp_close_fn) return;
  /* đọc lại cấu hình: trả mọi uid đang bị rút về danh sách su trước, tránh "bỏ quên" uid bị xoá khỏi cấu hình */
  for (int i = 0; i < sg_n; i++)
    if (sg_saved_ok[i] && sg_add_fn) {
      struct rg_su_profile cur;
      if (su_prof_fn(0, sg_uid[i], &cur) != 0) {
        sg_in_apply = 1;
        su_add_fn(sg_uid[i], sg_saved[i].to_uid, sg_saved[i].sctx);
        sg_in_apply = 0;
      }
      sg_saved_ok[i] = 0;
    }
  void* f = filp_open_fn(SG_FILE, 0, 0);
  if (!f || IS_ERRP(f)) {
    sg_lerr = f ? (int)(long)f : -1;
    if (sg_lerr == -2) { /* chưa cài cổng root, hoặc vừa tắt: bỏ hết cấu hình cũ (trước 0.18 còn sót PIN/TOTP/app) */
      sg_n = 0;
      sg_pin = 0;
      sg_v2 = 0;
      sg_has_totp = 0;
      sg_mode = 0;
      sg_app_uid = 0;
      sg_mgr = 0;
      sg_until = 0;
      sg_pin_ok_until = 0;
      pa_n = 0;
      sg_loaded = 1;
    }
    return;
  }
  char buf[1024];
  loff_t pos = 0;
  ssize_t n = kread(f, buf, sizeof(buf) - 1, &pos);
  filp_close_fn(f, 0);
  if (n <= 0) return;
  if (n >= (ssize_t)sizeof(buf) - 1) logk("CANH BAO: tep sugate dai hon %d byte - co the mat dong cuoi\n", (int)sizeof(buf) - 1);
  buf[n] = 0;
  sg_n = 0;
  sg_pin = 0;
  sg_v2 = 0;
  sg_has_totp = 0;
  sg_mode = -1;
  sg_app_uid = 0;
  sg_mgr = 0;
  pa_n = 0;
  for (const char* p = buf; *p;) {
    if (starts(p, "protect=")) {
      p += 8;
      while (*p >= '0' && *p <= '9' && pa_n < PA_MAX) {
        uint32_t a = parse_u32(&p) % 100000;
        if (a >= 10000) pa_app[pa_n++] = a;
        if (*p == ',') p++;
      }
    } else if (starts(p, "totp=")) {
      p += 5;
      sg_totp_len = rg_unhex(&p, sg_totp_key, 32);
      sg_has_totp = sg_totp_len >= 10;
    } else if (starts(p, "app=")) {
      p += 4;
      uint32_t au = parse_u32(&p);
      if (au >= 10000) sg_app_uid = au;
    } else if (starts(p, "mgr=")) {
      p += 4;
      uint32_t mu = parse_u32(&p) % 100000;
      if (mu >= 10000) sg_mgr = mu;
    } else if (starts(p, "mode=")) {
      p += 5;
      sg_mode = starts(p, "pin+totp") ? 2 : starts(p, "totp") ? 1 : starts(p, "pin") ? 0 : -1;
    } else
    if (starts(p, "pin2=")) {
      /* pin2=<vòng>:<salt hex>:<băm hex>  (PBKDF2-HMAC-SHA256) */
      p += 5;
      uint32_t it = parse_u32(&p);
      int sl = 0, hl = 0;
      if (*p == ':') { p++; sl = rg_unhex(&p, sg_salt, 16); }
      if (*p == ':') { p++; hl = rg_unhex(&p, sg_hash, 32); }
      if (it >= 1000 && it <= 500000 && sl >= 8 && hl == 32) {
        sg_iter = it;
        sg_slen = sl;
        sg_v2 = 1;
      }
    } else if (starts(p, "pin=")) {
      p += 4;
      sg_pin = parse_u32(&p);
    } else if (starts(p, "uids=")) {
      p += 5;
      while (*p >= '0' && *p <= '9' && sg_n < SG_MAX) {
        sg_uid[sg_n++] = parse_u32(&p);
        if (*p == ',') p++;
      }
    }
    while (*p && *p != '\n') p++;
    if (*p) p++;
  }
  /* chế độ mặc định / hợp lệ hoá: thiếu thứ cần dùng thì lùi về cái đang có */
  if (sg_mode < 0) sg_mode = sg_has_totp ? ((sg_v2 || sg_pin) ? 2 : 1) : 0;
  if (sg_mode >= 1 && !sg_has_totp) sg_mode = 0;
  if (sg_mode != 1 && !(sg_v2 || sg_pin)) sg_mode = sg_has_totp ? 1 : 0;
  sg_lerr = 0;
  sg_loaded = 1;
  sg_apply();
  logk("cong root: %d uid can mat khau, pin %s\n", sg_n, sg_v2 ? "PBKDF2" : (sg_pin ? "cksum (cu)" : "CHUA dat"));
}
static int sg_open_left(void) {
  if (!sg_until || !ktime_sec_fn) return 0;
  int64_t l = sg_until - ktime_sec_fn();
  return l > 0 ? (int)l : 0;
}
/* Cổng root KHÔNG móc vào is_su_allow_uid (hàm chạy trên mỗi fstatat/faccessat - móc vào đó tạo dấu vân tay
 * thời gian mà công cụ dò root đo được). Thay vào đó: khi cổng đóng, rút các uid bị chặn khỏi danh sách su của
 * KernelPatch (lưu lại cấu hình của chúng); khi mở cổng thì trả lại. Chỉ móc su_add_allow_uid (hiếm khi chạy) để
 * apd/APatch thêm lại uid lúc cổng đóng thì bị giữ lại. */

static int sg_should_block(void) { return enforce && sg_loaded && SG_SET() && sg_open_left() <= 0; }
static int sg_idx(uint32_t uid) {
  for (int i = 0; i < sg_n; i++)
    if (sg_uid[i] == uid) return i;
  return -1;
}
static void sg_save(int i, uint32_t uid, uint32_t to_uid, const char* sctx) {
  sg_saved[i].uid = uid;
  sg_saved[i].to_uid = to_uid;
  int n = 0;
  if (sctx)
    for (; n < RG_SCTX_LEN - 1 && sctx[n]; n++) sg_saved[i].sctx[n] = sctx[n];
  for (; n < RG_SCTX_LEN; n++) {
    sg_saved[i].sctx[n] = 0;
    asm volatile("" ::: "memory");
  }
  sg_saved_ok[i] = 1;
}
/* đồng bộ danh sách su của KernelPatch với trạng thái cổng */
/* ADB Root của SukiSU: adbd chỉ lên root lúc cổng PIN đang mở (chưa cài cổng thì theo công tắc trong app). Cổng đóng thì tắt adbd đang có root; init tự chạy lại
 * adbd thường. */
static void* adb_task;
static int adb_pid;
static void (*send_sig_fn)(int sig, void* task, int priv);
static int sg_should_block(void);
static void sg_apply(void);
static void sg_adb_dong(void) {
  if (!adb_pid || !find_task_fn || !send_sig_fn) return;
  rcu_lock_fn();
  void* t = find_task_fn(adb_pid);
  if (t && t == adb_task && !strcmp((const char*)((uintptr_t)t + task_struct_offset.comm_offset), "adbd")) send_sig_fn(9, t, 1);
  rcu_unlock_fn();
  adb_pid = 0;
  adb_task = 0;
  logk("cong dong: ngat adb root\n");
}
static int ten_adbd(const char* f) {
  int n = 0;
  if (!kptr((uint64_t)f & ~7ull)) return 0;
  while (n < 256 && f[n]) n++;
  return n > 5 && n < 256 && !strcmp(f + n - 5, "/adbd");
}
static void ksu_adb_b(hook_fargs2_t* a, void* u) {
  a->local.data0 = 0;
  if (idle || !ten_adbd((const char*)a->arg0)) return;
  if (!sg_loaded) sg_load();
  if (sg_until && ktime_sec_fn && ktime_sec_fn() >= sg_until) { sg_until = 0; sg_apply(); }
  if (sg_should_block()) {
    a->skip_origin = 1;
    a->ret = 0; /* adbd chạy như thường, không root */
    return;
  }
  a->local.data0 = 1;
}
static void ksu_adb_a(hook_fargs2_t* a, void* u) {
  if (!a->local.data0 || a->ret || !cur_is_su_dom()) return;
  adb_task = current;
  adb_pid = cur_pid();
  record(EV_SU_GRANT, 2000, 0, "ADB Root");
}
static void sg_apply(void) {
  if (ksu && sg_should_block()) sg_adb_dong();
  if (!sg_add_fn) return; /* chưa cài được móc thêm uid -> không động vào danh sách */
  int block = sg_should_block();
  for (int i = 0; i < sg_n; i++) {
    uint32_t uid = sg_uid[i];
    struct rg_su_profile cur;
    int present = su_prof_fn(0, uid, &cur) == 0;
    if (block && present) {
      sg_save(i, uid, cur.to_uid, cur.sctx);
      su_del_fn(uid);
    } else if (!block && !present && sg_saved_ok[i]) {
      sg_in_apply = 1;
      su_add_fn(uid, sg_saved[i].to_uid, sg_saved[i].sctx);
      sg_in_apply = 0;
    }
  }
}
static void su_add_before(hook_fargs3_t* a, void* u) {
  if (idle) return;
  if (sg_in_apply) return;
  uint32_t uid = (uint32_t)a->arg0;
  int i = sg_idx(uid);
  if (enforce && !CUR_MGR()) { /* 0.22: cấp su kèm miền / uid cấm (package_config bị sửa, "kp sumgr grant") */
    const char* sx = (const char*)a->arg2;
    int l = 0;
    while (sx && l < 47 && sx[l]) l++;
    if (IS_MGR((uint32_t)a->arg1) || (sx && no_take_ctx(sx, l))) {
      a->skip_origin = 1;
      a->ret = (uint64_t)(long)-1;
      record(EV_SETUID_BLK, uid, (uint32_t)a->arg1, "(cap su kem mien/uid cam)");
      return;
    }
  }
  /* #2: báo ngay app mới được cấp root. Bỏ qua lúc khởi động (apd nạp lại cả danh sách trước khi
   * system_server chạy), uid đã có sẵn (apd ghi lại cấu hình) và uid của cổng root (đã được bạn chọn). */
  if (zyg_sealed && i < 0 && !su_has(uid))
    record(EV_SU_GRANT, uid, (uint32_t)a->arg1, a->arg2 ? (const char*)a->arg2 : "");
  if (i < 0 || !sg_should_block()) return;
  sg_save(i, uid, (uint32_t)a->arg1, (const char*)a->arg2);
  a->skip_origin = 1;
  a->ret = 0; /* báo thành công nhưng giữ uid ngoài danh sách tới khi mở cổng */
  record(EV_SU_GATED, uid, uid, "giu uid ngoai danh sach su (cong dong)");
}
/* SukiSU: không rút uid khỏi danh sách (danh sách nằm trong tệp, sai một nhịp là mất cấu hình của người dùng) mà chặn đúng hàm cấp root. Hàm này chỉ
 * chạy khi thật sự gọi su hoặc xin root qua cửa điều khiển, không phải mỗi lần mở tệp. Bị từ chối thì su báo "không thấy lệnh". */
static void ksu_esc_b(hook_fargs0_t* a, void* u) {
  if (idle) return;
  uint32_t uid = current_uid();
  if (sg_mgr && ksu_raw_mgr(uid) && sg_mgr != uid % 100000) { /* app khác tự nhận là app quản lý: SukiSU luôn cho su, ở đây thì không */
    a->skip_origin = 1;
    a->ret = (uint64_t)(long)-1;
    record(EV_SETUID_BLK, uid, uid, "SukiSU: app quan ly gia");
    return;
  }
  if (cur_half() && ksu_raw_mgr(uid)) { /* tiến trình uid 0 ngoài miền su mượn danh app quản lý để xin miền ksu */
    a->skip_origin = 1;
    a->ret = (uint64_t)(long)-1;
    record(EV_SETUID_BLK, uid, uid, "SukiSU: muon danh app quan ly");
    return;
  }
  if (sg_idx(uid) < 0) return;
  if (sg_until && ktime_sec_fn && ktime_sec_fn() >= sg_until) { sg_until = 0; sg_apply(); }
  if (!sg_should_block()) return;
  a->skip_origin = 1;
  a->ret = (uint64_t)(long)-1;
  record(EV_SU_GATED, uid, uid, "SukiSU: cong dong");
}
/* báo app mới được cấp root: đọc hồ sơ app của SukiSU (bản 4: version, key[256], curr_uid, allow_su) */
static void ksu_prof_b(hook_fargs1_t* a, void* u) {
  const uint8_t* p = (const uint8_t*)a->arg0;
  if (idle || !zyg_sealed || !kptr((uint64_t)p & ~7ull) || *(uint32_t*)p < 2 || *(uint32_t*)p > 4 || !p[264]) return;
  uint32_t uid = *(uint32_t*)(p + 260);
  if (enforce && cur_half() && !cur_trusted() && !ksud_child() && maint_now() != 2) { /* root lạ mượn danh app quản lý để cấp root; thu quyền (p[264] = 0) thì vẫn cho */
    a->skip_origin = 1;
    a->ret = (uint64_t)(long)-1;
    record(EV_LOCK_BLK, uid, 12, "(cap root muon danh app quan ly)");
    return;
  }
  if (sg_idx(uid) < 0 && !su_has(uid)) record(EV_SU_GRANT, uid, 0, "SukiSU");
}
/* Control: "su <PIN> [phút]" */
/* 0.22: gửi hàng nghìn mã CÙNG LÚC thì mã nào cũng được tính xong trước khi bộ đếm sai kịp tăng. Mỗi lúc chỉ xét một mã. */
static int sg_try_busy;
static int sg_unlock1(const char* a, char* msg, int cap);
static int sg_unlock(const char* a, char* msg, int cap) {
  if (__atomic_exchange_n(&sg_try_busy, 1, __ATOMIC_ACQUIRE)) {
    sprintf(msg, "rgk: dang kiem mot ma khac, thu lai\n");
    return -2;
  }
  int r = sg_unlock1(a, msg, cap);
  __atomic_store_n(&sg_try_busy, 0, __ATOMIC_RELEASE);
  return r;
}
static int sg_unlock1(const char* a, char* msg, int cap) {
  int64_t now = ktime_sec_fn ? ktime_sec_fn() : 0;
  if (!sg_loaded || !SG_SET()) {
    sprintf(msg, "rgk: cong root chua cai dat (rguard sugate setup)\n");
    return -1;
  }
  if (sg_hard) {
    sprintf(msg, "rgk: sai PIN qua nhieu lan - cong root KHOA toi lan khoi dong sau\n");
    return -1;
  }
  if (sg_lock_until && now < sg_lock_until) {
    sprintf(msg, "rgk: nhap sai qua nhieu, thu lai sau %ds\n", (int)(sg_lock_until - now));
    return -1;
  }
  /* tách tối đa 3 từ: pin|totp -> "<bí mật> [phút]", pin+totp -> "<PIN> <mã> [phút]" */
  const char* w[3] = {0, 0, 0};
  int wl[3] = {0, 0, 0}, nw = 0;
  const char* p = a;
  while (*p && nw < 3) {
    while (*p == ' ') p++;
    if (!*p) break;
    w[nw] = p;
    while (*p && *p != ' ') p++;
    wl[nw] = (int)(p - w[nw]);
    nw++;
  }
  int need = sg_mode == 2 ? 2 : 1;
  int pin_pre = 0;
  if (sg_mode == 2 && sg_pin_ok_until > now && nw >= 1 && nw <= 2 && wl[0] == 6) {
    /* giai đoạn 2: PIN đã đúng trong 2 phút qua -> từ đầu tiên là mã 6 số */
    pin_pre = 1;
    need = 1;
  }
  uint32_t mins = 0;
  if (nw > need) {
    const char* q = w[need];
    mins = parse_u32(&q);
  }
  if (!mins) mins = 15;
  if (mins > 240) mins = 240;
  int ok = nw >= need;
  /* PIN */
  if (ok && sg_mode != 1 && !pin_pre) {
    const char* pin = w[0];
    int plen = wl[0];
    int pok = 0;
    if (plen > 0 && plen <= 64) {
      if (sg_v2) {
        unsigned char h[32];
        rg_pbkdf2((const unsigned char*)pin, plen, sg_salt, sg_slen, sg_iter, h);
        pok = rg_ct_eq(h, sg_hash, 32);
      } else
        pok = posix_cksum(pin, plen) == sg_pin;
    }
    ok = pok;
  }
  /* mã TOTP 6 số, chấp nhận lệch 1 bước (±30 giây), không nhận lại bước đã dùng */
  int64_t used_step = -1;
  if (ok && sg_mode >= 1) {
    int ci = (sg_mode == 2 && !pin_pre) ? 1 : 0;
    const char* c = w[ci];
    int cl = wl[ci];
    int tok = 0;
    if (cl == 6 && real_sec_fn) {
      const char* q = c;
      uint32_t code = parse_u32(&q);
      int64_t st = real_sec_fn() / 30;
      for (int d = -1; d <= 1 && !tok; d++) {
        int64_t s2 = st + d;
        if (s2 <= sg_totp_last) continue;
        if (rg_totp(sg_totp_key, sg_totp_len, (uint64_t)s2) == code && q == c + 6) {
          tok = 1;
          used_step = s2;
        }
      }
    }
    ok = tok;
  }
  if (!ok) {
    sg_total_fail++;
    if (sg_total_fail >= 10) {
      sg_hard = 1;
      record(EV_SU_GATED, current_uid(), sg_total_fail, "sai PIN 10 lan - khoa cong toi khi khoi dong lai");
      sprintf(msg, "rgk: SAI ma lan thu %d - cong root KHOA toi lan khoi dong sau\n", sg_total_fail);
      return -1;
    }
    if (++sg_fail >= 5) {
      sg_fail = 0;
      sg_lock_until = now + 300;
    }
    sprintf(msg, "rgk: SAI ma (%d/10)%s\n", sg_total_fail, sg_mode == 1 ? " - ma TOTP 6 so" : sg_mode == 2 ? " - can: su <PIN> <ma 6 so>" : "");
    return -1;
  }
  sg_fail = 0;
  sg_total_fail = 0;
  if (used_step >= 0) sg_totp_last = used_step;
  sg_pin_ok_until = 0;
  sg_until = now + (int64_t)mins * 60;
  sg_apply();
  sprintf(msg, "rgk: MO cong root %u phut. Dong som: dong (hoac su-close)\n", mins);
  return 0;
}

/* Giai đoạn 1 của chế độ pin+totp: chỉ kiểm tra PIN, đúng thì nhớ 120 giây (không lưu PIN). */
static int sg_pin_only1(const char* a);
static int sg_pin_only(const char* a) {
  if (__atomic_exchange_n(&sg_try_busy, 1, __ATOMIC_ACQUIRE)) return -2;
  int r = sg_pin_only1(a);
  __atomic_store_n(&sg_try_busy, 0, __ATOMIC_RELEASE);
  return r;
}
static int sg_pin_only1(const char* a) {
  int64_t now = ktime_sec_fn ? ktime_sec_fn() : 0;
  if (!sg_loaded || sg_mode != 2 || sg_hard || (sg_lock_until && now < sg_lock_until)) return -1;
  const char* p = a;
  while (*p == ' ') p++;
  int plen = 0;
  while (p[plen] && p[plen] != ' ') plen++;
  int ok = 0;
  if (plen > 0 && plen <= 64) {
    if (sg_v2) {
      unsigned char h[32];
      rg_pbkdf2((const unsigned char*)p, plen, sg_salt, sg_slen, sg_iter, h);
      ok = rg_ct_eq(h, sg_hash, 32);
    } else
      ok = posix_cksum(p, plen) == sg_pin;
  }
  if (!ok) {
    sg_total_fail++;
    if (sg_total_fail >= 10) sg_hard = 1;
    else if (++sg_fail >= 5) { sg_fail = 0; sg_lock_until = now + 300; }
    return -1;
  }
  sg_fail = 0;
  sg_pin_ok_until = now + 120;
  return 0;
}

/* ---------- 6. ptrace ---------- */
#define RGK_NR_ptrace 117
#define RGK_PTRACE_ATTACH 16
#define RGK_PTRACE_SEIZE 0x4206
static int ptrace_hooked;

static void ptrace_before(hook_fargs4_t* args, void* udata) {
  if (idle) return;
  long req = (long)syscall_argn(args, 0);
  if (req != RGK_PTRACE_ATTACH && req != RGK_PTRACE_SEIZE) return;
  long pid = (long)syscall_argn(args, 1);
  uint32_t cu = current_uid();
  char tc[16];
  int gk;
  pid_comm((int)pid, tc);
  if (!zyg_sealed && !cu) {
    uint32_t t0;
    if (pid == 1 || pid_guard((int)pid, &t0) == 1) quen_nho();
  }
  if (guard_hit((int)pid, &gk)) {
    if (enforce) {
      args->skip_origin = 1;
      args->ret = (uint64_t)(long)-1; /* -EPERM */
      record(gk >= 2 ? EV_MEM_BLK : EV_ZYG_BLK, cu, (uint32_t)pid, tc);
      return;
    }
    record(EV_PTRACE, cu, (uint32_t)pid, tc);
    return;
  }
  /* app thường (uid >= 10000) không ptrace được tiến trình root, bỏ qua để đỡ nhiễu (vd Play Services) */
  if (cu >= 10000) return;
  record(EV_PTRACE, cu, (uint32_t)pid, tc);
}

/* ---------- điều khiển ---------- */
static int append(char* b, int pos, int cap, const char* s) {
  while (*s && pos < cap - 1) b[pos++] = *s++;
  b[pos] = 0;
  return pos;
}

static void doi_ten(const char* ten, const char* mota) { /* "name=…", "description=…": vùng này là bản sao ghi được của riêng module */
  volatile char *n = (volatile char*)__kpm_info_name + 5, *d = (volatile char*)__kpm_info_description + 12;
  int i = 0;
  do n[i] = ten[i]; while (ten[i++]);
  i = 0;
  do d[i] = mota[i]; while (mota[i++]);
}
static void thuc_day(void) {
  if (__atomic_exchange_n(&thuc_busy, 1, __ATOMIC_ACQUIRE)) return;
  if (idle && !idle_moi) {
    maint_until = 0;
    sg_until = 0;
    enforce = 1;
    doi_ten("RootGuardK", RGK_MOTA);
    idle = 0;
    sg_apply();
    logk("da thuc, gac tiep\n");
  }
  __atomic_store_n(&thuc_busy, 0, __ATOMIC_RELEASE);
}
/* Trả 0 khi làm xong, số âm khi từ chối hoặc không hiểu lệnh: SukiSU chỉ hiện "Thành công" hay mã lỗi, không hiện chữ bên dưới */
static long rgk_ctl0(const char* a0, char* __user out, int outlen) {
  long rc = 0;
  char buf[1536];
  char line[160];
  int pos = 0;
  buf[0] = 0;
  /* chuẩn hoá lệnh: bỏ khoảng trắng/xuống dòng hai đầu, chữ thường (bàn phím hay tự viết hoa chữ đầu).
   * Giữ nguyên phần PIN sau "su " vì PIN có thể có chữ hoa. */
  char cmd[128]; /* su <PIN tới 64 ký tự> <mã> <phút>; 64 byte thì PIN dài bị cắt và tính là nhập sai */
  const char* a = 0;
  if (a0) {
    while (*a0 == ' ' || *a0 == '\n' || *a0 == '\t' || *a0 == '\r') a0++;
    int n = 0;
    for (; a0[n] && n < (int)sizeof(cmd) - 1; n++) cmd[n] = a0[n];
    while (n > 0 && (cmd[n - 1] == ' ' || cmd[n - 1] == '\n' || cmd[n - 1] == '\t' || cmd[n - 1] == '\r')) n--;
    cmd[n] = 0;
    int pin_part = 0;
    for (int i = 0; i < n; i++) {
      if (cmd[i] == ' ') pin_part = 1;
      if (!pin_part && cmd[i] >= 'A' && cmd[i] <= 'Z') cmd[i] += 32;
    }
    a = cmd;
  }
  if (!idle && a && a[0] && strcmp(a, "seal") && strcmp(a, "dong") && key_thief()) {
    rc = -1;
    record(EV_LOCK_BLK, current_uid(), 1, "(lenh RootGuardK bang superkey)");
    pos = append(buf, pos, sizeof(buf), "rgk: TU CHOI - chi nhan lenh tu app APatch (KPModule > RootGuardK > Dieu khien)\n");
  } else if (idle && !idle_moi && a && (!strcmp(a, "thuc") || !strcmp(a, "wake"))) {
    thuc_day();
    if (idle) rc = -1;
    pos = append(buf, pos, sizeof(buf), idle ? "rgk: chua thuc duoc, khoi dong lai may\n" : "rgk: da THUC - dang gac tiep, cong root dong lai\n");
  } else if (idle) {
    if (a && a[0] && strcmp(a, "nghi") && strcmp(a, "rest") && strcmp(a, "status")) rc = -1;
    pos = append(buf, pos, sizeof(buf), "rgk: ban nay dang NGHI - nap ban moi, hoac go thuc de gac tiep\n");
  } else if (a && (!strcmp(a, "nghi") || !strcmp(a, "rest"))) {
    enforce = 0;
    sg_apply(); /* trả uid như khi dỡ; bản mới nạp xong tự đọc lại tệp sugate và đóng cổng */
    idle_at = ktime_sec_fn ? ktime_sec_fn() : 0;
    idle = 1;
    doi_ten("RGK-nghi", RGK_MOTA_NGHI);
    logk("dang nghi, cho nap ban moi\n");
    pos = append(buf, pos, sizeof(buf), "rgk: da NGHI - gio bam +, Tai (Load) ban moi. Dung bam Do bo. Khong nap gi thi 10 phut sau tu thuc\n");
  } else if (a && (!strcmp(a, "su-close") || !strcmp(a, "su-clone") || !strcmp(a, "suclose") || !strcmp(a, "su close") ||
            !strcmp(a, "su dong") || !strcmp(a, "su-dong") || !strcmp(a, "dong") || !strcmp(a, "close"))) {
    int was = sg_open_left();
    sg_until = 0;
    sg_apply();
    pos = append(buf, pos, sizeof(buf), was > 0 ? "rgk: da DONG cong root\n" : "rgk: cong root VON DA DONG\n");
  } else if (a && (starts(a, "su ") || !strcmp(a, "su"))) {
    sg_load();
    if (sg_unlock(a + 2, line, sizeof(line)) < 0) rc = -1;
    pos = append(buf, pos, sizeof(buf), line);
  } else if (a && (!strcmp(a, "unlock") || !strcmp(a, "monitor"))) {
    enforce = 0;
    sg_apply();
    pos = append(buf, pos, sizeof(buf), "rgk: da MO KHOA - chi theo doi\n");
  } else if (a && (!strcmp(a, "maint") || !strcmp(a, "maint het") || !strcmp(a, "maint all"))) {
    int lv = a[5] ? 2 : 1;
    maint_until = 0;
    maint_lv = lv;
    maint_budget = 64;
    if (ktime_sec_fn) maint_until = ktime_sec_fn() + (lv == 2 ? 300 : 900);
    cur_trusted(); /* chạy trong app APatch: dò luôn vị trí dòng dõi nếu chưa có */
    logk("BAO_TRI mo lv=%d\n", lv);
    pos = append(buf, pos, sizeof(buf), lv == 2 ? "rgk: MO HET 5 phut cho MOI tien trinh root - xong go seal ngay\n"
                 : "rgk: MO BAO TRI 15 phut - chi nhan APatch va app Root Guard, root khac van bi chan. Dong som: seal\n");
  } else if (a && !strcmp(a, "seal")) {
    if (maint_now()) logk("BAO_TRI dong\n");
    maint_until = 0;
    pos = append(buf, pos, sizeof(buf), "rgk: da DONG bao tri\n");
  } else if (a && !strcmp(a, "lock")) {
    enforce = 1;
    sg_apply();
    pos = append(buf, pos, sizeof(buf), "rgk: da KHOA - dang chan\n");
  } else if (a && !strcmp(a, "reset")) {
    for (int i = 0; i < EV_MAX; i++) {
      counts[i] = 0;
      asm volatile("" ::: "memory"); /* tránh gcc đổi thành memset (KP không xuất memset) */
    }
    printk_budget = 300;
    pos = append(buf, pos, sizeof(buf), "rgk: da dat lai bo dem\n");
  } else {
    sprintf(line, "RootGuardK %s che do=%s khoa=%s bao_tri_con=%ds cong_root=%s con=%ds kp=%x\n", MYKPM_VERSION,
            enforce ? "CHAN" : "THEO_DOI", lock_active() ? "KHOA" : "MO", maint_left(),
            !sg_loaded || !SG_SET() ? "TAT" : sg_hard ? "KHOA_TOI_KHI_KHOI_DONG" : (sg_open_left() > 0 ? "MO" : "DONG"), sg_open_left(), kpver);
    pos = append(buf, pos, sizeof(buf), line);
    /* KHÔNG in lại lệnh lạ: gõ nhầm "su1234" (thiếu dấu cách) sẽ làm lộ PIN vào dmesg/pstore */
    if (a && a[0] && strcmp(a, "status") && strcmp(a, "help") && strcmp(a, "?")) {
      rc = -22;
      sprintf(line, "(khong hieu lenh - lenh: maint, maint het, seal lock unlock su dong reset nghi thuc)\n");
    } else line[0] = 0;
    pos = append(buf, pos, sizeof(buf), line);
    for (int i = 1; i < EV_MAX; i++) {
      sprintf(line, "%s=%u\n", ev_name[i], counts[i]);
      pos = append(buf, pos, sizeof(buf), line);
    }
    for (int k = 0; k < 8; k++) {
      struct rgk_ev* e = &ring[(seq - k) % RING];
      if (!e->seq || e->seq + k != seq) break;
      sprintf(line, "#%u %s pid=%d %s uid=%u x=%u %s\n", e->seq, ev_name[e->kind], e->pid, e->comm, e->uid, e->extra,
              e->path);
      pos = append(buf, pos, sizeof(buf), line);
    }
  }
  /* xoá bản sao lệnh (có thể chứa PIN) khỏi ngăn xếp */
  for (int i = 0; i < (int)sizeof(cmd); i++) {
    cmd[i] = 0;
    asm volatile("" ::: "memory");
  }
  if (out && outlen > 0) {
    int n = pos + 1 < outlen ? pos + 1 : outlen;
    compat_copy_to_user(out, buf, n);
  }
  logk("%s", buf);
  return rc;
}

/* hook_unwrap, không dùng unhook(): unhook gỡ cả móc của KPM khác (NoMount…) đang đặt trên cùng hàm */
static void unhook_all(void) {
  if (sg_hooked & 4) {
    /* gỡ KPM: trả lại mọi uid đã rút để Termux không bị mất root vĩnh viễn */
    enforce = 0;
    sg_apply();
    hook_unwrap((void*)su_add_fn, su_add_before, 0);
    sg_add_fn = 0;
  }
  if (sg_hooked & 8) hook_unwrap(ksu_esc_fn, ksu_esc_b, 0);
  if (sg_hooked & 16) hook_unwrap(ksu_prof_fn, ksu_prof_b, 0);
  if (sg_hooked & 32) hook_unwrap(ksu_ioc_fn, ksu_ioctl_b, 0);
  if (sg_hooked & 64) hook_unwrap(ksu_rb_fn, ksu_reboot_b, 0);
  if (sg_hooked & 128) hook_unwrap(ksu_ini_fn, ksu_init_b, 0);
  if (sg_hooked & 512) hook_unwrap(ksu_nm_fn, nm_gac_b, 0);
  if (sg_hooked & 256) hook_unwrap(ksu_adb_fn, ksu_adb_b, ksu_adb_a);
  sg_hooked = 0;
  if (kmod_hooked & 1) unhook_syscalln(RGK_NR_init_module, init_module_before, 0);
  if (kmod_hooked & 2) unhook_syscalln(RGK_NR_finit_module, finit_module_before, 0);
  kmod_hooked = 0;
  lock_teardown();
  if (vmr_hooked) {
    unhook_syscalln(RGK_NR_process_vm_readv, vm_readv_before, 0);
    vmr_hooked = 0;
  }
  if (vmw_hooked) {
    unhook_syscalln(RGK_NR_process_vm_writev, vm_writev_before, 0);
    vmw_hooked = 0;
  }
  if (ptac_fn) {
    hook_unwrap(ptac_fn, ptac_before, 0);
    ptac_fn = 0;
  }
  if (ovr_fn) { hook_unwrap(ovr_fn, ovr_ctx_b, 0); ovr_fn = 0; }
  if (s2s_fn) { hook_unwrap(s2s_fn, sctx_sid_b, 0); s2s_fn = 0; }
  if (mdup_fn) { hook_unwrap(mdup_fn, 0, mdup_after); mdup_fn = 0; }
  if (setprocattr_fn) {
    hook_unwrap(setprocattr_fn, setprocattr_before, setprocattr_after);
    setprocattr_fn = 0;
  }
  if (ptrace_hooked) {
    unhook_syscalln(RGK_NR_ptrace, ptrace_before, 0);
    ptrace_hooked = 0;
  }
  if (do_filp_open_fn) {
    hook_unwrap(do_filp_open_fn, do_filp_open_before, do_filp_open_after);
    do_filp_open_fn = 0;
  }
  if (secsu_fn) { hook_unwrap(secsu_fn, sec_setuid_before, 0); secsu_fn = 0; }
  if (fixsu_fn) { hook_unwrap(fixsu_fn, fix_setuid_before, 0); fixsu_fn = 0; }
  if (commit_creds_fn) {
    hook_unwrap(commit_creds_fn, commit_creds_before, 0);
    commit_creds_fn = 0;
  }
}

static void rcu_none(void) { asm volatile("" ::: "memory"); }
static long rgk_init(const char* args, const char* event, void* __user reserved) {
  if (kpver != RGK_EXPECT_KPVER) {
    logk("tu choi nap: KernelPatch %x khac ban da kiem tra %x (APatch da cap nhat?)\n", kpver, RGK_EXPECT_KPVER);
    return -22;
  }
  su_ok_fn = (void*)symbol_lookup_name("is_su_allow_uid");
  su_prof_fn = (void*)symbol_lookup_name("su_allow_uid_profile");
  su_add_fn = (void*)symbol_lookup_name("su_add_allow_uid");
  su_del_fn = (void*)symbol_lookup_name("su_remove_allow_uid");
  if (!su_ok_fn || !su_prof_fn || !su_add_fn || !su_del_fn) {
    ksu_ok_fn = (void*)kallsyms_lookup_name("__ksu_is_allow_uid");
    ksu_mgr_fn = (void*)kallsyms_lookup_name("ksu_manager_uid_authorized");
    ksu_mgr_app = (void*)kallsyms_lookup_name("ksu_manager_appid");
#ifdef RGK_TEST_MGR
    if (ksu_mgr_app) *ksu_mgr_app = RGK_TEST_MGR; /* máy ảo không có app thật để SukiSU nhận ra */
#endif
    ksu_esc_fn = (void*)kallsyms_lookup_name("escape_with_root_profile");
    if (!ksu_ok_fn || !ksu_esc_fn || (!ksu_mgr_fn && !ksu_mgr_app)) {
      logk("tu choi nap: khong thay phan su cua APatch lan SukiSU\n");
      return -22;
    }
    ksu = 1;
    logk("root do SukiSU/KernelSU quan ly\n");
  }
  if (task_struct_offset.comm_offset <= 0 || cred_offset.uid_offset <= 0 || cred_offset.euid_offset <= 0 ||
      cred_offset.fsuid_offset <= 0) {
    logk("tu choi nap: thieu offset comm=%d uid=%d euid=%d fsuid=%d\n", task_struct_offset.comm_offset,
         cred_offset.uid_offset, cred_offset.euid_offset, cred_offset.fsuid_offset);
    return -22;
  }
  cred_setup();
  task_pid_nr_ns_fn = (void*)kallsyms_lookup_name("__task_pid_nr_ns");
  task_getsecid_fn = (void*)kallsyms_lookup_name("security_task_getsecid");
  if (!task_getsecid_fn) task_getsecid_fn = (void*)kallsyms_lookup_name("security_task_getsecid_subj");
  if (!task_getsecid_fn) task_getsecid_fn = (void*)kallsyms_lookup_name("security_task_getsecid_obj"); /* nhân 5.17+ */
  if (!task_getsecid_fn) { /* nhân 6.13+ */
    task_getprop_fn = (void*)kallsyms_lookup_name("security_task_getlsmprop_obj");
    if (task_getprop_fn) task_getsecid_fn = task_getprop_sid;
  }
  secid_to_secctx_fn = (void*)kallsyms_lookup_name("security_secid_to_secctx");
  release_secctx_fn = (void*)kallsyms_lookup_name("security_release_secctx");
  abort_creds_fn = (void*)kallsyms_lookup_name("abort_creds");
  cred_getsecid_fn = (void*)kallsyms_lookup_name("security_cred_getsecid");
  find_task_fn = (void*)kallsyms_lookup_name("find_task_by_vpid");
  rcu_lock_fn = (void*)kallsyms_lookup_name("__rcu_read_lock");
  rcu_unlock_fn = (void*)kallsyms_lookup_name("__rcu_read_unlock");
  if (!rcu_lock_fn || !rcu_unlock_fn) rcu_lock_fn = rcu_unlock_fn = rcu_none; /* nhân không PREEMPT: rcu_read_lock là lệnh rỗng, không có trong kallsyms;
                                                                              * trước 0.21 lớp bảo vệ bộ nhớ im lặng bỏ qua trên nhân kiểu này */
  if (args && !strcmp(args, "monitor")) enforce = 0;
  /* nạp tay từ app APatch sau khi máy đã lên: system_server đã có từ trước -> khoá zygote ngay */
  if (CUR_MGR() || (args && !strcmp(args, "sealed"))) zyg_sealed = 1;
  logk("ham: getsecid=%d secctx=%d release=%d abort_creds=%d find_task=%d rcu=%d\n", task_getsecid_fn ? 1 : 0,
       secid_to_secctx_fn ? 1 : 0, release_secctx_fn ? 1 : 0, abort_creds_fn ? 1 : 0, find_task_fn ? 1 : 0,
       (rcu_lock_fn && rcu_unlock_fn) ? 1 : 0);
  logk("offset comm=%x uid=%x euid=%x fsuid=%x pid_fn=%d\n", task_struct_offset.comm_offset, cred_offset.uid_offset,
       cred_offset.euid_offset, cred_offset.fsuid_offset, task_pid_nr_ns_fn ? 1 : 0);
  void* cc = (void*)kallsyms_lookup_name("commit_creds");
  void* dfo = (void*)kallsyms_lookup_name("do_filp_open");
  if (!cc || !dfo) {
    logk("tu choi nap: khong tim thay commit_creds=%px do_filp_open=%px\n", cc, dfo);
    return -2;
  }
  hook_err_t err = hook_wrap1(cc, commit_creds_before, 0, hku(2, 0));
  if (err) {
    logk("hook commit_creds loi %d\n", err);
    return -3;
  }
  commit_creds_fn = cc;
  {
    void* fs = real_fn("cap_task_fix_setuid");
    if (fs && !hook_wrap4(fs, fix_setuid_before, 0, hku(2, 1))) fixsu_fn = fs;
    else hk_set[2] &= ~2u;
    void* ss = real_fn("security_task_fix_setuid");
    if (ss && ss != fs && !hook_wrap4(ss, sec_setuid_before, 0, hku(2, 7))) secsu_fn = ss;
    else hk_set[2] &= ~0x80u;
  }
  err = hook_wrap3(dfo, do_filp_open_before, do_filp_open_after, hku(2, 2));
  if (err) {
    logk("hook do_filp_open loi %d\n", err);
    unhook_all();
    return -3;
  }
  do_filp_open_fn = dfo;
  err = hook_syscalln(RGK_NR_ptrace, 4, ptrace_before, 0, 0);
  if (err) {
    logk("hook ptrace loi %d (bo qua lop nay)\n", err);
  } else {
    ptrace_hooked = 1;
  }
  spa_has_lsm = kver >= VERSION(5, 1, 0);
  {
    /* selinux_setprocattr(name, value, size) ở mọi đời nhân; không có tên này mới dùng security_setprocattr (xem lhooks) */
    void* spa = real_fn("selinux_setprocattr");
    if (spa) spa_has_lsm = 0;
    else spa = real_fn("security_setprocattr");
    if (kver < VERSION(4, 12, 0)) spa_has_lsm = 1; /* 4.4, 4.9: tham số đầu là tiến trình, phần sau lùi một ô như bản có tên lsm */
    if (spa && !hook_wrap4(spa, setprocattr_before, setprocattr_after, hku(2, 4))) setprocattr_fn = spa;
  }
  if (!hook_syscalln(RGK_NR_process_vm_writev, 6, vm_writev_before, 0, 0)) vmw_hooked = 1;
  if (!hook_syscalln(RGK_NR_process_vm_readv, 6, vm_readv_before, 0, 0)) vmr_hooked = 1;
  {
    void* pa = real_fn("selinux_ptrace_access_check");
    if (!pa) pa = real_fn("security_ptrace_access_check");
    if (pa && !hook_wrap2(pa, ptac_before, 0, hku(2, 3))) ptac_fn = pa;
    else logk("khong moc duoc security_ptrace_access_check - bao ve bo nho chi con lop duong dan\n");
  }
  kfree_fn = (void*)kallsyms_lookup_name("kfree");
  {
    void* f1 = real_fn("set_security_override_from_ctx");
    void* f2 = real_fn("security_secctx_to_secid");
    void* f3 = real_fn("memdup_user");
    if (f1 && !hook_wrap2(f1, ovr_ctx_b, 0, hku(2, 9))) ovr_fn = f1;
    else hk_set[2] &= ~0x200u;
    if (f2 && !hook_wrap3(f2, sctx_sid_b, 0, 0)) s2s_fn = f2;
    if (f3 && !hook_wrap2(f3, 0, mdup_after, hku(2, 10))) mdup_fn = f3;
    else hk_set[2] &= ~0x400u;
    if (!ovr_fn || !mdup_fn) logk("lenh su cua KernelPatch: thieu moc (%d %d)\n", ovr_fn ? 1 : 0, mdup_fn ? 1 : 0);
  }
  kernel_read_fn = (void*)kallsyms_lookup_name("kernel_read");
  real_sec_fn = (void*)kallsyms_lookup_name("ktime_get_real_seconds");
  if (ksu) {
    ksu_prof_fn = real_fn("ksu_set_app_profile");
    /* KHÔNG móc anon_ksu_ioctl: hàm đó chỉ 5 lệnh và đang nằm trên ngăn xếp (KPM được nạp qua chính nó), đè lên là quay về giữa đoạn móc, sập nhân */
    ksu_ioc_fn = real_fn("ksu_supercall_handle_ioctl");
    if (!hook_wrap0(ksu_esc_fn, ksu_esc_b, 0, 0)) sg_hooked |= 8;
    if (ksu_prof_fn && !hook_wrap1(ksu_prof_fn, ksu_prof_b, 0, 0)) sg_hooked |= 16;
    if (ksu_ioc_fn && !hook_wrap2(ksu_ioc_fn, ksu_ioctl_b, 0, 0)) sg_hooked |= 32;
    ksu_nm_fn = real_fn("nomount_gac");
    int nm_goc = !ksu_nm_fn;
    if (nm_goc) ksu_nm_fn = real_fn("nm_key_preparse");
    if (ksu_nm_fn && !hook_wrap1(ksu_nm_fn, nm_gac_b, 0, (void*)(long)nm_goc)) sg_hooked |= 512;
    int co_susfs = kallsyms_lookup_name("susfs_init") != 0;
    if (co_susfs) {
      ksu_rb_fn = real_fn("ksu_handle_sys_reboot");
      if (ksu_rb_fn && !hook_wrap4(ksu_rb_fn, ksu_reboot_b, 0, 0)) sg_hooked |= 64;
    }
    if (co_susfs || ksu_nm_fn) {
      ksu_ini_fn = real_fn("escape_to_root_for_init");
      if (ksu_ini_fn && !hook_wrap0(ksu_ini_fn, ksu_init_b, 0, 0)) sg_hooked |= 128;
    }
    send_sig_fn = (void*)kallsyms_lookup_name("send_sig");
    ksu_adb_fn = real_fn("ksu_adb_root_handle_execveat");
    if (!ksu_adb_fn) ksu_adb_fn = real_fn("ksu_adb_root_handle_execve_manual");
    if (ksu_adb_fn && !hook_wrap2(ksu_adb_fn, ksu_adb_b, ksu_adb_a, 0)) sg_hooked |= 256;
    logk("moc SukiSU: cap_root=%d ho_so=%d cua_dieu_khien=%d susfs=%d adb=%d nomount=%d\n", !!(sg_hooked & 8), !!(sg_hooked & 16), !!(sg_hooked & 32), !!(sg_hooked & 64), !!(sg_hooked & 256), !!(sg_hooked & 512));
  } else if (!hook_wrap3((void*)su_add_fn, su_add_before, 0, 0)) {
    sg_hooked |= 4;
    sg_add_fn = (void*)su_add_fn;
  }
  sg_load();
  if (!hook_syscalln(RGK_NR_init_module, 3, init_module_before, 0, 0)) kmod_hooked |= 1;
  if (!hook_syscalln(RGK_NR_finit_module, 3, finit_module_before, 0, 0)) kmod_hooked |= 2;
  getppid_fn = (void*)kallsyms_lookup_name("__arm64_sys_getppid");
  if (!getppid_fn) getppid_fn = (void*)kallsyms_lookup_name("sys_getppid");
  int ls = lock_setup();
  if (dentry_path_raw_fn) {
    void* fl = real_fn("proc_fd_link");
    if (fl && !hook_wrap2(fl, fd_link_b, 0, hku(2, 5))) fdl_fn = fl;
  }
  if (!ls) {
    for (int i = 0; i < NLH; i++) {
      struct lockhook* h = &lhooks[i];
      h->saddr = lock_hook_one(real_fn(h->ssym), h->nargs, h->scb ? h->scb : h->cb, 0, i);
      h->addr = lock_hook_one(real_fn(h->sym), h->nargs, h->cb, 1, i);
      if (h->saddr) lsm_hooks++;
      if (h->saddr || h->addr) lock_hooks++;
    }
    d_find_alias_fn = (void*)kallsyms_lookup_name("d_find_alias");
    dput_fn = (void*)kallsyms_lookup_name("dput");
    {
      void* fo_ = real_fn("selinux_file_open");
      if (!fo_) fo_ = real_fn("security_file_open");
      if (fo_ && !hook_wrap2(fo_, file_open_b, 0, hku(2, 8))) fopen_fn = fo_;
      else hk_set[2] &= ~0x100u;
    }
    static const char* const bs[] = { "blkdev_get_by_dev", "bdev_open_by_dev", "bdev_file_open_by_dev" };
    for (int i = 0; i < 3; i++) {
      void* f = (void*)kallsyms_lookup_name(bs[i]);
      if (f && !hook_wrap4(f, bdev_open_b, 0, hku(2, 6))) { bdev_fn[i] = f; bdev_hooked++; }
    }
    if (kver < VERSION(5, 11, 0)) {
      void* f = (void*)kallsyms_lookup_name("blkdev_get_by_path");
      blkdev_put_fn = (void*)kallsyms_lookup_name("blkdev_put");
      if (f && blkdev_put_fn && !hook_wrap4(f, 0, bdev_path_after, 0)) { bpath_fn = f; bdev_hooked++; }
      /* nhân dựng bằng LTO (vd Unisoc 5.4) nhúng blkdev_get_by_dev vào device-mapper, swapon, ext4: hàm chung bên dưới thì không nhúng được */
      f = (void*)kallsyms_lookup_name("blkdev_get");
      bdput_fn = (void*)kallsyms_lookup_name("bdput");
      if (f && bdput_fn && !hook_wrap4(f, bdev_get_b, 0, hku(2, 6))) { bget_fn = f; bdev_hooked++; }
    }
  }
  if (rp_off || getppid_fn) logk("giu co tat mo-dun: co\n"); /* chuỗi này là dấu để module biết bản KPM có chức năng đó */
  logk("khoa bao tri: setup=%d file_off=%d rdev=%d boot_parts=%d hooks=%d/%d lsm=%d dino=%d init_cred=%d\n", ls, file_off_ok, rdev_ok, nprot, lock_hooks,
       NLH, lsm_hooks, dino_ok, init_cred_p ? 1 : 0);
  logk("lop bo sung: setprocattr=%d (lsm_arg=%d) vm_writev=%d (kver=%x)\n", setprocattr_fn ? 1 : 0, spa_has_lsm, vmw_hooked, kver);
  for (int i = 0; event && i < 23 && ((event[i] >= 'a' && event[i] <= 'z') || (event[i] >= '0' && event[i] <= '9') || event[i] == '-'); i++) {
    load_ev[i] = event[i];
    load_ev[i + 1] = 0;
  }
  if (ktime_sec_fn) load_at = (int)ktime_sec_fn();
  /* app SukiSU nạp KPM bằng shell root của nó (uid 0), nên phép hỏi uid ở trên không nhận ra: xét dòng dõi. Lúc khởi động thì ksud là con của init */
  int an_;
  if (ksu && !zyg_sealed && cur_lin(&an_) == 1) {
    zyg_sealed = 1;
    logk("nap tay tu app SukiSU - khoa ngay\n");
  }
  if (filp_open_fn) { /* báo cho bản cũ đang nghỉ (nếu có) biết đã có bản thay: nó không tự thức nữa */
    void* fm = filp_open_fn("/dev/.rgk_moi", 0, 0);
    if (fm && !IS_ERRP(fm) && filp_close_fn) filp_close_fn(fm, 0);
  }
  logk("da nap %s - che do %s\n", MYKPM_VERSION, enforce ? "CHAN" : "THEO DOI");
  return 0;
}

static long rgk_exit(void* __user reserved) {
  /* KernelPatch không cho module từ chối việc gỡ (nó giải phóng mã ngay sau hàm này). Kẻ cầm superkey ra lệnh gỡ thì cho chính nó chết tại
   * đây: mã không bị giải phóng, mọi lớp khoá chạy tiếp tới khi khởi động lại (chỉ mất tên trong danh sách KPM của APatch). */
  if (!idle && key_thief()) {
    void (*die)(long) = (void*)kallsyms_lookup_name("do_exit");
    record(EV_LOCK_BLK, current_uid(), 1, "(go RootGuardK bang superkey)");
    if (die) die(9);
  }
  unhook_all();
  logk("da go\n");
  return 0;
}

KPM_INIT(rgk_init);
KPM_CTL0(rgk_ctl0);
KPM_EXIT(rgk_exit);
