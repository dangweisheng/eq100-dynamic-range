#!/system/bin/sh
# Publish the head-unit Settings "average consumption" (kWh/100km) to
# Settings.Global dsh_energy_avg_kwh100 for YunduoOverlay.
#
# Source: the settings app's Room DB:
#   /data/user/0/com.sgmw.lingos.setting/databases/energycenter
# Settings -> 能量中心 computes "平均电耗" (LineChart.mAverage) as the average of
# Point.y for the points with x >= max(x) - 20 (the last 20 km points):
#   SELECT avg(y) FROM Point WHERE x >= (SELECT max(x) FROM Point) - 20;
# This helper mirrors that query. The settings DB is private (UID system, 0660),
# so this script must run as root (init service dsh_energy_watch).
#
# App-side fallback: if this key is absent/invalid, YunduoOverlay falls back to
# its own 50 km weighted baseline.
export PATH=/sbin:/system/sbin:/system/bin:/system/xbin
DB=/data/user/0/com.sgmw.lingos.setting/databases/energycenter
KEY=dsh_energy_avg_kwh100
LOG=/data/local/dsh/energy_watch.log
mkdir -p /data/local/dsh

log() { echo "$(date '+%Y-%m-%d %H:%M:%S') $*" >> "$LOG"; }

while [ "$(getprop sys.boot_completed)" != "1" ]; do
  sleep 2
done

bad=0
while true; do
  v=$(/system/bin/sqlite3 "$DB" "SELECT avg(y) FROM Point WHERE x >= (SELECT max(x) FROM Point)-20;" 2>/dev/null | /system/bin/tr -d ' \r\n')
  # NOTE: toybox awk on this Android 9 build segfaults if BEGIN calls exit;
  # use a plain print test instead of exit !(...).
  ok=$(echo "$v" | /system/bin/awk '{ if ($1 + 0 > 0 && $1 + 0 < 100) print "1" }')
  if [ "$ok" = "1" ]; then
    bad=0
    # Re-check the current settings value each loop: if someone deletes the
    # key (or a boot reset clears it), it is immediately restored; unchanged
    # values do not cause redundant Settings writes.
    cur=$(/system/bin/settings get global "$KEY" 2>/dev/null | /system/bin/tr -d ' \r\n')
    if [ "$v" != "$cur" ]; then
      /system/bin/settings put global "$KEY" "$v" >/dev/null 2>&1
      log "settings_avg_kwh100=$v"
    fi
  else
    bad=$((bad + 1))
    if [ "$bad" -eq 30 ]; then
      log "no_valid_value_loops=$bad"
    fi
    if [ "$bad" -ge 60 ]; then
      # Let init restart this service: helps recover if an early-boot query
      # was stuck after boot_completed (observed once on this head unit).
      log "restart_after_invalid_loops=$bad"
      exit 1
    fi
  fi
  sleep 2
done
