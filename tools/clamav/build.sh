#!/bin/bash
# Dựng clamscan (ClamAV, GPLv2) tĩnh cho Android aarch64 bằng NDK. KHÔNG kèm kho mẫu (máy tự tải từ máy chủ ClamAV).
# Không bật UnRAR (giấy phép không tự do). Dùng: NDK=/đường/ndk tools/clamav/build.sh  -> tools/clamav/out/
set -euo pipefail
API=30; J=$(nproc)
H=$(cd "$(dirname "$0")" && pwd); W=$H/work; P=$W/prefix; OUT=$H/out
NDK=${NDK:-${ANDROID_NDK_HOME:-/opt/android/ndk/26.3.11579264}}
TC=$NDK/toolchains/llvm/prebuilt/linux-x86_64; export PATH=$TC/bin:$PATH
CC=aarch64-linux-android$API-clang; CXX=aarch64-linux-android$API-clang++
CAV_V=${CAV_V:-1.4.3}; OSSL_V=3.0.15; BZ_V=1.0.8; XML_V=2.13.5; PCRE_V=10.44; JC_V=0.18; CURL_V=8.11.1
mkdir -p "$W" "$P" "$OUT"; cd "$W"
TCF="-DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-$API \
 -DCMAKE_INSTALL_PREFIX=$P -DCMAKE_PREFIX_PATH=$P -DCMAKE_FIND_ROOT_PATH=$P -DBUILD_SHARED_LIBS=OFF -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_POLICY_VERSION_MINIMUM=3.5 -G Ninja"
get() { [ -d "$2" ] || { curl -fsSL "$1" -o t.tgz; mkdir "$2"; tar xf t.tgz -C "$2" --strip-components=1; rm t.tgz; }; }

[ -f $P/lib/libssl.a ] || { get https://github.com/openssl/openssl/releases/download/openssl-$OSSL_V/openssl-$OSSL_V.tar.gz ossl
  ( cd ossl && ANDROID_NDK_ROOT=$NDK ./Configure android-arm64 no-shared no-tests -D__ANDROID_API__=$API --prefix=$P --libdir=lib >/dev/null \
    && make -j$J >/dev/null && make install_sw >/dev/null ); }
[ -f $P/lib/libbz2.a ] || { get https://sourceware.org/pub/bzip2/bzip2-$BZ_V.tar.gz bz
  ( cd bz && make -j$J libbz2.a CC=$CC AR=llvm-ar RANLIB=llvm-ranlib CFLAGS="-O2 -fPIC -D_FILE_OFFSET_BITS=64" >/dev/null \
    && cp libbz2.a $P/lib/ && cp bzlib.h $P/include/ ); }
[ -f $P/lib/libxml2.a ] || { get https://download.gnome.org/sources/libxml2/${XML_V%.*}/libxml2-$XML_V.tar.xz xml
  cmake -S xml -B xml/b $TCF -DLIBXML2_WITH_PYTHON=OFF -DLIBXML2_WITH_LZMA=OFF -DLIBXML2_WITH_ZLIB=OFF -DLIBXML2_WITH_ICONV=OFF \
    -DLIBXML2_WITH_TESTS=OFF -DLIBXML2_WITH_PROGRAMS=OFF -DLIBXML2_WITH_HTTP=OFF >/dev/null && cmake --build xml/b >/dev/null && cmake --install xml/b >/dev/null; }
[ -f $P/lib/libpcre2-8.a ] || { get https://github.com/PCRE2Project/pcre2/releases/download/pcre2-$PCRE_V/pcre2-$PCRE_V.tar.gz pcre
  cmake -S pcre -B pcre/b $TCF -DPCRE2_BUILD_PCRE2GREP=OFF -DPCRE2_BUILD_TESTS=OFF >/dev/null && cmake --build pcre/b >/dev/null && cmake --install pcre/b >/dev/null; }
[ -f $P/lib/libjson-c.a ] || { get https://s3.amazonaws.com/json-c_releases/releases/json-c-$JC_V.tar.gz jc
  cmake -S jc -B jc/b $TCF -DBUILD_TESTING=OFF -DBUILD_APPS=OFF -DDISABLE_EXTRA_LIBS=ON -DBUILD_STATIC_LIBS=ON >/dev/null && cmake --build jc/b >/dev/null && cmake --install jc/b >/dev/null; }
[ -f $P/lib/libcurl.a ] || { get https://curl.se/download/curl-$CURL_V.tar.xz curl
  cmake -S curl -B curl/b $TCF -DCURL_USE_OPENSSL=ON -DOPENSSL_ROOT_DIR=$P -DCURL_DISABLE_LDAP=ON -DUSE_LIBIDN2=OFF -DCURL_USE_LIBPSL=OFF \
    -DCURL_USE_LIBSSH2=OFF -DCURL_ZSTD=OFF -DCURL_BROTLI=OFF -DUSE_NGHTTP2=OFF -DBUILD_CURL_EXE=OFF -DBUILD_TESTING=OFF -DENABLE_MANUAL=OFF -DBUILD_LIBCURL_DOCS=OFF >/dev/null \
    && cmake --build curl/b >/dev/null && cmake --install curl/b >/dev/null; }

