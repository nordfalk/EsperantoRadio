#!/usr/bin/env python3
"""Presas la slug-ojn, kies lasta arkiv-kolekto NE estis kompleta.

Legas stato.json (unua argumento, defaŭlte server/data/privata/stato.json)
kaj presas po unu slug-on por ĉiu kanalo kun `paginacioKompleta = false`.
La publikiga rsync (cron_publikigu.sh) preterlasas tiajn kanalojn, ĉar ilia
ĵus skribita arkivo povus esti parta (ekz. paĝo fiaskis dum la kolekto) —
CodeRabbit-trovo el PR #253, riparita 2026-12-26.

Fail-open: se stato.json mankas aŭ ne parseblas, nenio preseblas (elirkodo 0),
sed averto iras al stderr — la publikigo daŭras kiel antaŭe. Ankaŭ kanaloj
sen la marko (ekz. ne-paginaciaj) neniam preterlasiĝas.
"""
import json
import sys


def main() -> int:
    vojo = sys.argv[1] if len(sys.argv) > 1 else 'server/data/privata/stato.json'
    try:
        with open(vojo, encoding='utf-8') as f:
            stato = json.load(f)
    except (OSError, ValueError) as e:
        print(f'averto: ne eblis legi {vojo}: {e} — nenio preterlasiĝas', file=sys.stderr)
        return 0
    for slug, kanalo in sorted(stato.get('kanaloj', {}).items()):
        if isinstance(kanalo, dict) and kanalo.get('paginacioKompleta') is False:
            print(slug)
    return 0


if __name__ == '__main__':
    sys.exit(main())
