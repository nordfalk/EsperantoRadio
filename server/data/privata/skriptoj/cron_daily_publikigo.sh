#!/bin/bash
# Taga publikigo de la arkivservilo kun baterio-reprovo (2026-12-25).
#
# Anstataŭas la crontab-linion "0 5 * * * cron_publikigu.sh": se la komputilo estis
# paŭzita/elsaltita je 05:00, la tasko ruliĝas je la sekva starto — ĉu per anacron
#   sudo install -m 755 server/data/privata/skriptoj/cron_daily_publikigo.sh /etc/cron.daily/esperanto-radio-publikigo
# ĉu per uzanta systemd-temporegistrilo kun Persistent=true (sen root, instalita):
#   ~/.config/systemd/system/esperanto-radio-publikigo.{timer,service}
#
# Baterio-gardilo: se AC ne estas online kaj la baterio estas <= 50 %, la peza tasko
# ne ruliĝas nun, sed reproviĝas post 1 h (maks. 6 fojoj — poste rezignas por tiu tago;
# la sekva tago la temporegistro/anacron denove provas).
set -u
ROOT=/home/j/Code/EsperantoRadio
SKRIPTO="$ROOT/server/data/privata/skriptoj/cron_publikigu.sh"
LOGDIR="$ROOT/server/data/privata/tmp"
LOG="$LOGDIR/cron-anacron.log"
mkdir -p "$LOGDIR"

ac=/sys/class/power_supply/AC/online
bat=/sys/class/power_supply/BAT0/capacity
kap=
[ -r "$bat" ] && kap=$(cat "$bat" 2>/dev/null)
if [ -r "$ac" ] && [ "$(cat "$ac" 2>/dev/null)" = "1" ]; then
  ok=1
elif [ -n "$kap" ] && [ "$kap" -gt 50 ] 2>/dev/null; then
  ok=1
else
  ok=0
fi

if [ "$ok" = 1 ]; then
  "$SKRIPTO"
else
  n=${REPROVOJ:-0}
  echo "$(date -Is) baterio ${kap:-sen} %, AC ne online — reprovo $((n+1))/6 post 1 h" >> "$LOG"
  if [ "$n" -lt 6 ]; then
    REPROVOJ=$((n+1)) nohup bash -c "sleep 3600; '$0'" >> "$LOG" 2>&1 &
  else
    echo "$(date -Is) rezignas por hodiaŭ post 6 reprovoj (ankoraŭ sen elektro)" >> "$LOG"
  fi
fi
