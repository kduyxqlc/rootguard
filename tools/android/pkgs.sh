#!/usr/bin/env bash
# Dựng kho gói thêm cho terminal root (rguard pkg) từ mã nguồn ghim trong packages.txt.
# Đầu ra out-pkgs/: <tên>-<phiên-bản>-aarch64.tar.gz (bin/ lib/ share/, chỉ tệp thường + thư mục,
# symlink chỉ tới tệp cùng thư mục) + index.txt (tên phiên-bản sha256 cỡ phụ-thuộc mô-tả) + SHA256SUMS.txt.
#
#   ./pkgs.sh              # mọi gói trong packages.txt
#   ./pkgs.sh tree zstd    # vài gói
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
PKGOUT=${PKGOUT:-$HERE/out-pkgs}
# dùng chung hàm của build.sh (NDK, fetch + kiểm sha256, conf, b_ncurses, b_zlib) nhưng không dựng bộ công cụ
OUT=${OUT:-$HERE/work/unused-out}
RG_BUILD_LIB=1 . "$HERE/build.sh"
PL=$HERE/packages.txt
# nguồn tìm ở versions.txt trước (zlib, ncurses…), rồi dòng "src" của packages.txt
field() {
    local r; r=$(awk -v n="$1" -v f="$2" '$1==n {print $f}' "$HERE/versions.txt")
    [ -n "$r" ] || r=$(awk -v n="$1" -v f="$(( $2 + 1 ))" '$1=="src" && $2==n {print $f}' "$PL")
    echo "$r"
}
RGDATA=/data/adb/root_guard
ST=$WORK/pkgroot
mkdir -p "$PKGOUT"

# đưa nhị phân vào gói: strip + chỉ libc/libm/libdl
pbin() {   # pbin <gói> <tệp> [tên]
    local d=$ST/$1/bin n=${3:-$(basename "$2")} bad
    mkdir -p "$d"; "$STRIP" --strip-all -o "$d/$n" "$2"; chmod 755 "$d/$n"
    bad=$("$READELF" -d "$d/$n" | sed -n 's/.*(NEEDED).*\[\(.*\)\]/\1/p' | grep -Ev '^lib(c|m|dl)\.so$' || true)
    [ -z "$bad" ] || { echo "LỖI: $n phụ thuộc thêm: $bad" >&2; exit 1; }
    "$READELF" -h "$d/$n" | grep 'AArch64' >/dev/null || { echo "LỖI: $n không phải aarch64" >&2; exit 1; }
    log "$1: bin/$n $(stat -c %s "$d/$n") byte"
}
plink() { ln -sf "$2" "$ST/$1/bin/$3"; }   # plink <gói> <đích cùng thư mục> <tên>

