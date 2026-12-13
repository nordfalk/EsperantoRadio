#!/bin/bash
# cron-pakilo por :server:arkivKonstruilo (FAROTA C60)
# 2026-12-11: pezaj fonaj taskoj ruliĝas per nice -n 10 (malpli da prioritato), kaj samtempe nur unu (flock)
# Rulado: el cron aŭ permane. Protokolas al tmp/cron-arkivkonstruilo.log
set -u
ROOT=/home/j/Code/EsperantoRadio
cd "$ROOT" || exit 1
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export HOME=${HOME:-/home/j}
LOKO=tmp/cron-arkivkonstruilo.log
exec 9>tmp/cron-arkivkonstruilo.flok
flock -n 9 || { echo "$(date -Is) ALIA rulo aktiva — preterlasas" >> "$LOKO"; exit 0; }
# 2026-12-12 (decido de la posedanto): pezaj cron-taskoj nur ruliĝas, se la komputilo
# havas elektron — ŝargilo konektita (AC online) aŭ baterio super 50 %. Sen baterio: ĉiam rulas.
baterio_ok() {
  local ac=/sys/class/power_supply/AC/online bat=/sys/class/power_supply/BAT0/capacity kap
  if [ -r "$ac" ] && [ "$(cat "$ac" 2>/dev/null)" = "1" ]; then return 0; fi
  if [ -r "$bat" ]; then
    kap=$(cat "$bat" 2>/dev/null)
    case "$kap" in ''|*[!0-9]*) return 0 ;; esac
    if [ "$kap" -gt 50 ]; then return 0; fi
    echo "$(date -Is) preterlasas: baterio ${kap}%, AC ne online" >> "$LOKO"
    return 1
  fi
  return 0
}
baterio_ok || exit 0
{
  echo "==== $(date -Is) komenco ===="
  nice -n 10 ./gradlew :server:arkivKonstruilo || echo "FIASKO (elirkodo $?)"
  echo "==== $(date -Is) fino ===="
} >> "$LOKO" 2>&1
