#!/usr/bin/env bash
# Dựng bộ công cụ dòng lệnh cho app Root Guard (Android arm64, bionic, API 26) từ mã nguồn upstream.
# Đầu ra: out/jniLibs/arm64-v8a/lib<tên>.so (nhị phân chạy được) + out/assets/usr/... (terminfo, nanorc...).
# Thư viện phụ (zlib, ncurses, mbedtls) liên kết tĩnh; chỉ libc/libm/libdl của Android là động.
#
#   ./build.sh                 # dựng mặc định: busybox jq nano bash curl less htop vim git
#   ./build.sh nano bash       # chỉ dựng vài công cụ
#   NDK=/đường/ndk ./build.sh  # chỉ định NDK (mặc định $ANDROID_HOME/ndk/26.3.11579264)
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
API=${API:-26}
NDK=${NDK:-${ANDROID_NDK_HOME:-${ANDROID_HOME:-/opt/android}/ndk/26.3.11579264}}
DL=${DL:-$HERE/dl}
WORK=${WORK:-$HERE/work}
OUT=${OUT:-$HERE/out}
JOBS=${JOBS:-$(nproc)}
PKG=io.github.kduyxqlc.rootguard
# Thư mục dữ liệu trên máy (app giải nén assets vào đây); dùng làm mặc định biên dịch sẵn.
APPFILES=/data/data/$PKG/files
DEFAULT_TOOLS="busybox jq nano bash curl less htop vim git"

TC=$NDK/toolchains/llvm/prebuilt/linux-x86_64
[ -x "$TC/bin/clang" ] || { echo "Không thấy NDK ở $NDK (đặt NDK=...)" >&2; exit 1; }
HOST=${HOST:-aarch64-linux-android}   # HOST=x86_64-linux-android: busybox cho máy ảo thử (emulator.yml)
export CC="$TC/bin/$HOST$API-clang" CXX="$TC/bin/$HOST$API-clang++"
export AR="$TC/bin/llvm-ar" RANLIB="$TC/bin/llvm-ranlib" STRIP="$TC/bin/llvm-strip" NM="$TC/bin/llvm-nm"
export LD="$TC/bin/ld.lld" OBJCOPY="$TC/bin/llvm-objcopy" READELF="$TC/bin/llvm-readelf"
PREFIX=$WORK/prefix                 # thư viện tĩnh dùng chung
export CFLAGS="-O2 -fPIE -fPIC -ffunction-sections -fdata-sections"
export CPPFLAGS="-I$PREFIX/include"
export LDFLAGS="-L$PREFIX/lib -pie -Wl,--gc-sections -Wl,-z,relro,-z,now"
export PKG_CONFIG_LIBDIR="$PREFIX/lib/pkgconfig" PKG_CONFIG_PATH=""
JNI=$OUT/jniLibs/arm64-v8a
ASSETS=$OUT/assets/usr
mkdir -p "$DL" "$WORK" "$ASSETS/share" "$PREFIX/lib" "$PREFIX/include" "$JNI" "$ASSETS"

log() { printf '\033[1;32m==>\033[0m %s\n' "$*"; }

