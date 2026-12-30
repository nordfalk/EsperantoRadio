#!/usr/bin/env python3
"""Kontrolas la strukturon de CHANGELOG.md laŭ Keep a Changelog.

Invarianto (2026-12-30, post la duobla kaj mislokita [Neeldonita]):
- `## [Neeldonita]` ekzistas EKZAKTE unufoje en la dosiero;
- ĝi staras ANTAŬ la unua eldona sekcio (`## [X.Y.Z] - dato`).

Rulo:    python3 iloj/kontrolu_changelog_strukturon.py [dosiero]
Eliro:   0 se ĉio en ordo; 1 kun ::error::-mesaĝoj (GitHub Actions) alie.
La CI rulas ĝin ĉe ĉiu PR (`.github/workflows/changelog-kontrolo.yaml`).
"""

import re
import sys


def trovu_erarojn(teksto: str) -> list[str]:
    linioj = teksto.splitlines()
    neeldonitaj = [i for i, l in enumerate(linioj) if l.strip() == "## [Neeldonita]"]
    unua_eldono = next(
        (i for i, l in enumerate(linioj) if re.match(r"## \[\d", l)), None
    )
    eraroj = []
    if len(neeldonitaj) != 1:
        eraroj.append(
            "## [Neeldonita] devas ekzisti ekzakte unufoje — trovita "
            f"{len(neeldonitaj)} fojojn (linioj "
            f"{[i + 1 for i in neeldonitaj]})"
        )
    elif unua_eldono is not None and neeldonitaj[0] > unua_eldono:
        eraroj.append(
            f"## [Neeldonita] (linio {neeldonitaj[0] + 1}) devas stari ANTAŬ la "
            f"unua eldona sekcio (linio {unua_eldono + 1}) — metu ĝin ĉe la "
            "supro de la dosiero"
        )
    return eraroj


def main() -> int:
    dosiero = sys.argv[1] if len(sys.argv) > 1 else "CHANGELOG.md"
    with open(dosiero, encoding="utf-8") as fp:
        problemoj = trovu_erarojn(fp.read())
    for p in problemoj:
        print(f"::error file={dosiero}::{p}")
    if problemoj:
        return 1
    print(f"{dosiero}: strukturo en ordo (unu [Neeldonita], ĉe la supro)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
