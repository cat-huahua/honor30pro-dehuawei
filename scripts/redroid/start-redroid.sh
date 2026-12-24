#!/system/bin/sh
# Launch Android 15 (redroid 64only arm64) in private namespaces on the phone.
# Huawei/HarmonyOS kernel + drivers only; no VM/KVM, native arm64 userspace.
set -x
ROOT=/data/local/tmp/redroid/root
DATA=/data/local/tmp/redroid/data
LOG=/data/local/tmp/redroid/boot.log
exec >"$LOG" 2>&1

mount --bind "$ROOT" "$ROOT" || exit 1
touch "$ROOT/redroid.marker" 2>/dev/null || true
mount -t tmpfs tmpfs "$ROOT/dev" || exit 1
mount -t proc proc "$ROOT/proc" || exit 1
# host kernel cmdline belongs to HarmonyOS; give guest a clean Android bootconfig
cat > /data/local/tmp/redroid/cmdline <<'CMDLINE'
qemu=1 androidboot.hardware=redroid androidboot.selinux=permissive androidboot.use_memfd=1 androidboot.redroid_gpu_mode=guest androidboot.redroid_width=720 androidboot.redroid_height=1280 androidboot.redroid_dpi=320 androidboot.redroid_fps=15 androidboot.use_redroid_stream=1 androidboot.use_redroid_vnc=1
CMDLINE
mount --bind /data/local/tmp/redroid/cmdline "$ROOT/proc/cmdline" || true
# hide HarmonyOS device-tree so ro.hardware is not pre-set to kirin990
if [ -e "$ROOT/proc/device-tree" ]; then mount -t tmpfs tmpfs "$ROOT/proc/device-tree" || true; fi
printf 'androidboot.hardware = "redroid"\nandroidboot.selinux = "permissive"\n' > /data/local/tmp/redroid/bootconfig
[ -e "$ROOT/proc/bootconfig" ] && mount --bind /data/local/tmp/redroid/bootconfig "$ROOT/proc/bootconfig" || true
mkdir -p "$ROOT/.oldroot"
mount -t sysfs sysfs "$ROOT/sys" || exit 1
# Never expose host selinuxfs to guest init (would load another policy into the phone kernel)
mkdir -p "$ROOT/sys/fs/selinux" 2>/dev/null
mount -t tmpfs tmpfs "$ROOT/sys/fs/selinux" || true
mkdir -p "$ROOT/sys/kernel/debug" "$ROOT/sys/kernel/tracing" 2>/dev/null
mount -t tmpfs tmpfs "$ROOT/sys/kernel/debug" 2>/dev/null || true
mount -t tmpfs tmpfs "$ROOT/sys/kernel/tracing" 2>/dev/null || true
mount -t tmpfs tmpfs "$ROOT/sys/kernel/security" 2>/dev/null || true

mkdir -p "$ROOT/dev/pts" "$ROOT/dev/shm" "$ROOT/dev/socket" "$ROOT/dev/input" \
         "$ROOT/dev/binderfs" "$ROOT/dev/dma_heap" "$ROOT/dev/net" "$ROOT/dev/block" "$ROOT/ipc"
mount -t devpts devpts "$ROOT/dev/pts" || true
mount -t tmpfs tmpfs "$ROOT/dev/shm" || true
mount -t binder binder "$ROOT/dev/binderfs" || exit 1
chmod 666 "$ROOT/dev/binderfs/binder" "$ROOT/dev/binderfs/hwbinder" "$ROOT/dev/binderfs/vndbinder" 2>/dev/null || true
ln -sf binderfs/binder "$ROOT/dev/binder"
ln -sf binderfs/hwbinder "$ROOT/dev/hwbinder"
ln -sf binderfs/vndbinder "$ROOT/dev/vndbinder"

mk() { [ -e "$1" ] || mknod "$1" "$2" "$3" "$4" 2>/dev/null; chmod "$5" "$1" 2>/dev/null; }
mk "$ROOT/dev/null"     c 1 3   666
mk "$ROOT/dev/zero"     c 1 5   666
mk "$ROOT/dev/full"     c 1 7   666
mk "$ROOT/dev/random"   c 1 8   666
mk "$ROOT/dev/urandom"  c 1 9   666
mk "$ROOT/dev/tty"      c 5 0   666
mk "$ROOT/dev/ptmx"     c 5 2   666
mk "$ROOT/dev/console"  c 5 1   600
mk "$ROOT/dev/kmsg"     c 1 11  666
mk "$ROOT/dev/ashmem"   c 10 116 666
mk "$ROOT/dev/ion"      c 10 126 666
mk "$ROOT/dev/fuse"     c 10 229 666
mk "$ROOT/dev/uinput"   c 10 223 660
mk "$ROOT/dev/net/tun"  c 10 200 666
mk "$ROOT/dev/loop-control" c 10 237 660
mk "$ROOT/dev/block/loop-control" c 10 237 660
i=0; while [ $i -lt 64 ]; do mk "$ROOT/dev/block/loop$i" b 7 $((i*8)) 660; i=$((i+1)); done
mk "$ROOT/dev/device-mapper" c 10 236 666
i=0; while [ $i -lt 96 ]; do mk "$ROOT/dev/block/dm-$i" b 253 $i 660; i=$((i+1)); done
# libdmabufheap placeholder (no kernel dma_heap on this phone); only used if LD_PRELOAD shim exists
mk "$ROOT/dev/dma_heap/system" c 1 3 444

# /data is a private directory, not the host /data
mount --bind "$DATA" "$ROOT/data" || exit 1
mount -t tmpfs tmpfs "$ROOT/dev/input" 2>/dev/null || true

# keep guest from touching host block/mounts via host files
# capture init kmsg logs only; keep /dev/console as a real char device (a regular file makes init's console shell exit-loop)
: > /data/local/tmp/redroid/init-kmsg.log
rm -f "$ROOT/dev/kmsg"
touch "$ROOT/dev/kmsg"
mount --bind /data/local/tmp/redroid/init-kmsg.log "$ROOT/dev/kmsg" || true
exec "$ROOT/redroid_pivot"
