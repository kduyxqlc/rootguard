/* "su" giả cho máy ảo thử (không có APatch): su nối tới một tiến trình root chạy sẵn (su --daemon, mở từ adb root) và nhờ nó chạy lệnh
 * với đúng stdin/stdout/stderr của người gọi. Tệp /data/local/tmp/su-dong có mặt = cổng root đang đóng. Chỉ dùng trong máy ảo. */
#define _GNU_SOURCE
#include <errno.h>
#include <stddef.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <unistd.h>
#define DONG "/data/local/tmp/su-dong"
static int addr(struct sockaddr_un* a) { memset(a, 0, sizeof *a); a->sun_family = AF_UNIX; strcpy(a->sun_path + 1, "rg-su-thu"); return offsetof(struct sockaddr_un, sun_path) + 10; }
static void serve(int c) {
  char b[65536], cb[CMSG_SPACE(3 * sizeof(int))]; struct iovec v = { b, sizeof b - 1 }; struct msghdr m = { 0 }; m.msg_iov = &v; m.msg_iovlen = 1; m.msg_control = cb; m.msg_controllen = sizeof cb;
  ssize_t n = recvmsg(c, &m, 0); struct cmsghdr* h = CMSG_FIRSTHDR(&m); if (n <= 0 || !h) return; b[n] = 0;
  int fd[3]; memcpy(fd, CMSG_DATA(h), sizeof fd); int st = 1 << 8;
  if (access(DONG, F_OK)) {
    pid_t p = fork();
    if (!p) {
      signal(SIGCHLD, SIG_DFL); setsid(); for (int i = 0; i < 3; i++) dup2(fd[i], i); if (isatty(0)) ioctl(0, TIOCSCTTY, 1); for (int i = 3; i < 64; i++) close(i);
      char* av[64]; int k = 0; for (char* q = b; q < b + n && k < 63; q += strlen(q) + 1) av[k++] = q; av[k] = 0; /* môi trường đứng trước, một ô rỗng, rồi tới lệnh */
      int i = 0; clearenv(); while (av[i] && av[i][0]) putenv(av[i++]); if (av[i]) i++;
      if (av[i] && av[i][0] >= '0' && av[i][0] <= '9') { int u = atoi(av[i++]); if (setgid(u) || setuid(u)) _exit(1); }
      av[--i] = "sh"; execv("/system/bin/sh", av + i); _exit(127);
    }
    for (int i = 0; i < 3; i++) close(fd[i]);
    waitpid(p, &st, 0);
  } else dprintf(fd[2], "su: cong dong\n");
  int r = WIFEXITED(st) ? WEXITSTATUS(st) : 128 + WTERMSIG(st); if (write(c, &r, sizeof r)) {}
}
int main(int ac, char** av) {
  extern char** environ; struct sockaddr_un a; int l = addr(&a), s = socket(AF_UNIX, SOCK_SEQPACKET | SOCK_CLOEXEC, 0);
  if (ac > 1 && !strcmp(av[1], "--daemon")) {
    if (bind(s, (void*)&a, l) || listen(s, 32)) return perror("su"), 1;
    if (fork()) return 0;
    setsid(); int z = open("/dev/null", O_RDWR); dup2(z, 0); dup2(z, 1); dup2(z, 2); signal(SIGCHLD, SIG_IGN);
    for (;;) { int c = accept(s, 0, 0); if (c < 0) continue; if (!fork()) { signal(SIGCHLD, SIG_DFL); serve(c); _exit(0); } close(c); }
  }
  if (connect(s, (void*)&a, l)) return fprintf(stderr, "su: %s\n", strerror(errno)), 1;
  char b[65536]; int n = 0; for (char** e = environ; *e && n < 30000; e++) n += snprintf(b + n, sizeof b - n, "%s", *e) + 1; b[n++] = 0;
  for (int i = 1; i < ac; i++) n += snprintf(b + n, sizeof b - n, "%s", av[i]) + 1;
  char cb[CMSG_SPACE(3 * sizeof(int))] = { 0 }; struct iovec v = { b, n }; struct msghdr m = { 0 }; m.msg_iov = &v; m.msg_iovlen = 1; m.msg_control = cb; m.msg_controllen = sizeof cb;
  struct cmsghdr* h = CMSG_FIRSTHDR(&m); h->cmsg_level = SOL_SOCKET; h->cmsg_type = SCM_RIGHTS; h->cmsg_len = CMSG_LEN(3 * sizeof(int)); int fd[3] = { 0, 1, 2 }; memcpy(CMSG_DATA(h), fd, sizeof fd);
  if (sendmsg(s, &m, 0) < 0) return perror("su"), 1;
  signal(SIGINT, SIG_IGN); int r = 1; if (read(s, &r, sizeof r) != sizeof r) r = 1; return r;
}
