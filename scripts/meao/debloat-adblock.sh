#!/usr/bin/env bash
# Meao 配套：系统级去广告 + 停用华为预装垃圾（可逆：pm enable <pkg> 即可恢复）
# 用法: scripts/meao/debloat-adblock.sh
# 1) Private DNS 指向 AdGuard DNS（全系统 DNS 层拦截广告/追踪域名，Wi-Fi/移动网络都生效）
# 2) 关掉华为广告/推荐类设置项
# 3) 停用华为视频/阅读/应用市场/浏览器/钱包/健康/推荐等预装应用
# 4) 卸载旧桌面与 AVNC（用户态卸载，保留系统分区）
set -u
ADB="${ADB:-adb -d}"
sh_() { $ADB shell "$@" 2>/dev/null | tr -d '\r'; }

echo "[1] 系统级广告拦截：Private DNS = dns.adguard-dns.com"
sh_ 'settings put global private_dns_mode hostname; settings put global private_dns_specifier dns.adguard-dns.com'
echo "    private_dns_mode=$(sh_ 'settings get global private_dns_mode') / specifier=$(sh_ 'settings get global private_dns_specifier')"

echo "[2] 关闭华为广告/推荐设置项"
for kv in "location_huawei_ads 0" "harmony_launcher_recommend 0" "load_online_resource 0" \
          "network_recommendations_enabled 0" "wifipro_recommending_access_points 0" \
          "show_hwid_recommend false" "fusion_assistant_location_recommendation_on false" \
          "fusion_assistant_personalized_recommendation_on false" "hw_system_update_auto_download 0"; do
  k="${kv% *}"; v="${kv#* }"
  sh_ "settings put global $k $v" >/dev/null 2>&1
done

echo "[3] 停用华为预装垃圾/广告应用（可逆）"
BLOAT=(
  com.huawei.appmarket com.huawei.browser com.huawei.browser.fa
  com.huawei.himovie com.huawei.himovie.local com.huawei.himovie.partner1 com.huawei.himovie.partner2 com.huawei.hmos.himovie.fa
  com.huawei.hwread.dz com.huawei.hwireader com.huawei.magazine
  com.huawei.tips com.huawei.gamebox com.huawei.gameassistant com.huawei.allianceapp
  com.huawei.vassistant com.huawei.intelligent com.huawei.lives com.huawei.nemo
  com.huawei.music com.huawei.music.local
  com.huawei.wallet com.huawei.wallet.facard com.huawei.wallet.sdk.walletsdk
  com.huawei.health com.huawei.ohos.health com.huawei.smarthome com.huawei.ohos.smarthome
  com.huawei.recsys com.huawei.phoneservice
  com.huawei.hicloud com.huawei.assetsync com.huawei.assetsyncservice
  com.huawei.hms.dupdateengine com.huawei.android.hwouc com.huawei.android.hwupgradeguide
  com.huawei.contacts.sync com.huawei.hmsapp.litegames.hmservice com.huawei.onekeylock.hmservice
  com.huawei.localBackup com.huawei.privatespace com.huawei.trustspace
  com.huawei.ohos.healthservice com.huawei.hifolder
)
INSTALLED="$(sh_ 'pm list packages' | sed 's/^package://')"
for p in "${BLOAT[@]}"; do
  if echo "$INSTALLED" | grep -qx "$p"; then
    if sh_ "pm disable-user --user 0 $p" | grep -qi "disabled"; then echo "  [disabled] $p"; fi
  fi
done

echo "[4] 卸载旧桌面 / AVNC（用户态）"
for p in app.lawnchair app.olauncher com.gaurav.avnc; do
  if echo "$INSTALLED" | grep -qx "$p"; then
    if sh_ "pm uninstall --user 0 $p" | grep -qi "Success"; then echo "  [uninstalled] $p"; fi
  fi
done
echo "完成。恢复某个包：adb shell pm enable --user 0 <pkg>；关闭广告拦截：adb shell settings put global private_dns_mode opportunistic"