# ---------- tải + kiểm sha256 ----------
field() { awk -v n="$1" -v f="$2" '$1==n {print $f}' "$HERE/versions.txt"; }
ver() { field "$1" 2; }
fetch() {   # fetch <tên> -> giải nén vào $WORK/<tên>-<ver>, in đường dẫn
    local n=$1 v url sum f d
    v=$(ver "$n"); url=$(field "$n" 3); sum=$(field "$n" 4)
    [ -n "$v" ] || { echo "Không có $n trong versions.txt" >&2; exit 1; }
    d=$WORK/src/$n-$v
    if [ "${url#git+}" != "$url" ]; then   # nguồn git: ghim bằng mã commit (cột 4) thay cho sha256
        if [ ! -d "$d" ]; then
            git -c advice.detachedHead=false clone -q --depth 1 --branch "v$v" "${url#git+}" "$d.part" >&2
            mv "$d.part" "$d"
        fi
        [ "$(git -C "$d" rev-parse HEAD)" = "$sum" ] || { echo "SAI commit: $n $v" >&2; rm -rf "$d"; exit 1; }
        echo "$d"; return
    fi
    f=$DL/$(basename "$url")
    # nguồn chính hỏng hoặc trả tệp sai băm -> thử nguồn dự phòng (cột 5)
    for u in "$url" "$(field "$n" 5)"; do
        [ -f "$f" ] && break
        [ -n "$u" ] || continue
        curl -fSL --connect-timeout 20 --speed-limit 1000 --speed-time 30 --retry 2 -o "$f.part" "$u" >&2 || { echo "!! $n: không tải được từ $u" >&2; rm -f "$f.part"; continue; }
        if echo "$sum  $f.part" | sha256sum -c --quiet - >&2; then mv "$f.part" "$f"; else echo "!! $n: sai sha256 từ $u" >&2; rm -f "$f.part"; fi
    done
    echo "$sum  $f" | sha256sum -c --quiet - >&2 || { echo "SAI sha256: $f" >&2; rm -f "$f"; exit 1; }
    # luôn giải nén lại: dựng sạch, không phụ thuộc lần dựng trước
    rm -rf "$d"
    if [ ! -d "$d" ]; then
        mkdir -p "$WORK/src/.x" && rm -rf "$WORK/src/.x/"*
        tar -xf "$f" -C "$WORK/src/.x"
        # có gói (7zip) để tệp ngay ở gốc, không bọc trong một thư mục
        if [ "$(ls -A "$WORK/src/.x" | wc -l)" = 1 ]; then mv "$WORK/src/.x/"* "$d"; else mv "$WORK/src/.x" "$d"; fi
    fi
    echo "$d"
}
done_mark() { [ -f "$WORK/.done-$1-$(ver "$1")" ]; }
mark() { touch "$WORK/.done-$1-$(ver "$1")"; }

# cài nhị phân thành lib<tên>.so (strip), kiểm phụ thuộc chỉ libc/libm/libdl
install_bin() {   # install_bin <tệp> <tên>
    local src=$1 name=$2 dst=$JNI/lib$2.so bad
    "$STRIP" --strip-all -o "$dst" "$src"
    bad=$("$READELF" -d "$dst" | sed -n 's/.*(NEEDED).*\[\(.*\)\]/\1/p' | grep -Ev '^lib(c|m|dl)\.so$' || true)
    if [ -n "$bad" ]; then echo "LỖI: lib$name.so phụ thuộc thêm: $bad" >&2; exit 1; fi
    log "lib$name.so $(stat -c %s "$dst") byte"
}

conf() {   # configure chung cho autotools
    ./configure --host=$HOST --build="$(./config.guess 2>/dev/null || echo x86_64-pc-linux-gnu)" \
        --disable-nls "$@" >/dev/null
}

# ---------- thư viện ----------
b_zlib() {
    done_mark zlib && return; local s; s=$(fetch zlib); cd "$s"
    CHOST=$HOST ./configure --static --prefix="$PREFIX" >/dev/null
    make -j"$JOBS" libz.a >/dev/null && make install >/dev/null
    mark zlib
}

