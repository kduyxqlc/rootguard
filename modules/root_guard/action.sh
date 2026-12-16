#!/system/bin/sh
MODDIR=${0%/*}
sh "$MODDIR/bin/rg" check
echo
sh "$MODDIR/bin/rg" status
