#!/system/bin/sh
# Root touch watcher for the top battery icon.
# The top strip is drawn beneath the SystemUI StatusBar window, so it cannot
# receive normal touch events. Instead read the touchscreen evdev node and
# toggle the energy card when a tap starts inside the battery icon rectangle.
#
# Device: /dev/input/event2 (e230-input), ABS_X/ABS_Y are screen pixels
# (0..1919, 0..1079). C2e layout: main group starts at screen x~206,
# battery stack drawn at global x206..245, y33..60
# (hit region x198..260, y22..68).
#
# NOTE: 'getevent | while read' does not stream on this device because
# getevent's stdout is block-buffered through a pipe. Reading 24-byte
# input_event records directly with od is unbuffered and works.
export PATH=/sbin:/system/sbin:/system/bin:/system/xbin
LOG=/data/local/dsh/battery_tap.log
mkdir -p /data/local/dsh
log() { echo "$(date '+%Y-%m-%d %H:%M:%S') $*" >> "$LOG"; }

while [ "$(getprop sys.boot_completed)" != "1" ]; do
  sleep 1
done

# Initial ABS_X / ABS_Y values (read without consuming events).
init_values=$(/system/bin/getevent -pl /dev/input/event2 2>/dev/null)
x=$(printf '%s\n' "$init_values" | /system/bin/awk '/ ABS_X /{for(i=1;i<=NF;i++) if($i=="value"){print $(i+1)+0; exit}}')
y=$(printf '%s\n' "$init_values" | /system/bin/awk '/ ABS_Y /{for(i=1;i<=NF;i++) if($i=="value"){print $(i+1)+0; exit}}')
[ -n "$x" ] || x=0
[ -n "$y" ] || y=0
log "battery tap watcher started pid=$$ init x=$x y=$y"

while true; do
  if ! exec 3</dev/input/event2; then
    log "cannot open /dev/input/event2; retry"
    sleep 2
    continue
  fi
  down=0
  hit=0
  while true; do
    line=$(/system/bin/od -An -tx2 -v -w24 -N24 <&3)
    if [ -z "$line" ]; then
      break
    fi
    set -- $line
    typ=$((0x$9))
    code=$((0x${10}))
    val=$((0x${11}))
    if [ "$typ" -eq 3 ]; then
      if [ "$code" -eq 0 ] || [ "$code" -eq 53 ]; then
        x=$val
      elif [ "$code" -eq 1 ] || [ "$code" -eq 54 ]; then
        y=$val
      fi
    elif [ "$typ" -eq 1 ] && [ "$code" -eq 330 ]; then
      if [ "$val" -eq 1 ]; then
        down=1
        hit=0
        if [ "$x" -ge 198 ] && [ "$x" -le 260 ] && [ "$y" -ge 22 ] && [ "$y" -le 68 ]; then
          hit=1
        fi
      elif [ "$val" -eq 0 ]; then
        if [ "$down" -eq 1 ] && [ "$hit" -eq 1 ]; then
          log "battery tap x=$x y=$y -> toggle energy panel"
          /system/bin/am startservice -n com.dsh.yunduo.overlay/.OverlayService \
            -a com.dsh.yunduo.action.TOGGLE_ENERGY >/dev/null 2>&1
        fi
        down=0
        hit=0
      fi
    fi
  done
  exec 3<&-
  log "evdev loop ended; restarting in 1s"
  sleep 1
done
