#!/system/bin/sh
# Prepare resource-limited environment then run redroid under a 900s watchdog.
mkdir -p /dev/memcg 2>/dev/null
mkdir -p /dev/memcg/redroid 2>/dev/null
if [ -d /dev/memcg/redroid ]; then
  echo 1610612736 > /dev/memcg/redroid/memory.limit_in_bytes 2>/dev/null
  echo 1610612736 > /dev/memcg/redroid/memory.memsw.limit_in_bytes 2>/dev/null
  echo 0 > /dev/memcg/redroid/memory.swappiness 2>/dev/null
fi
rm -f /data/local/tmp/redroid/container.pid
exec /data/local/tmp/redroid/redroid_ns
