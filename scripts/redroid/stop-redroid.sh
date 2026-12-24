#!/system/bin/sh
# Kill switch: kill container PID-namespace init; kernel reaps all descendants.
P=$(cat /data/local/tmp/redroid/container.pid 2>/dev/null)
# Verify PID still belongs to our container before killing (PID may have been reused after watchdog exit).
if [ -n "$P" ] && [ -e "/proc/$P" ] && [ -e "/proc/$P/root/redroid.marker" ]; then
  echo "killing container pid $P"
  kill -9 "$P" 2>/dev/null
  sleep 1
  kill -9 "$P" 2>/dev/null
else
  echo "container pid ${P:-<none>} not running (or stale pidfile); skipping pid kill"
fi
# kill any leftover unshare/redroid pivot helpers started from our rootfs
for p in $(ls /proc 2>/dev/null | grep -E '^[0-9]+$'); do
  exe=$(readlink /proc/$p/exe 2>/dev/null)
  cmd=$(tr '\0' ' ' < /proc/$p/cmdline 2>/dev/null)
  case "$exe $cmd" in
    *redroid_pivot*|*start-redroid.sh*|*redroid_ns*)
      [ "$p" = "$$" ] || kill -9 "$p" 2>/dev/null ;;
  esac
done
rm -f /data/local/tmp/redroid/container.pid
if [ -d /dev/memcg/redroid ]; then
  # move any stragglers out and clear
  for p in $(cat /dev/memcg/redroid/cgroup.procs 2>/dev/null); do kill -9 "$p" 2>/dev/null; done
fi
echo stopped