# Danh sách terminal dịch sẵn vào ncurses (dùng khi không tìm thấy terminfo) + đưa vào assets.
TERMS="xterm-256color,xterm,screen-256color,screen,tmux-256color,vt100,linux,dumb"
b_ncurses() {
    done_mark ncurses && return; local s; s=$(fetch ncurses); cd "$s"
    command -v tic >/dev/null || { echo "cần tic/infocmp trên máy dựng (gói ncurses-bin)" >&2; exit 1; }
    conf --prefix="$PREFIX" --without-shared --with-normal --without-debug --without-cxx --without-cxx-binding \
        --without-ada --without-tests --without-progs --without-manpages --enable-widec --disable-stripping \
        --enable-pc-files --with-pkg-config-libdir="$PREFIX/lib/pkgconfig" \
        --with-default-terminfo-dir="$APPFILES/usr/share/terminfo" \
        --with-terminfo-dirs="$APPFILES/usr/share/terminfo:/system/etc/terminfo" \
        --with-fallbacks="$TERMS" --disable-db-install --without-gpm
    make -j"$JOBS" >/dev/null && make install >/dev/null
    # tên không đuôi w cho các gói tìm -lncurses / <curses.h>
    for l in ncurses tinfo; do [ -f "$PREFIX/lib/lib${l}w.a" ] && ln -sf "lib${l}w.a" "$PREFIX/lib/lib$l.a"; done
    ln -sf libncursesw.a "$PREFIX/lib/libcurses.a"
    for h in "$PREFIX"/include/ncursesw/*.h; do ln -sf "ncursesw/$(basename "$h")" "$PREFIX/include/"; done
    mkdir -p "$PREFIX/include/ncurses" && for h in "$PREFIX"/include/ncursesw/*.h; do ln -sf "../ncursesw/$(basename "$h")" "$PREFIX/include/ncurses/"; done
    mark ncurses
}
# terminfo nhỏ cho assets (bằng tic của máy dựng, từ terminfo.src của đúng bản ncurses)
terminfo_assets() {
    local s; s=$(fetch ncurses)
    rm -rf "$ASSETS/share/terminfo"; mkdir -p "$ASSETS/share/terminfo"
    tic -x -o "$ASSETS/share/terminfo" -e "$TERMS" "$s/misc/terminfo.src"
}

b_mbedtls() {
    done_mark mbedtls && return; local s; s=$(fetch mbedtls); cd "$s"
    make -C library -j"$JOBS" CC="$CC" AR="$AR" CFLAGS="$CFLAGS -I../include" \
        libmbedcrypto.a libmbedx509.a libmbedtls.a >/dev/null
    cp library/libmbed*.a "$PREFIX/lib/" && cp -r include/mbedtls include/psa "$PREFIX/include/"
    mark mbedtls
}

# ---------- công cụ ----------
b_busybox() {
    local s; s=$(fetch busybox); cd "$s"
    make defconfig HOSTCC=gcc >/dev/null
    # Tắt applet không hợp bionic/Android hoặc nguy hiểm khi lỡ chạy bằng root.
    local off="STATIC SELINUX FEATURE_HAVE_RPC FEATURE_MOUNT_NFS FEATURE_INETD_RPC FEATURE_UTMP FEATURE_WTMP
        PAM FEATURE_SYSLOG FEATURE_SYSLOGD_CFG LOGGER SYSLOGD KLOGD LOGREAD
        WALL LAST USERS WHO W RUNLEVEL MESG
        SWAPON SWAPOFF FEATURE_SWAPONOFF_LABEL HALT POWEROFF REBOOT INIT LINUXRC
        ADDUSER ADDGROUP DELUSER DELGROUP PASSWD CHPASSWD CRYPTPW MKPASSWD SU SULOGIN LOGIN VLOCK GETTY
        FEATURE_SHADOWPASSWDS USE_BB_SHADOW USE_BB_PWD_GRP
        CONSPY LOADFONT SETFONT SHOWKEY SETKEYCODES LOADKMAP DUMPKMAP KBD_MODE OPENVT CHVT DEALLOCVT
        HUSH FDISK MKFS_EXT2 MKE2FS MKFS_VFAT MKFS_MINIX MKFS_REISER MKSWAP
        IPCS IPCRM FSCK_MINIX ZCIP UDHCPC UDHCPD DHCPRELAY UDHCPC6 DUMPLEASES
        TC NSLOOKUP ETHER_WAKE ARPING HDPARM BLKDISCARD UBIATTACH UBIDETACH UBIMKVOL UBIRMVOL UBIRSVOL UBIUPDATEVOL
        NANDWRITE NANDDUMP FLASHCP FLASH_ERASEALL FLASH_LOCK FLASH_UNLOCK
        MDEV INSMOD RMMOD MODPROBE DEPMOD LSMOD MODINFO MODPROBE_SMALL
        SEEDRNG CRYPT FEATURE_IPV6_DISABLE_CHECK MAKEDEVS RDATE NTPD
        START_STOP_DAEMON SVC SVOK RUNSV RUNSVDIR SV SVLOGD CHPST SETUIDGID ENVUIDGID ENVDIR SOFTLIMIT
        HWCLOCK HOSTID LOGNAME ADJTIMEX FEATURE_SYNC_FANCY FEATURE_MTAB_SUPPORT MOUNT UMOUNT LOSETUP SWITCH_ROOT PIVOT_ROOT CHROOT FREERAMDISK FSFREEZE
        MKDOSFS MKFS_VFAT FSCK DEVMEM RAIDAUTORUN RUN_INIT BOOTCHARTD ACPID RESUME WATCHDOG RTCWAKE FDFORMAT FDFLUSH
        PARTPROBE BLOCKDEV I2CGET I2CSET I2CDUMP I2CDETECT I2CTRANSFER TELNETD FTPD HTTPD DNSD TFTPD INETD FAKEIDENTD
        NBDCLIENT DPKG DPKG_DEB RPM RPM2CPIO ADD_SHELL REMOVE_SHELL SETCONSOLE SETLOGCONS FBSET FBSPLASH FSTRIM
        LPD LPR LPQ SENDMAIL POPMAILDIR CROND CRONTAB IFUP IFDOWN SETSERIAL SLATTACH UBIRENAME EJECT BEEP CHAT
        MICROCOM SMEMCAP READPROFILE RDEV MT SHRED SHELL_HUSH CPIO FEATURE_CPIO_O"
    local k
    for k in $off; do sed -i "s/^CONFIG_$k=y/# CONFIG_$k is not set/" .config; done
    # bionic API 26 không có glob(): dùng glob riêng của ash
    for k in ASH_INTERNAL_GLOB; do sed -i "s/^# CONFIG_$k is not set/CONFIG_$k=y/" .config; done
    sed -i 's|^CONFIG_PREFIX=.*|CONFIG_PREFIX="./_install"|' .config
    # bionic đã có struct in6_ifreq (linux/in6.h)
    sed -i 's/^# ifndef _LINUX_IN6_H$/# if !defined(_LINUX_IN6_H) \&\& !defined(__BIONIC__)/' networking/interface.c
    sed -i '/^#if ENABLE_FEATURE_IPV6$/{N;s/^#if ENABLE_FEATURE_IPV6\nstruct in6_ifreq {/#if ENABLE_FEATURE_IPV6 \&\& !defined(__BIONIC__)\nstruct in6_ifreq {/}' networking/ifconfig.c
    { yes '' || true; } | make oldconfig HOSTCC=gcc >/dev/null 2>&1
    make -j"$JOBS" HOSTCC=gcc CC="$CC" AR="$AR" STRIP="$STRIP" NM="$NM" OBJCOPY="$OBJCOPY" OBJDUMP="$TC/bin/llvm-objdump" \
        CROSS_COMPILE="" EXTRA_CFLAGS="-fPIE -Wno-error -Wno-ignored-optimization-argument" \
        EXTRA_LDFLAGS="-pie" busybox >/dev/null
    install_bin busybox busybox
    make busybox.links HOSTCC=gcc >/dev/null 2>&1 && sed 's|.*/||' busybox.links | sort >"$ASSETS/share/busybox.applets"
}

