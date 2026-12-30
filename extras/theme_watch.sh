#!/system/bin/sh
# Publishes the currently applied wallpaper's statusBarDarkMode to a Settings.Global key
# readable by the overlay app. Theme store DB field statusBarDarkMode:
#   0 = bright wallpaper -> black top-bar text in day mode
#   1 = dark wallpaper   -> white top-bar text in day mode
# (night mode always uses white text; the app combines uiMode with this value).
export PATH=/sbin:/system/sbin:/system/bin:/system/xbin
DB=/data/user_de/0/com.sgmw.themestore/databases/sf_db
LOG=/data/local/dsh/theme_watch.log
KEY=dsh_theme_statusbar_dark
mkdir -p /data/local/dsh
log() { echo "$(date '+%Y-%m-%d %H:%M:%S') $*" >> "$LOG"; }

while [ "$(getprop sys.boot_completed)" != "1" ]; do
  sleep 1
done
log "theme watcher started pid=$$"
last=""
while true; do
  v=$(/system/bin/sqlite3 "$DB" "select statusBarDarkMode from mine_wallpaper where isApplyed=1 order by applyTime desc limit 1;" 2>/dev/null)
  v=$(echo "$v" | tr -d ' \r\n')
  case "$v" in
    0|1)
      if [ "$v" != "$last" ]; then
        /system/bin/settings put global "$KEY" "$v" >/dev/null 2>&1
        log "applied wallpaper statusBarDarkMode=$v -> $KEY"
        last="$v"
      fi
      ;;
  esac
  sleep 2
done
