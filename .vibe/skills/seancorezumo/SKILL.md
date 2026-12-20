---
name: seancorezumo
description: Kreas HTML-resumon de ĉiuj uzantomesaĝoj kaj asistantaj respondoj el Vibe-seancoprotokoloj por ĉiuj dosierujoj de la sama git-repo. Ŝargu ĉi tiun skill kiam la uzanto petas resumon de siaj mesaĝoj al Mistral Vibe.
user-invocable: true
allowed-tools: bash read_file
---

# Skill: Seancoresumo

Kreas HTML-dosieron kiu montras ĉiujn uzantomesaĝojn kaj la finajn asistantajn
respondojn el la Vibe-seancoprotokoloj por ĉiuj dosierujoj de la sama git-repo
(kongrue laŭ git remote URL, ne nur laŭ preciza dosierujo).

## Kiam uzi

Kiam la uzanto petas ion kiel:
- "montru miajn mesaĝojn al Vibe"
- "resumo de miaj seancoj"
- "kion mi faris dum la pasinta semajno"
- "kreu HTML-resumon de miaj mesaĝoj"

## Procezo

1. Rulu la Python-skripton `krei_html.py` kiu troviĝas apud tiu ĉi SKILL.md.
   Skribu la eligon al `server/data/publika/historio.html` — ne al la repo-radiko (PR #143):
   - Ĝi estas servata de nia arkiv-servilo kiel
     `https://javabog.dk/esperanto-radio/historio.html` (publikigita per rsync kun `-L`);
     la README kaj la prezentpaĝo (`server/data/publika/index.html`) ligas al tiu URL,
     do tenu la dosiernomon `historio.html` fiksita.
   - Ne commitu la generitan HTML kunona kun aliaj ŝanĝoj se la uzanto volas nur
     legi ĝin — raportu la dosierindikon.
   - `server/data/publika/historio.html` estas git-spurita kaj la skripto anstataŭigas ĝin SEN
     averto — antaŭ ol ruli, kontrolu ke ĝi ne havas nekonservitajn lokajn
     ŝanĝojn: `git status --porcelain -- server/data/publika/historio.html` (malplena eligo =
     sekure).

   ```bash
   python3 .vibe/skills/seancorezumo/krei_html.py "$(pwd)" "$(pwd)/server/data/publika/historio.html"
   ```

   La publikigita historio komenciĝas je la unua seanco de la nova projekto
   (2026-09-03 18:57; pli fruaj seancoj estas forlasitaj). Por **plena resumo**
   de ĉiuj seancoj (ankaŭ antaŭ la limdato) aldonu trian argumenton `0`:
   ```bash
   mkdir -p "$(pwd)/tmp"
   python3 .vibe/skills/seancorezumo/krei_html.py "$(pwd)" "$(pwd)/tmp/historio-plena.html" 0
   ```

2. La skripto:
   - Determinas la git-remote-URL de la nuna repo (`git remote get-url origin`)
   - Trovas ĉiujn seanc-dosierujojn en `~/.vibe/logs/session/`
   - Inkluzivas seancojn el ĉiuj dosierujoj kiuj havas la saman git-remote-URL
     (ekz. `EsperantoRadio` kaj `EsperantoRadio2` ambaŭ inkluziviĝas)
   - Legas `messages.jsonl` el ĉiu seanco
   - Por ĉiu uzantomesaĝo (`role=user`, `injected=false`) trovas la finan
     asistantan respondon (lasta `role=assistant` kun `content` kaj sen `tool_calls`)
   - Fortondas mesaĝojn pli longajn ol 1000 signojn
   - Ordigas seancojn kronologie
   - Generas HTML-grupigitan laŭ seanco, kun:
     - tempohoro por ĉiu seanco
     - la dosierujo (cwd) en la session-header, emfazita flave kiam ĝi
       ŝtanĝas inter seancoj
     - liston de ĉiuj dosierujoj en la resumo
     - bluajn uzantomesaĝojn kaj purpurajn asistantajn respondojn

3. Raportu al la uzanto:
   - Kiom da mesaĝoj troviĝas
   - Kiom da seancoj kaj kiom da dosierujoj
   - La dosierindikon de la generita HTML
   - Sugestu malfermi ĝin per `xdg-open`

## Notoj

- La skripto bezonas Python 3 (jam havebla en la medio)
- Ne necesas retkonekto
- La protokoloj troviĝas en `~/.vibe/logs/session/` (aŭ `$VIBE_HOME/logs/session/`)
- Se `VIBE_HOME` estas agordita, uzu ĝin anstataŭ `~/.vibe`
