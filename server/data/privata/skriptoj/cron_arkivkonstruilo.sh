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
{
  echo "==== $(date -Is) komenco ===="
  nice -n 10 ./gradlew :server:arkivKonstruilo || echo "FIASKO (elirkodo $?)"
  echo "==== $(date -Is) fino ===="
} >> "$LOKO" 2>&1