p_tree() {
    local s; s=$(fetch tree); cd "$s"
    make -j"$JOBS" CC="$CC" CFLAGS="$CFLAGS -std=c11 -D_GNU_SOURCE -D_FILE_OFFSET_BITS=64" LDFLAGS="$LDFLAGS" tree >/dev/null
    pbin tree tree
}
p_zstd() {
    local s; s=$(fetch zstd); cd "$s"
    make -C programs -j"$JOBS" CC="$CC" AR="$AR" CFLAGS="$CFLAGS" LDFLAGS="$LDFLAGS" \
        HAVE_ZLIB=0 HAVE_LZMA=0 HAVE_LZ4=0 HAVE_THREAD=1 zstd-release >/dev/null
    pbin zstd programs/zstd
    for n in unzstd zstdcat zstdmt; do plink zstd zstd "$n"; done
}
p_xz() {
    local s; s=$(fetch xz); cd "$s"
    conf --disable-shared --enable-static --disable-doc --disable-scripts --disable-lzmadec --disable-lzmainfo \
        --disable-xzdec --disable-nls
    make -j"$JOBS" >/dev/null
    pbin xz src/xz/xz
    for n in unxz xzcat lzma unlzma lzcat; do plink xz xz "$n"; done
}
p_sqlite() {
    local s; s=$(fetch sqlite); cd "$s"
    # shell không readline (bionic không có); lịch sử lệnh bỏ qua
    "$CC" $CFLAGS $LDFLAGS -DSQLITE_THREADSAFE=0 -DSQLITE_OMIT_LOAD_EXTENSION -DSQLITE_ENABLE_FTS5 \
        -DSQLITE_ENABLE_JSON1 -DSQLITE_ENABLE_DBSTAT_VTAB -DHAVE_USLEEP -o sqlite3 shell.c sqlite3.c -lm
    pbin sqlite sqlite3
}
p_libevent() {
    done_mark libevent && return; local s; s=$(fetch libevent); cd "$s"
    conf --prefix="$PREFIX" --disable-shared --enable-static --disable-openssl --disable-samples \
        --disable-libevent-regress --disable-debug-mode
    make -j"$JOBS" >/dev/null && make install >/dev/null
    mark libevent
}
p_tmux() {
    b_ncurses; p_libevent
    local s; s=$(fetch tmux); cd "$s"
    # glob() chỉ có trong bionic từ API 28 (Android 9): riêng tmux dựng cho API 28
    local CC="$TC/bin/${HOST}28-clang"; export CC
    # ổ cắm phiên: thư mục tạm của shell root (rguard term, root 0700), không /tmp (Android không có)
    CPPFLAGS="$CPPFLAGS -D_PATH_TMP=\\\"$RGDATA/term/tmp/\\\"" \
    LIBEVENT_CFLAGS="-I$PREFIX/include" LIBEVENT_LIBS="-levent_core" \
    LIBNCURSES_CFLAGS="-I$PREFIX/include" LIBNCURSES_LIBS="-lncursesw" \
    conf --disable-utf8proc --disable-systemd --disable-sixel LIBS="-lncursesw"
    make -j"$JOBS" >/dev/null
    pbin tmux tmux
}

