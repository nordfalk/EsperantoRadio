#!/bin/bash
# cron-pakilo por la STT-transskribo (stt_chiujn.py, FAROTA C60)
# Parametroj (decido de la posedanto 2026-11-25): 10 epizodoj po kanalo, nice -n 10 (2026-12-11: malpli da prioritato por fonaj taskoj),
# maks 300 min da sono (decido de la posedanto 2026-12-29), 4 paralelaj laboristoj. Protokolo: tmp/cron-stt.log
# Noto: la LLM-paŝo (transkriptoj -> rezumoj) ne estas skriptita;
# ĝin faras la agento en sesioj — cron kovras nur la STT-paŝon.
# ATENTU: absoluta vojo al pyenv-pythono — la PATH de cron NE havas
# la pyenv-shimson, kaj la sistemo python3 (*/usr/bin/python3*) ne havas
# onnxruntime (kontrolite 2026-11-25).
PYBIN=/home/j/.pyenv/versions/3.11.8/bin/python3
export PYTHONUNBUFFERED=1  # la protokolo aperu tuj, ne bufumita
set -u
ROOT=/home/j/Code/EsperantoRadio
cd "$ROOT" || exit 1
export HOME=${HOME:-/home/j}
LOKO=tmp/cron-stt.log
exec 9>tmp/cron-stt.flok
flock -w 0 -n 9 || { echo "$(date -Is) ALIA rulo aktiva — preterlasas" >> "$LOKO"; exit 0; }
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
  N_POR_KANALO=10 MAKS_DAURO_MIN=300 WORKERS=4 \
    nice -n 10 "$PYBIN" server/data/privata/skriptoj/stt_chiujn.py || echo "FIASKO (elirkodo $?)"
  echo "==== $(date -Is) fino ===="
} >> "$LOKO" 2>&1