for f in lib/libssl.a lib/libbz2.a lib/libxml2.a lib/libpcre2-8.a lib/libjson-c.a include/json-c/json.h lib/libcurl.a; do
  [ -f "$P/$f" ] || { echo "THIẾU $f (phụ thuộc dựng lỗi)"; exit 1; }; done
[ -d cav ] || git clone -q --depth 1 -b clamav-$CAV_V https://github.com/Cisco-Talos/clamav.git cav
# Android không có ncurses: bỏ clamdtop (chỉ cần clamscan)
sed -i -e 's/^\( *\)find_package(CURSES REQUIRED)/\1# (rootguard) bỏ curses/' -e 's/^\( *\)add_subdirectory( clamdtop )/\1# (rootguard) bỏ clamdtop/' cav/CMakeLists.txt
# Rust báo cần -lgcc_s -lutil -lrt -lpthread (kiểu glibc); trên Android chúng nằm sẵn trong libc -> thư viện rỗng thay thế
mkdir -p "$W/stub"; for l in gcc_s util rt pthread; do [ -f "$W/stub/lib$l.a" ] || llvm-ar rcs "$W/stub/lib$l.a"; done
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=$TC/bin/$CC
cmake -S cav -B cav/b $TCF -DRUST_COMPILER_TARGET=aarch64-linux-android -DENABLE_SHARED_LIB=OFF -DENABLE_STATIC_LIB=ON \
  -DENABLE_TESTS=OFF -DENABLE_MILTER=OFF -DENABLE_CLAMONACC=OFF -DENABLE_UNRAR=OFF -DENABLE_SYSTEMD=OFF -DENABLE_MAN_PAGES=OFF \
  -DENABLE_JSON_SHARED=OFF -DCMAKE_C_FLAGS=-I$W/cav/libclamunrar_iface -DCMAKE_EXE_LINKER_FLAGS=-L$W/stub -Dtest_run_result=0 -Dtest_run_result__TRYRUN_OUTPUT= -DBYTECODE_RUNTIME=interpreter -DOPENSSL_ROOT_DIR=$P -DOPENSSL_USE_STATIC_LIBS=ON \
  -DZLIB_LIBRARY=$TC/sysroot/usr/lib/aarch64-linux-android/libz.a -DZLIB_INCLUDE_DIR=$TC/sysroot/usr/include \
  -DBZIP2_LIBRARY=$P/lib/libbz2.a -DBZIP2_LIBRARY_RELEASE=$P/lib/libbz2.a -DBZIP2_INCLUDE_DIR=$P/include \
  -DLIBXML2_LIBRARY=$P/lib/libxml2.a -DLIBXML2_INCLUDE_DIR=$P/include/libxml2 \
  -DPCRE2_LIBRARY=$P/lib/libpcre2-8.a -DPCRE2_INCLUDE_DIR=$P/include \
  -DJSONC_LIBRARY=$P/lib/libjson-c.a -DJSONC_INCLUDE_DIR=$P/include/json-c \
  -DCURL_LIBRARY=$P/lib/libcurl.a -DCURL_INCLUDE_DIR=$P/include -DDATABASE_DIRECTORY=/data/adb/root_guard/clamav/db
cmake --build cav/b --target clamscan
f=$(find cav/b -name clamscan -type f | head -n 1); cp "$f" "$OUT/clamscan-aarch64"; llvm-strip "$OUT/clamscan-aarch64"
cp cav/COPYING.txt "$OUT/COPYING-clamav.txt"
printf 'ClamAV %s (GPLv2, https://github.com/Cisco-Talos/clamav) dựng tĩnh, không UnRAR.\nOpenSSL %s (Apache-2.0), bzip2 %s, libxml2 %s (MIT), PCRE2 %s (BSD), json-c %s (MIT), curl %s (curl).\nKho mẫu KHÔNG kèm: máy tự tải từ database.clamav.net.\n' \
  "$CAV_V" "$OSSL_V" "$BZ_V" "$XML_V" "$PCRE_V" "$JC_V" "$CURL_V" > "$OUT/LICENSES-clamav.txt"
( cd "$OUT" && sha256sum clamscan-aarch64 COPYING-clamav.txt LICENSES-clamav.txt > SHA256SUMS-clamav.txt )
ls -la "$OUT"; file "$OUT/clamscan-aarch64" 2>/dev/null || true
