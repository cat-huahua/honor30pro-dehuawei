#!/usr/bin/env bash
# 用户态去华为（可逆）。默认只列出计划，不执行。
#   ./dehuawei.sh --list              显示清单
#   ./dehuawei.sh --dry-run           只打印将执行的命令
#   ./dehuawei.sh --apply tier1       pm uninstall --user 0  (<pkg> 可装回)
#   ./dehuawei.sh --freeze tier2      pm disable-user --user 0 (<pkg> 可解冻)
#   ./dehuawei.sh --revert-uninstall tier1
#   ./dehuawei.sh --revert-freeze tier2
set -euo pipefail
ADB="${ADB:-adb}"

# 第一层：用户可见的华为内容/广告/云/服务（安全移除）
TIER1=(
  com.huawei.appmarket com.huawei.browser com.huawei.browser.fa
  com.huawei.vassistant com.huawei.search com.huawei.searchservice
  com.huawei.intelligent com.huawei.magazine com.huawei.suggestion
  com.huawei.ohos.suggestion com.huawei.ohos.suggestion.hm.overlay com.huawei.ohos.suggestion.overlay
  com.huawei.recsys com.huawei.hms.dupdateengine
  com.huawei.himovie com.huawei.himovie.local com.huawei.himovie.partner1 com.huawei.himovie.partner2
  com.huawei.hmos.himovie.fa com.tencent.qqlivehuawei
  com.huawei.music com.huawei.music.local com.huawei.hwread.dz
  com.huawei.gamebox com.huawei.gameassistant com.huawei.game.kitserver com.petal.litegames
  com.huawei.health com.huawei.ohos.health
  com.huawei.wallet com.huawei.wallet.facard com.huawei.wallet.sdk.walletsdk com.huawei.hwpanpayservice
  com.huawei.hicloud com.huawei.assetsync com.huawei.assetsyncservice
  com.huawei.android.findmyphone com.huawei.remotepassword
  com.huawei.contacts.sync com.huawei.contactscamcard com.huawei.numberidentity
  com.huawei.phoneservice com.huawei.phoneservice.overlay com.huawei.tips com.huawei.fastapp
  com.huawei.mirror com.huawei.thememanager com.huawei.android.thememanager
  com.huawei.livewallpaper.paradise com.huawei.commonwallpaper com.huawei.skytone com.huawei.lives
  com.huawei.hicar com.huawei.smarthome com.huawei.ohos.smarthome com.huawei.easygo
  com.huawei.nearby com.huawei.onehopsvcclient com.huawei.onehopsvchost com.huawei.synergy com.huawei.dmsdp
  com.huawei.android.airsharing com.huawei.airlink com.huawei.android.instantshare com.huawei.instantshare
  com.huawei.hilink.framework com.huawei.ar.measure com.huawei.arengine.service com.huawei.vrservice
  com.huawei.languagedownloader com.huawei.hff com.huawei.pcassistant com.huawei.hwpreview com.huawei.printservice
  com.huawei.android.FloatTasks com.huawei.desktop.systemui com.huawei.desktop.explorer
  com.huawei.HwMultiScreenShot com.huawei.iconnect com.huawei.iconnect.ui com.huawei.mediacontroller
  com.huawei.hwddmp com.huawei.hwdockbar com.huawei.hms5gkit.agentservice com.huawei.wifiprobqeservice
  com.huawei.hwdiagnosis com.huawei.hwdetectrepair com.huawei.hiview com.huawei.hiviewtunnel
  com.huawei.mmitest com.huawei.android.chr com.huawei.def com.huawei.android.UEInfoCheck
  com.huawei.android.AutoRegSms com.huawei.rcsserviceapplication com.huawei.ohos.collaborationcenter
  com.huawei.ohos.mirror com.huawei.android.remotecontroller com.huawei.android.karaoke
  com.huawei.devicegroupmanage com.huawei.distributedpasteboard com.huawei.trustcircle
  com.huawei.wallet.facard
)

