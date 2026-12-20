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
    "$READELF" -h "$d/$n" | grep -q 'AArch64' || { echo "LỖI: $n không phải aarch64" >&2; exit 1; }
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
