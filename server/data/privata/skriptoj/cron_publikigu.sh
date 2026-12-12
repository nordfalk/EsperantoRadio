#!/bin/bash
# cron-pakilo: arkiv-konstruilo + konstruo de la reta apo (beta) + rsync-publikigo (2026-12-04)
# 2026-12-11: pezaj taskoj per nice -n 10; samtempe nur unu rulo (flock)
# Rulado: el cron, ekz.:  0 5 * * *  /home/j/Code/EsperantoRadio/server/data/privata/skriptoj/cron_publikigu.sh
# Ruliĝas post la tagaj STT/LLM-rezumoj de la agento (memorilo de la agento), do la
# novaj transkriptoj jam estas prilaboritaj kiel rezumoj (aŭ almenaŭ ekstrakte).
# Protokolas al tmp/cron-publikigo.log
set -u
ROOT=/home/j/Code/EsperantoRadio
cd "$ROOT" || exit 1
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export HOME=${HOME:-/home/j}
mkdir -p tmp
LOKO=tmp/cron-publikigo.log
exec 9>tmp/cron-publikigo.flok
flock -n 9 || { echo "$(date -Is) ALIA rulo aktiva — preterlasas" >> "$LOKO"; exit 0; }
{
  echo "==== $(date -Is) komenco ===="
  # La skriboj estas atomaj, do eĉ fiasko meze lasas la publikan staton kohera.
  nice -n 10 ./gradlew :server:arkivKonstruilo || echo "KONSTRUILO FIASKIS (elirkodo $?) — publikigas la aktualan staton"
  nice -n 10 ./gradlew :webApp:kopiuAlApoBetaElsutejo || echo "WEBAPP-BETA FIASKIS (elirkodo $?)"
  # -L: sub-ligiloj en publika/; --chmod=D755,F644: alie Apache redonas 403;
  # --exclude='/apo/': la PRODUKTA reta apo neniam publikiĝas per tio (regulo 2026-11-25)
  RS=0
  rsync -avLz --chmod=D755,F644 --exclude='/apo/' server/data/publika/ javabog.dk:javabog.dk/esperanto-radio/ \
    || RS=$?
  [ "$RS" -ne 0 ] && echo "RSYNC FIASKIS (elirkodo $RS)"
  echo "==== $(date -Is) fino ===="
} >> "$LOKO" 2>&1
exit ${RS:-0}
