#!/system/bin/sh
MODDIR=${0%/*}
. "$MODDIR/common.sh"
whiteout_rules del >/dev/null 2>&1