b_jq() {
    local s; s=$(fetch jq); cd "$s"
    conf --disable-docs --disable-maintainer-mode --disable-valgrind --with-oniguruma=builtin \
        --disable-shared --enable-static --enable-all-static=no
    make -j"$JOBS" LDFLAGS="$LDFLAGS" >/dev/null
    install_bin jq jq
}

b_nano() {
    b_ncurses; b_zlib
    local s; s=$(fetch nano); cd "$s"
    NCURSESW_CFLAGS="-I$PREFIX/include" NCURSESW_LIBS="-lncursesw" \
    conf --disable-libmagic --enable-utf8 --sysconfdir="$APPFILES/usr/etc" \
        --datarootdir="$APPFILES/usr/share" LIBS="-lncursesw"
    make -j"$JOBS" >/dev/null
    install_bin src/nano nano
    mkdir -p "$ASSETS/share/nano" "$ASSETS/etc"
    cp syntax/*.nanorc "$ASSETS/share/nano/"
    printf '%s\n' "include \"$APPFILES/usr/share/nano/*.nanorc\"" 'set linenumbers' 'set mouse' >"$ASSETS/etc/nanorc"
}

b_bash() {
    b_ncurses
    local s; s=$(fetch bash); cd "$s"
    # bionic không có getpwent ổn định trước API 26; tắt NLS, dùng readline kèm theo, termcap từ ncurses tĩnh
    # chương trình phụ (mkbuiltins…) dựng bằng gcc của máy dựng: gcc 15 mặc định C23 (bool là từ khoá) -> ép C17
    CC_FOR_BUILD="${CC_FOR_BUILD:-gcc} -std=gnu17" \
    bash_cv_getcwd_malloc=yes bash_cv_func_sigsetjmp=present bash_cv_job_control_missing=present \
    bash_cv_sys_named_pipes=present bash_cv_unusable_rtsigs=no bash_cv_func_ctype_nonascii=yes \
    bash_cv_wcwidth_broken=no bash_cv_dev_fd=standard bash_cv_termcap_lib=libncursesw \
    conf --without-bash-malloc --enable-readline --with-installed-readline=no --disable-nls \
        --enable-job-control --with-curses
    # make -j của bash có race (mkbuiltins/pathnames.h) trên máy nhiều nhân: lỗi thì dựng lại tuần tự
    make -j"$JOBS" >/dev/null 2>&1 || make -j1 >/dev/null
    install_bin bash bash
}

b_curl() {
    b_zlib; b_mbedtls
    local s; s=$(fetch curl); cd "$s"
    # CA: dùng kho CA hệ thống Android (/system/etc/security/cacerts, dạng tên băm) qua --with-ca-path
    conf --disable-shared --enable-static --with-mbedtls="$PREFIX" --with-zlib="$PREFIX" \
        --without-libpsl --without-libidn2 --without-nghttp2 --without-brotli --without-zstd --without-libssh2 \
        --disable-ldap --disable-ldaps --disable-rtsp --disable-dict --disable-telnet --disable-tftp \
        --disable-pop3 --disable-imap --disable-smtp --disable-gopher --disable-mqtt --disable-manual --disable-docs \
        --with-ca-path=/system/etc/security/cacerts --without-ca-bundle --enable-ipv6 --disable-threaded-resolver \
        --prefix="$PREFIX"
    make -j"$JOBS" >/dev/null
    make -C lib install >/dev/null && make -C include install >/dev/null   # libcurl.a cho git
    install_bin src/curl curl
}

b_less() {
    b_ncurses
    local s; s=$(fetch less); cd "$s"
    conf --with-regex=posix LIBS="-lncursesw"
    make -j"$JOBS" >/dev/null
    install_bin less less
}

b_htop() {
    b_ncurses
    local s; s=$(fetch htop); cd "$s"
    ac_cv_header_execinfo_h=no conf --enable-unicode --disable-sensors --disable-capabilities --disable-hwloc \
        --disable-delayacct --disable-openvz --disable-vserver --disable-affinity \
        HTOP_NCURSESW_CONFIG_SCRIPT=/bin/false LIBS="-lncursesw"
    make -j"$JOBS" >/dev/null
    install_bin htop htop
}

b_vim() {
    b_ncurses
    local s; s=$(fetch vim); cd "$s"
    make -C src distclean >/dev/null 2>&1 || true
    local rt=$APPFILES/usr/share/vim
    # bản "normal" không GUI/X/kênh mạng; runtime tối thiểu đi qua assets
    vim_cv_toupper_broken=no vim_cv_terminfo=yes vim_cv_tgetent=zero vim_cv_getcwd_broken=no \
    vim_cv_stat_ignores_slash=yes vim_cv_memmove_handles_overlap=yes vim_cv_timer_create=yes \
    vim_cv_timer_create_works=yes vim_cv_bcopy_handles_overlap=yes vim_cv_memcpy_handles_overlap=yes \
    vim_cv_tty_group=world vim_cv_tty_mode=0620 vim_cv_uname_output=Linux vim_cv_uname_m_output=aarch64 \
    ac_cv_small_wchar_t=no ac_cv_sizeof_int=4 \
    ./configure --host=$HOST --build=x86_64-pc-linux-gnu --with-features=normal --disable-gui --without-x \
        --disable-netbeans --disable-channel --disable-xsmp --disable-gpm --disable-sysmouse --disable-nls \
        --disable-selinux --disable-libsodium --disable-canberra --disable-acl --with-tlib=ncursesw \
        --enable-multibyte --prefix="$APPFILES/usr" --with-vim-name=vim \
        --with-compiledby=rootguard-build >/dev/null
    make -C src -j"$JOBS" VIMRUNTIMEDIR="$rt" >/dev/null
    install_bin src/vim vim
    # runtime tối thiểu: defaults, filetype, cú pháp vài ngôn ngữ thường gặp
    local r=runtime d=$ASSETS/share/vim f
    rm -rf "$d"; mkdir -p "$d/syntax" "$d/autoload/dist" "$d/colors" "$d/ftplugin" "$d/indent" "$d/plugin"
    cp $r/defaults.vim $r/filetype.vim $r/ftoff.vim $r/ftplugin.vim $r/ftplugof.vim $r/indent.vim $r/indoff.vim \
        $r/scripts.vim $r/menu.vim $r/synmenu.vim $r/makemenu.vim "$d/" 2>/dev/null || true
    cp $r/autoload/dist/*.vim "$d/autoload/dist/"
    cp $r/colors/default.vim "$d/colors/" 2>/dev/null || true
    for f in syntax synload syncolor nosyntax manual sh bash c cpp vim json jsonc python diff conf make markdown yaml \
             html javascript css xml dosini gitcommit gitconfig gitrebase help kconfig sed awk desc; do
        [ -f "$r/syntax/$f.vim" ] && cp "$r/syntax/$f.vim" "$d/syntax/"
    done
    cp -r $r/syntax/shared "$d/syntax/" 2>/dev/null || true
    for f in sh vim c python json markdown; do
        [ -f "$r/ftplugin/$f.vim" ] && cp "$r/ftplugin/$f.vim" "$d/ftplugin/"
        [ -f "$r/indent/$f.vim" ] && cp "$r/indent/$f.vim" "$d/indent/"
    done
    cp $r/plugin/matchparen.vim "$d/plugin/" 2>/dev/null || true
}

b_git() {
    b_zlib; [ -f "$PREFIX/lib/libcurl.a" ] || b_curl
    local s; s=$(fetch git); cd "$s"
    # bionic không có pthread_setcancelstate (git chỉ dùng để tạm tắt huỷ luồng) -> hàm rỗng; sh ở /system/bin
    cat >"$WORK/bionic-compat.h" <<'EOF'
#include <pthread.h>
#ifndef PTHREAD_CANCEL_DISABLE
#define PTHREAD_CANCEL_ENABLE 0
#define PTHREAD_CANCEL_DISABLE 1
static inline int pthread_setcancelstate(int s, int *o) { (void)s; if (o) *o = PTHREAD_CANCEL_ENABLE; return 0; }
#endif
/* Android không có /bin/sh; Makefile vẫn dùng /bin/sh của máy dựng */
#undef SHELL_PATH
#define SHELL_PATH "/system/bin/sh"
EOF
    # git không perl/python/tcl/gettext. https qua git-remote-https (libcurl+mbedtls tĩnh).
    # Lệnh con gọi bằng tên git-<lệnh> trong GIT_EXEC_PATH: app tạo symlink git, git-remote-https… ở đó.
    cat >config.mak <<EOF
uname_S=Linux
uname_M=aarch64
CC=$CC
AR=$AR
CFLAGS=$CFLAGS -include $WORK/bionic-compat.h
LDFLAGS=$LDFLAGS
CPPFLAGS=$CPPFLAGS
prefix=$APPFILES/usr
NO_GETTEXT=YesPlease
NO_PERL=YesPlease
NO_PYTHON=YesPlease
NO_TCLTK=YesPlease
NO_EXPAT=YesPlease
CURL_CFLAGS=-I$PREFIX/include
CURL_LDFLAGS=-lcurl -lmbedtls -lmbedx509 -lmbedcrypto -lz
NO_OPENSSL=YesPlease
NO_ICONV=YesPlease
NO_REGEX=NeedsStartEnd
NO_INSTALL_HARDLINKS=YesPlease
NO_NSEC=
HAVE_DEV_TTY=YesPlease
NEEDS_LIBICONV=
NEEDS_LIBRT=
HAVE_CLOCK_GETTIME=YesPlease
FREAD_READS_DIRECTORIES=UnfortunatelyYes
SNPRINTF_RETURNS_BOGUS=
NO_PTHREADS=
NO_SYS_POLL_H=
NO_UNIX_SOCKETS=
NO_MMAP=
DEFAULT_PAGER=less
DEFAULT_EDITOR=nano
PTHREAD_LIBS=
HAVE_SYNC_FILE_RANGE=
EOF
    make -j"$JOBS" git git-remote-http >/dev/null
    install_bin git git
    install_bin git-remote-http git-remote-http
}

