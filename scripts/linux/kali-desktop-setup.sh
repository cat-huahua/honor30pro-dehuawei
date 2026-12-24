#!/usr/bin/env bash
# 在 Kali chroot 里以 root 运行（Termux: nethunter -r 然后 bash kali-desktop-setup.sh）
# 安装: XFCE 桌面 + fcitx5 中文拼音输入 + 中文字体 + VNC + ClamAV + sysmon（CPU/GPU/温度监控）
# 注意先在 Termux 里看 df -h：Kali 分区建议至少留 4 GB 空闲。
set -euo pipefail

echo "== 1/5 apt 更新与安装（可能 10-20 分钟）=="
apt-get update
DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
  xfce4 xfce4-terminal xfce4-goodies dbus-x11 x11-xserver-utils \
  fcitx5 fcitx5-chinese-addons fcitx5-frontend-gtk3 fcitx5-frontend-gtk2 \
  fonts-noto-cjk fonts-wqy-microhei \
  tigervnc-standalone-server \
  htop procps psmisc curl ca-certificates \
  clamav \
  xdg-utils xterm

echo "== 2/5 中文 locale =="
sed -i 's/^# *zh_CN.UTF-8 UTF-8/zh_CN.UTF-8 UTF-8/' /etc/locale.gen 2>/dev/null || true
grep -q '^zh_CN.UTF-8' /etc/locale.gen 2>/dev/null || echo 'zh_CN.UTF-8 UTF-8' >> /etc/locale.gen
locale-gen || true

echo "== 3/5 fcitx5 中文拼音配置 =="
mkdir -p /root/.config/fcitx5
cat > /root/.config/fcitx5/profile <<'EOF'
[Groups/0]
Name=Default
Default Layout=us
DefaultIM=pinyin

[Groups/0/Items/0]
Name=keyboard-us
Layout=

[Groups/0/Items/1]
Name=pinyin
Layout=
EOF
cat > /root/.xprofile <<'EOF'
export LANG=zh_CN.UTF-8
export LC_ALL=zh_CN.UTF-8
export GTK_IM_MODULE=fcitx
export QT_IM_MODULE=fcitx
export XMODIFIERS=@im=fcitx
export SDL_IM_MODULE=fcitx
fcitx5 -d --replace >/dev/null 2>&1 &
EOF
# 非 root 用户（如果以后建）也复制一份
if [ -d /home/kali ]; then cp -f /root/.xprofile /home/kali/.xprofile; chown kali:kali /home/kali/.xprofile; fi

echo "== 4/5 sysmon（CPU/GPU/内存/温度/电池）=="
cat > /usr/local/bin/sysmon <<'MON'
#!/usr/bin/env bash
# sysmon [次数] [间隔秒]   —— 实时查看 CPU 各核、GPU、内存、温度、电池
N="${1:-0}"; INT="${2:-1}"
gpu() {
  for d in /sys/class/devfreq/*; do
    [ -d "$d" ] || continue
    name=$(basename "$d")
    case "$name" in *gpu*|*mali*|*kgsl*) ;; *) continue;; esac
    f=$(cat "$d/cur_freq" 2>/dev/null); l=$(cat "$d/load" 2>/dev/null); g=$(cat "$d/governor" 2>/dev/null)
    echo "GPU($name): ${f:-?} Hz load=${l:-?} gov=${g:-?}"
  done
  [ -r /sys/kernel/debug/mali0/utilization ] && echo "Mali util: $(cat /sys/kernel/debug/mali0/utilization 2>/dev/null)"
  [ -r /sys/kernel/debug/mali/utilisation ] && echo "Mali: $(cat /sys/kernel/debug/mali/utilisation 2>/dev/null)"
}
show() {
  local ptot pia paid pt p ct ci i pct
  # 两次采样求各核与总的 CPU 占用
  ptot=($(awk '/^cpu[0-9]+ /{print $2+$3+$4+$5+$6+$7+$8}' /proc/stat))
  pia=($(awk '/^cpu[0-9]+ /{print $5+$6}' /proc/stat))
  pa=$(awk '/^cpu /{print $2+$3+$4+$5+$6+$7+$8}' /proc/stat)
  paid=$(awk '/^cpu /{print $5+$6}' /proc/stat)
  sleep "$INT"
  ct=($(awk '/^cpu[0-9]+ /{print $2+$3+$4+$5+$6+$7+$8}' /proc/stat))
  ci=($(awk '/^cpu[0-9]+ /{print $5+$6}' /proc/stat))
  pt=$(awk '/^cpu /{print $2+$3+$4+$5+$6+$7+$8}' /proc/stat)
  pid=$(awk '/^cpu /{print $5+$6}' /proc/stat)
  if [ $((pt-pa)) -gt 0 ]; then printf "CPU total: %3d%%\n" $(( 100*(pt-pa-pid+paid)/(pt-pa) )); fi
  local line=""
  for ((i=0;i<${#ct[@]};i++)); do
    local d=$((ct[i]-ptot[i])); local di=$((ci[i]-pia[i]))
    if [ "$d" -gt 0 ]; then pct=$((100*(d-di)/d)); else pct=0; fi
    line+="c$i:${pct}% "
  done
  echo "cores: $line"
  echo "--- mem ---"; grep -E 'MemTotal|MemFree|MemAvailable|SwapTotal|SwapFree' /proc/meminfo
  echo "--- thermal ---"
  for z in /sys/class/thermal/thermal_zone*; do
    [ -r "$z/temp" ] || continue
    t=$(cat "$z/temp" 2>/dev/null); ty=$(cat "$z/type" 2>/dev/null)
    case "$t" in ''|*[!0-9-]*) ;; *) [ "$t" -gt 1000 ] && t=$((t/1000)); echo "$ty: ${t}C";; esac
  done | sort -t: -k2 -nr | head -6
  echo "--- battery ---"
  for b in /sys/class/power_supply/battery /sys/class/power_supply/BAT*; do
    [ -r "$b/capacity" ] && echo "电量 $(cat "$b/capacity")% 电流 $(cat "$b/current_now" 2>/dev/null) 温度 $(cat "$b/temp" 2>/dev/null)"
  done
  gpu
  echo "load: $(cut -d' ' -f1-3 /proc/loadavg)  uptime: $(uptime | sed 's/.*up //')"
}
if [ "$N" = 0 ]; then while true; do date; show; clear; done
else for ((i=0;i<N;i++)); do date; show; [ $((i+1)) -lt $N ] && clear; done; fi
MON
chmod +x /usr/local/bin/sysmon

echo "== 5/5 ClamAV 病毒库（约 300MB，慢可跳过）=="
if [ "${SKIP_FRESHCLAM:-0}" != "1" ]; then timeout 240 freshclam || true; fi

echo "完成。回到 Termux 运行 start-kali-desktop.sh 即可看到 XFCE 桌面；"
echo "Kali 内输入法：Ctrl+空格 切换拼音；GPU/CPU 监控：sysmon 5 1"