p_rsync() {
    local s; s=$(fetch rsync); cd "$s"
    conf --disable-openssl --disable-xxhash --disable-zstd --disable-lz4 --disable-md2man --disable-iconv --disable-locale \
        --disable-acl-support --disable-xattr-support --disable-roll-simd --with-included-popt --with-included-zlib --disable-debug
    make -j"$JOBS" rsync >/dev/null; pbin rsync rsync
}
p_strace() {
    local s; s=$(fetch strace); cd "$s"
    # bionic khai báo epoll_event.data là một số, không có epoll_data_t như glibc: khai báo lại trong đúng tệp này
    sed -i 's|^#include <sys/epoll.h>|&\ntypedef union { void *ptr; int fd; uint32_t u32; uint64_t u64; } epoll_data_t;\nstruct rg_epoll_event { uint32_t events; epoll_data_t data; };\n#define epoll_event rg_epoll_event|' src/epoll.c
    CPPFLAGS="$CPPFLAGS -D_GNU_SOURCE -Din_addr_t=__UINT32_TYPE__ -Dfputs_unlocked=fputs" conf --enable-mpers=no --without-libdw --without-libunwind --without-libiberty --without-libselinux --disable-gcc-Werror
    make -j"$JOBS" >/dev/null; pbin strace src/strace
}
p_libpcap() {
    done_mark libpcap && return; local s; s=$(fetch libpcap); cd "$s"
    conf --prefix="$PREFIX" --with-pcap=linux --disable-shared --without-libnl --disable-usb --disable-netmap --disable-bluetooth --disable-dbus --disable-rdma
    make -j"$JOBS" >/dev/null && make install >/dev/null; mark libpcap
}
p_tcpdump() {
    p_libpcap; local s; s=$(fetch tcpdump); cd "$s"
    PATH="$PREFIX/bin:$PATH" conf --without-crypto --without-smi --without-cap-ng
    make -j"$JOBS" >/dev/null; pbin tcpdump tcpdump
}
p_iperf3() {
    local s; s=$(fetch iperf3); cd "$s"
    conf --without-openssl --without-sctp --disable-shared --enable-static
    make -j"$JOBS" >/dev/null; pbin iperf3 src/iperf3
}
p_socat() {
    local s; s=$(fetch socat); cd "$s"
    export ac_cv_header_resolv_h=no   # bionic không công khai struct __res_state; bỏ tuỳ chọn chỉnh DNS, tra tên vẫn chạy
    conf --disable-openssl --disable-readline --disable-libwrap --disable-posixmq --disable-sctp --disable-dccp
    make -j"$JOBS" socat >/dev/null; pbin socat socat
}
p_ncdu() {
    b_ncurses; local s; s=$(fetch ncdu); cd "$s"
    conf --with-ncursesw LIBS="-lncursesw"
    make -j"$JOBS" >/dev/null; pbin ncdu ncdu
}
p_7zip() {
    local s; s=$(fetch 7zip); cd "$s"/CPP/7zip/Bundles/Alone2
    # timespec_get() chỉ có trong bionic từ API 29
    sed -i '/#define ZIP7_USE_timespec_get/d' ../../../Windows/TimeUtils.cpp
    # hàm AES/SHA của 7zip chỉ chạy sau khi nó hỏi chip có hỗ trợ; -march ở đây để trình dịch chịu dựng các hàm đó
    make -j"$JOBS" -f ../../cmpl_clang.mak O=o CC="$CC" CXX="$CXX -static-libstdc++" CFLAGS_BASE_LIST="-c" LOCAL_FLAGS="-fPIE -march=armv8-a+aes+sha2+crc -DZ7_AFFINITY_DISABLE -Wno-everything" \
        LDFLAGS="-pie" LDFLAGS_STATIC="-pie -static-libstdc++ -s" LIB2="" MY_LIBS="" CFLAGS_WARN="" >/dev/null
    pbin 7zip o/7zz; plink 7zip 7zz 7z
}
p_file() {   # bảng nhận dạng (magic.mgc) phải do đúng bản file này trên máy dựng tạo ra
    local s; s=$(fetch file); mkdir -p "$s/host"
    ( cd "$s/host"; env -u CC -u CXX -u CFLAGS -u CPPFLAGS -u LDFLAGS -u LD -u AR -u RANLIB -u NM -u STRIP -u OBJCOPY \
        ../configure --disable-shared --enable-static --disable-zlib --disable-bzlib --disable-xzlib --disable-zstdlib --disable-lzlib --disable-libseccomp >/dev/null; make -j"$JOBS" >/dev/null )
    cd "$s"; mkdir -p dich; cd dich
    ../configure --host=$HOST --disable-shared --enable-static --disable-zlib --disable-bzlib --disable-xzlib --disable-zstdlib --disable-lzlib --disable-libseccomp \
        --datadir="$RGDATA/pkgs/file/share" >/dev/null
    make -j"$JOBS" FILE_COMPILE="$s/host/src/file" >/dev/null
    pbin file src/file; mkdir -p "$ST/file/share/misc"; cp "$s/host/magic/magic.mgc" "$ST/file/share/misc/"
}
p_patch() { local s; s=$(fetch patch); cd "$s"; conf --disable-xattr; make -j"$JOBS" >/dev/null; pbin patch src/patch; }
p_diffutils() {
    local s n; s=$(fetch diffutils); cd "$s"; conf; make -j"$JOBS" -C lib >/dev/null; make -j"$JOBS" -C src >/dev/null
    for n in diff cmp diff3 sdiff; do pbin diffutils src/$n; done
}
p_gawk() { local s; s=$(fetch gawk); cd "$s"; conf --disable-extensions --without-readline --without-mpfr --disable-pma; make -j"$JOBS" -C support >/dev/null; make -j"$JOBS" gawk >/dev/null; pbin gawk gawk; }
p_lua() {
    local s; s=$(fetch lua); cd "$s/src"
    make -j"$JOBS" CC="$CC -std=gnu99" AR="$AR rcu" RANLIB="$RANLIB" MYCFLAGS="$CFLAGS -DLUA_USE_POSIX -DLUA_USE_DLOPEN" MYLDFLAGS="$LDFLAGS" MYLIBS="-ldl" lua luac >/dev/null
    pbin lua lua; pbin lua luac
}
p_dropbear() {   # chỉ phần khách: ssh, scp, tạo khoá. Không dựng máy chủ: gói này không được mở cổng vào máy
    local s; s=$(fetch dropbear); cd "$s"
    printf '#define DROPBEAR_SVR_PASSWORD_AUTH 0\n#define DROPBEAR_SVR_PAM_AUTH 0\n#define DROPBEAR_CLI_PASSWORD_AUTH 1\n#define DROPBEAR_PATH_SSH_PROGRAM "%s/pkgs/bin/ssh"\n' "$RGDATA" > localoptions.h
    conf --disable-zlib --disable-syslog --disable-lastlog --disable-utmp --disable-utmpx --disable-wtmp --disable-wtmpx --disable-shadow --disable-harden
    # getpass() chỉ có trong bionic từ API 35: hỏi mật khẩu qua /dev/tty, tắt hiện chữ
    cat > src/rg_getpass.h <<'EOF'
#include <stdio.h>
#include <string.h>
#include <termios.h>
#include <unistd.h>
#include <fcntl.h>
static inline char *rg_getpass(const char *p) {
	static char b[256]; struct termios o, n; ssize_t k = 0; char c; int f = open("/dev/tty", O_RDWR | O_CLOEXEC), t;
	if (f < 0) return NULL;
	t = tcgetattr(f, &o) == 0;
	if (t) { n = o; n.c_lflag &= ~(ECHO | ISIG); tcsetattr(f, TCSAFLUSH, &n); }
	(void)!write(f, p, strlen(p));
	while (read(f, &c, 1) == 1 && c != '\n' && c != '\r') { if (c == 3) { k = -1; break; } if (k < (ssize_t)sizeof b - 1) b[k++] = c; }
	if (t) tcsetattr(f, TCSAFLUSH, &o);
	(void)!write(f, "\n", 1); close(f);
	if (k < 0) return NULL;
	b[k] = 0; return b;
}
#define getpass rg_getpass
EOF
    sed -i 's/^#include "includes.h"/&\n#include "rg_getpass.h"/' src/cli-auth.c
    grep -q rg_getpass src/cli-auth.c || die "không chèn được getpass"
    make -j"$JOBS" PROGRAMS="dbclient dropbearkey scp" >/dev/null
    pbin dropbear dbclient; pbin dropbear dropbearkey; pbin dropbear scp; plink dropbear dbclient ssh; plink dropbear dropbearkey ssh-keygen
}
p_tig() {
    b_ncurses; local s; s=$(fetch tig); cd "$s"
    local CC="$TC/bin/${HOST}28-clang"; export CC   # iconv() chỉ có trong bionic từ API 28 (Android 9), như tmux
    conf --with-ncursesw --without-readline --without-pcre --without-pcre2 LIBS="-lncursesw" --sysconfdir="$RGDATA/pkgs/tig/share"
    make -j"$JOBS" >/dev/null; pbin tig src/tig; mkdir -p "$ST/tig/share"; cp tigrc "$ST/tig/share/"
}
p_lz4() { local s n; s=$(fetch lz4); cd "$s"; make -C programs -j"$JOBS" CC="$CC" AR="$AR" CFLAGS="$CFLAGS" LDFLAGS="$LDFLAGS" lz4 >/dev/null; pbin lz4 programs/lz4; for n in unlz4 lz4cat; do plink lz4 lz4 "$n"; done; }
p_nnn() {
    b_ncurses; local s; s=$(fetch nnn); cd "$s"
    make CC="$CC" O_NORL=1 O_NOMOUSE=0 CFLAGS="$CFLAGS $CPPFLAGS -D_GNU_SOURCE" LDFLAGS="$LDFLAGS" LDLIBS="-lncursesw" CFLAGS_CURSES="" LDLIBS_CURSES="-lncursesw" nnn >/dev/null
    pbin nnn nnn
}
p_fastfetch() {   # glob() cần API 28 (Android 9)
    local s; s=$(fetch fastfetch); cd "$s"
    sed -i 's|__has_include(<EGL/egl.h>)|0|' src/detection/opengl/opengl_linux.c   # NDK có EGL nhưng không có GL/gl.h
    env -u CC -u CXX -u CFLAGS -u CPPFLAGS -u LDFLAGS cmake -B dung -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 \
        -DCMAKE_BUILD_TYPE=Release -DBUILD_FLASHFETCH=OFF -DBUILD_TESTS=OFF -DENABLE_SYSTEM_YYJSON=OFF -DENABLE_EGL=OFF -DENABLE_GLX=OFF -DENABLE_OSMESA=OFF -DENABLE_VULKAN=OFF -DENABLE_OPENCL=OFF >/dev/null
    cmake --build dung -j"$JOBS" --target fastfetch >/dev/null; pbin fastfetch dung/fastfetch
}