# ---------- chạy ----------
# pkgs.sh nạp tệp này để dùng chung hàm (fetch, conf, b_ncurses…) mà không dựng bộ công cụ
[ -n "${RG_BUILD_LIB:-}" ] && return 0
TOOLS=${*:-$DEFAULT_TOOLS}
fail=""
for t in $TOOLS; do
    log "Dựng $t $(ver "$t")"
    set +e; ( set -e; "b_$t" ) >"$WORK/$t.log" 2>&1; rc=$?; set -e
    if [ $rc -ne 0 ]; then
        fail="$fail $t"; echo "!! $t lỗi, xem $WORK/$t.log (20 dòng cuối):" >&2; tail -20 "$WORK/$t.log" >&2
    fi
    grep -a '^.\[1;32m==>' "$WORK/$t.log" | sed 's/^/   /' || true
done
terminfo_assets >"$WORK/terminfo.log" 2>&1 || { echo "!! terminfo lỗi: $WORK/terminfo.log" >&2; fail="$fail terminfo"; }
# danh sách + phiên bản để app/CI đọc
( cd "$JNI" && for f in lib*.so; do [ -f "$f" ] && echo "$f $(stat -c %s "$f")"; done ) >"$OUT/manifest.txt" || true
awk '!/^#/ && NF>=2 {print $1, $2}' "$HERE/versions.txt" >"$OUT/assets/usr/share/rgtools-versions.txt"
# danh sách tệp assets để app giải nén (AssetManager.list chậm và bỏ qua tên bắt đầu bằng . hoặc _)
( cd "$OUT/assets" && find usr -type f | sort >rgtools.list )
bad=$(grep -E '(^|/)[._]' "$OUT/assets/rgtools.list" || true)
[ -z "$bad" ] || { echo "LỖI: aapt sẽ bỏ qua các tệp: $bad" >&2; exit 1; }
log "Xong. Đầu ra: $OUT"; cat "$OUT/manifest.txt"
[ -z "$fail" ] || { echo "Chưa dựng được:$fail" >&2; exit 1; }