# 第二层：可选（冻结，可解冻）。取决于是否用华为账号/推送/OTA/定位/亲子/私密空间等。
TIER2=(
  com.huawei.hwid com.huawei.android.pushagent
  com.huawei.contacts.sync com.huawei.lbs
  com.huawei.android.hwouc com.huawei.android.hwupgradeguide com.huawei.android.projectmenu
  com.huawei.parentcontrol com.huawei.trustagent com.huawei.fido.uafclient
)

# 第三层：应用类——先装好开源替代再换（此脚本不自动执行）
TIER3_APPS=(
  com.huawei.android.launcher
  com.huawei.ohos.inputmethod com.baidu.input_huawei com.huawei.secime
  com.huawei.contacts com.huawei.ohos.mms com.huawei.calendar com.huawei.email
  com.huawei.photos com.huawei.ohos.photos com.huawei.filemanager com.huawei.hidisk
  com.huawei.filemanager.fa com.huawei.hidisk.fa com.huawei.notepad com.huawei.hwread.dz
  com.huawei.camera com.huawei.ohos.camera com.huawei.scanner com.huawei.smartshot
  com.huawei.screenrecorder com.huawei.soundrecorder com.huawei.phone.recorder com.huawei.ohos.soundrecorder
  com.huawei.calculator com.huawei.deskclock com.huawei.compass com.huawei.hmos.compass
  com.huawei.android.totemweather com.huawei.email
)

# 绝不能动的核心/硬件服务（留作提醒，脚本不用）
KEEP=(
  com.huawei.systemserver com.huawei.harmonyos.foundation com.huawei.systemmanager com.huawei.ims
  com.huawei.webview com.huawei.iaware com.huawei.powergenie com.huawei.msdp com.huawei.motionservice
  com.huawei.camera com.huawei.ohos.camera com.huawei.camerakit.impl com.huawei.multimedia.audioengine
  com.huawei.dsdscardmanager com.huawei.hwstartupguide com.huawei.securitymgr com.huawei.securityserver
  com.huawei.hiai com.huawei.bluetooth com.android.phone com.android.providers.contacts com.android.providers.telephony
)

MODE="${1:---dry-run}"; TIER="${2:-tier1}"
list_tier(){ local t="$1"; case "$t" in
  tier1) printf '%s\n' "${TIER1[@]}";; tier2) printf '%s\n' "${TIER2[@]}";;
  tier3) printf '%s\n' "${TIER3_APPS[@]}";; keep) printf '%s\n' "${KEEP[@]}";;
  *) echo "unknown tier: $t" >&2; exit 2;; esac; }
CACHE="$(mktemp)"; trap 'rm -f "$CACHE"' EXIT
$ADB shell pm list packages 2>/dev/null | tr -d '\r' | sed 's/package://' > "$CACHE"
installed(){ grep -qx "$1" "$CACHE"; }

case "$MODE" in
  --list) for t in tier1 tier2 tier3 keep; do echo "== $t"; list_tier "$t"; done;;
  --dry-run)
    while read -r p; do
      if installed "$p"; then echo "pm uninstall --user 0 $p"; else echo "# not installed: $p"; fi
    done < <(list_tier "$TIER");;
  --apply|--freeze)
    [ "$MODE" = --apply ] && CMD="pm uninstall --user 0" || CMD="pm disable-user --user 0"
    while read -r p; do
      installed "$p" || { echo "skip (not installed): $p"; continue; }
      echo "+ $CMD $p"; $ADB shell "$CMD $p" </dev/null 2>&1 | tr -d '\r' | tail -1 || true
    done < <(list_tier "$TIER");;
  --revert-uninstall|--revert-freeze)
    while read -r p; do
      if [ "$MODE" = --revert-uninstall ]; then CMD="cmd package install-existing $p"
      else CMD="pm enable $p"; fi
      echo "+ $CMD"; $ADB shell "$CMD" </dev/null 2>&1 | tr -d '\r' | tail -1 || true
    done < <(list_tier "$TIER");;
  *) echo "usage: $0 --list|--dry-run [tier1|tier2|tier3]|--apply tier1|--freeze tier2|--revert-uninstall tier1|--revert-freeze tier2" >&2; exit 2;;
esac