# đóng gói tất định: tên sắp xếp, chủ 0:0, giờ 0, gzip không ghi tên/giờ
pack() {   # pack <gói>
    local n=$1 v f d
    v=$(ver "$n"); d=$ST/$n; f=$PKGOUT/$n-$v-aarch64.tar.gz
    # chỉ tệp thường, thư mục, symlink tới tệp cùng thư mục
    if find "$d" ! -type f ! -type d ! -type l | grep -q .; then echo "LỖI: $n có tệp đặc biệt" >&2; exit 1; fi
    find "$d" -type l | while read -r l; do t=$(readlink "$l"); case "$t" in */*|.|..|'') echo "LỖI: symlink lạ $l -> $t" >&2; exit 1;; esac; done
    find "$d" -type d -exec chmod 755 {} +; find "$d" -type f ! -perm -u+x -exec chmod 644 {} +
    ( cd "$d" && tar --sort=name --owner=0 --group=0 --numeric-owner --mtime=@0 --format=gnu -cf - * ) | gzip -9n >"$f"
    log "$(basename "$f") $(stat -c %s "$f") byte"
}

ALL=$(awk '$1=="pkg"{print $2}' "$PL")
LIST=${*:-$ALL}
fail=""
for p in $LIST; do
    awk -v n="$p" '$1=="pkg" && $2==n{f=1} END{exit !f}' "$PL" || { echo "Không có gói $p" >&2; exit 1; }
    log "Dựng gói $p $(ver "$p")"
    rm -rf "${ST:?}/$p"; mkdir -p "$ST/$p"
    set +e; ( set -e; "p_$p"; pack "$p" ) >"$WORK/pkg-$p.log" 2>&1; rc=$?; set -e
    if [ $rc -ne 0 ]; then fail="$fail $p"; echo "!! $p lỗi, xem $WORK/pkg-$p.log:" >&2; tail -20 "$WORK/pkg-$p.log" >&2; fi
    grep -a '^.\[1;32m==>' "$WORK/pkg-$p.log" | sed 's/^/   /' || true
done
# index.txt: mọi gói có tệp trong out-pkgs (đúng phiên bản hiện tại)
: >"$PKGOUT/index.txt"
for p in $ALL; do
    v=$(ver "$p"); f=$PKGOUT/$p-$v-aarch64.tar.gz; [ -f "$f" ] || continue
    awk -v n="$p" -v v="$v" -v s="$(sha256sum "$f" | cut -c1-64)" -v z="$(stat -c %s "$f")" \
        '$1=="pkg" && $2==n {d=$3; $1=$2=$3=""; sub(/^ +/,""); print n, v, s, z, d, $0}' "$PL" >>"$PKGOUT/index.txt"
done
( cd "$PKGOUT" && rm -f SHA256SUMS.txt && sha256sum index.txt *-aarch64.tar.gz >SHA256SUMS.txt )
log "Xong. Đầu ra: $PKGOUT"; cat "$PKGOUT/index.txt"
[ -z "$fail" ] || { echo "Chưa dựng được:$fail" >&2; exit 1; }
