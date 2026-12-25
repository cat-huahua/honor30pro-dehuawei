#!/system/bin/sh
# Read-only, run inside Android. Output contains the user's private app inventory.
set -eu
[ "$(am get-current-user)" = 0 ] || exit 1
apps=$(pm list packages -3 --user 0)
[ -n "$apps" ] || exit 1
printf 'package\tversion\tlauncher\tlast_recorded_crash_or_anr\n'
printf '%s\n' "$apps" | sed -n 's/^package://p' | sort | while IFS= read -r p; do
    version=$(dumpsys package "$p" | awk '/^    versionName=/ && !seen++ {sub(/^    versionName=/, ""); print}')
    entry=$(cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN \
        -c android.intent.category.LAUNCHER -p "$p" | tail -1)
    case "$entry" in "$p/"*) ;; *) entry="-" ;; esac
    event=$(dumpsys activity exit-info "$p" | awk '
        /timestamp=/ {stamp=$1 " " $2}
        / reason=(4|5|6) / && !seen++ {print stamp, $1}')
    printf '%s\t%s\t%s\t%s\n' "$p" "${version:--}" "$entry" "${event:--}"
done
