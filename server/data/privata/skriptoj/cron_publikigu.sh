#!/bin/bash
# cron-pakilo: arkiv-konstruilo + konstruo de la reta apo (beta) + rsync-publikigo (2026-12-04)
# 2026-12-11: pezaj taskoj per nice -n 10; samtempe nur unu rulo (flock)
# Rulado: per cron_daily_publikigo.sh (taga pakaĵo kun baterio-reprovo), instalita kiel
# uzanta systemd-temporegistrilo (Persistent=true, do maltrafita 05:00 postuliĝas post starto)
# aŭ kiel /etc/cron.daily/esperanto-radio-publikigo (anacron). Vidu la kap-komenton de cron_daily_publikigo.sh.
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
  # La skriboj estas atomaj, do eĉ fiasko meze lasas la publikan staton kohera.
  nice -n 10 ./gradlew :server:arkivKonstruilo || echo "KONSTRUILO FIASKIS (elirkodo $?) — publikigas la aktualan staton"
  # 2026-12-14: la konstruilo povas elŝuti emblemojn je plena grandeco (3000x3000) —
  # ŝrumpu tro grandajn (regulo: maks. 900 px / 800 kb) antaŭ ol ili eniras git/rsync.
  # 2026-12-26: ankaŭ la spegulitaj elsendo-bildetoj en bildoj/elsendoj/ (rekursie) —
  # ili alvenas je origina grandeco (ĝis 2,5 MB); PNG-oj bezonas pli fortan ŝrumpadon.
  find server/data/publika/bildoj -type f \( -name '*.jpg' -o -name '*.png' -o -name '*.gif' \) | while read -r b; do
    dim=$(identify -ping -format '%w %h' "$b" 2>/dev/null) || { echo "$(date -Is) averto: ne eblis legi $b" >> "$LOKO"; continue; }
    w=${dim%% *}; h=${dim#* }
    sz=$(stat -c %s "$b" 2>/dev/null || echo 0)
    if [ "${w:-0}" -gt 900 ] || [ "${h:-0}" -gt 900 ] || [ "$sz" -gt 800000 ]; then
      case "$b" in
        *.png) mogrify -strip -resize '600x600>' -define png:compression-level=9 -quality 90 "$b" ;;
        *)     mogrify -resize '600x600>' -quality 85 "$b" ;;
      esac \
        && echo "$(date -Is) malgrandigis $b (${w}x${h}, ${sz} B)" >> "$LOKO"
      # 2026-12-26 (CodeRabbit-trovo en PR #266): rekontrolu la REZULTAN grandecon —
      # ekz. bruoplena 600x600-PNG restas ĉ. 1 MB eĉ post la supra mogrify (mezurite:
      # 1 082 311 B). Reduktu la dimensiojn paŝope (×0,75) ĝis sub la limo; se je
      # 128 px ĝi ankoraŭ superas la limon, averto restas en la protokolo.
      sz=$(stat -c %s "$b" 2>/dev/null || echo 0)
      d=600
      while [ "$sz" -gt 800000 ] && [ "$d" -gt 128 ]; do
        d=$((d * 3 / 4))
        mogrify -resize "${d}x${d}>" "$b" 2>/dev/null
        sz=$(stat -c %s "$b" 2>/dev/null || echo 0)
      done
      [ "$d" -lt 600 ] && echo "$(date -Is) plue ŝrumpis $b ĝis ${d}px (${sz} B)" >> "$LOKO"
      [ "$sz" -gt 800000 ] && echo "$(date -Is) AVERTO: $b restas tro granda (${sz} B) eĉ post plia ŝrumpado" >> "$LOKO"
    fi
  done
  nice -n 10 ./gradlew :webApp:kopiuAlApoBetaElsutejo || echo "WEBAPP-BETA FIASKIS (elirkodo $?)"
  # -L: sub-ligiloj en publika/; --chmod=D755,F644: alie Apache redonas 403;
  # --exclude='/apo/': la PRODUKTA reta apo neniam publikiĝas per tio (regulo 2026-11-25)
  # --exclude de la generitaj paĝoj: historio.html/uzado.html publikiĝas nur per
  # eksplicita rsync ("kopiu al la servilo"), ne aŭtomate sen PR-recenzo (2026-12-14, PR #243)
  # 2026-12-26 (CodeRabbit-trovo el PR #253): ne publikigu arkivojn, kies lasta kolekto
  # NE estis kompleta (paginacioKompleta=false en privata/stato.json) — tia arkivo povus
  # esti parta (ekz. paĝo fiaskis dum la kolekto). La ceteraj kanaloj publikiĝas normale;
  # se stato.json ne legebla, nenio preterlasiĝas (fail-open, averto en stderr).
  ESCLUDOJ=()
  while IFS= read -r slug || [ -n "$slug" ]; do
    [ -z "$slug" ] && continue
    ESCLUDOJ+=(--exclude="kanaloj/$slug.xml" --exclude="kanaloj/${slug}_plena.xml")
    echo "$(date -Is) PRETERLASAS publikigon de $slug (paginacioKompleta=false)" >> "$LOKO"
  done < <(python3 "$ROOT/server/data/privata/skriptoj/kontroluKompletecon.py" "$ROOT/server/data/privata/stato.json")
  RS=0
  rsync -avLz --chmod=D755,F644 --exclude='/apo/' --exclude='historio.html' --exclude='uzado.html' "${ESCLUDOJ[@]}" server/data/publika/ javabog.dk:javabog.dk/esperanto-radio/ \
    || RS=$?
  [ "$RS" -ne 0 ] && echo "RSYNC FIASKIS (elirkodo $RS)"
  echo "==== $(date -Is) fino ===="
} >> "$LOKO" 2>&1
exit ${RS:-0}
