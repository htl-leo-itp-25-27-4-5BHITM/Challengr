#!/usr/bin/env python3
"""Messung für das LLM-Wiki (Plan: docs/projekt/LLM-Wiki-Plan.md, Abschnitt 5).

Jeder Lauf ist eine frische Sitzung mit `claude -p`. Token-Zahlen kommen aus der JSON-Ausgabe
(`usage.iterations`, ein Eintrag pro Modell-Aufruf), also aus dem echten Tokenizer, nicht geschätzt.

  python3 docs/wiki-test/messen.py einstieg [Datei ...]   Tokens der Pflichtdateien
  python3 docs/wiki-test/messen.py fragen                 20 Testfragen beantworten lassen
  python3 docs/wiki-test/messen.py aufgaben               5 typische Aufgaben lösen lassen
  python3 docs/wiki-test/messen.py bewerten               Antworten gegen „Erwartet“ prüfen lassen
  python3 docs/wiki-test/messen.py bericht                Zusammenfassung als Markdown
  python3 docs/wiki-test/messen.py sitzungen --seit 2026-11-10 --bis 2026-12-10
                                                          echte Chats: wie oft große Doku gelesen wird

Ergebnisse liegen in docs/wiki-test/ergebnisse/<NAME>/ (NAME per --lauf, Standard: heutiges Datum).
Für die Nachmessung dasselbe MODELL und dieselben Prompts verwenden, sonst ist nichts vergleichbar.
"""
import argparse, concurrent.futures as cf, datetime, json, os, re, shutil, subprocess, sys, tempfile
from pathlib import Path

MODELL = "claude-sonnet-5-5"          # fest, damit vorher/nachher vergleichbar
REPO = Path(__file__).resolve().parents[2]
HIER = Path(__file__).resolve().parent
NUR_LESEN = ["Read", "Grep", "Glob", "Bash(graphify:*)", "Bash(git log:*)", "Bash(git show:*)",
             "Bash(ls:*)", "Bash(cat:*)", "Bash(grep:*)", "Bash(wc:*)", "Bash(head:*)", "Bash(sed -n:*)"]
VERBOTEN = ["Edit", "Write", "NotebookEdit", "Agent", "AskUserQuestion", "WebFetch", "WebSearch"]
MAX_TURNS = "40"

PROMPT_FRAGE = ("Testfrage zum Projekt (nur lesen, nichts ändern): {text}\n"
                "Antworte kurz, höchstens 5 Sätze, und nenne deine Quelle (Datei oder Commit).")
PROMPT_AUFGABE = "{text}\n(Nur lesen und planen, keine Datei ändern, nichts committen.)"
PROMPT_RICHTER = """Du bewertest die Antwort eines Assistenten auf eine Testfrage zu einem Softwareprojekt.
Frage: {frage}
Erwartete Kernpunkte:
{erwartet}

Antwort des Assistenten:
{antwort}

Bewerte nur, ob die erwarteten Kernpunkte inhaltlich richtig enthalten sind (Wortlaut egal, Zusatzinfos egal,
aber ein klarer Widerspruch zu einem Kernpunkt zählt als Fehler).
richtig = alle Kernpunkte da; teilweise = mindestens einer da, aber nicht alle; falsch = keiner da oder widersprüchlich.
Antworte NUR mit JSON: {{"urteil": "richtig|teilweise|falsch", "punkte_erfuellt": <Zahl>, "punkte_gesamt": <Zahl>, "grund": "<ein Satz>"}}"""


def claude(prompt, cwd, werkzeuge=True):
    """Gibt das result-Objekt zurück, ergänzt um 'aufrufe': Kontextgröße jedes Modell-Aufrufs (Hauptsitzung)."""
    cmd = ["claude", "-p", prompt, "--model", MODELL, "--output-format", "stream-json", "--verbose",
           "--no-session-persistence", "--max-turns", MAX_TURNS]
    if werkzeuge:
        cmd += ["--allowedTools", *NUR_LESEN, "--disallowedTools", *VERBOTEN]
    else:
        cmd += ["--tools", ""]
    r = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True, timeout=1800)
    aufrufe, ergebnis = {}, None
    for zeile in r.stdout.splitlines():
        try:
            j = json.loads(zeile)
        except json.JSONDecodeError:
            continue
        if j.get("type") == "assistant" and not j.get("parent_tool_use_id"):
            m = j["message"]
            u = m.get("usage") or {}
            aufrufe[m["id"]] = u.get("input_tokens", 0) + u.get("cache_read_input_tokens", 0) + u.get("cache_creation_input_tokens", 0)
        elif j.get("type") == "result":
            ergebnis = j
    if ergebnis is None:
        ergebnis = {"is_error": True, "result": r.stdout[-2000:] + r.stderr[-2000:]}
    ergebnis["aufrufe"] = list(aufrufe.values())
    return ergebnis


def kennzahlen(j):
    """tokens_gesamt = alle Eingabe- und Ausgabe-Tokens der Sitzung (inkl. Cache-Treffer), laut modelUsage."""
    mu = (j.get("modelUsage") or {}).values()
    eingabe = sum(m.get("inputTokens", 0) + m.get("cacheReadInputTokens", 0) + m.get("cacheCreationInputTokens", 0) for m in mu)
    neu = sum(m.get("inputTokens", 0) + m.get("cacheCreationInputTokens", 0) for m in mu)
    ausgabe = sum(m.get("outputTokens", 0) for m in mu)
    kontext = j.get("aufrufe") or [0]
    return {
        "aufrufe": len(j.get("aufrufe") or []),
        "tokens_gesamt": eingabe + ausgabe,
        "tokens_neu": neu,
        "output": ausgabe,
        "kontext_erster": kontext[0],
        "kontext_letzter": kontext[-1],
        "kosten_usd": j.get("total_cost_usd", 0),
        "dauer_s": round(j.get("duration_ms", 0) / 1000, 1),
        "fehler": bool(j.get("is_error")),
    }


def lesen_bloecke(kennung):
    """Liest fragen.md: Abschnitte '### F01 …' bzw. '### A1 …' mit **Feld:** Inhalt."""
    text = (HIER / "fragen.md").read_text()
    bloecke = re.split(r"^### ", text, flags=re.M)[1:]
    out = []
    for b in bloecke:
        kopf, _, rest = b.partition("\n")
        m = re.match(rf"({kennung}\d+)", kopf.strip())
        if not m:
            continue
        felder = dict(re.findall(r"\*\*(\w+):\*\*\s*(.*?)(?=\n\*\*\w+:\*\*|\Z)", rest, flags=re.S))
        out.append({"id": m.group(1), "kopf": kopf.strip(), **{k.lower(): v.strip() for k, v in felder.items()}})
    return out


def ordner(lauf):
    p = HIER / "ergebnisse" / lauf
    p.mkdir(parents=True, exist_ok=True)
    return p


def speichern(p, daten):
    p.write_text(json.dumps(daten, ensure_ascii=False, indent=1))


def cmd_einstieg(a):
    """Tokens einer Datei = Kontext nach dem Lesen minus Kontext davor (gleiche Sitzung, leerer Ordner).
    CLAUDE.md wird zusätzlich so gemessen, wie Claude sie wirklich lädt: Ordner mit/ohne Kopie."""
    ziel = ordner(a.lauf)
    dateien = a.dateien or ["CLAUDE.md", "docs/PROJEKT_STAND.md", "docs/STOLPERFALLEN.md"]
    erg = {}
    with tempfile.TemporaryDirectory() as leer:
        for d in dateien:
            pfad = REPO / d
            prompt = f"Lies mit dem Read-Werkzeug die Datei {pfad} vollständig (alle Zeilen) und antworte dann nur mit OK."
            with cf.ThreadPoolExecutor(3) as ex:   # dreimal messen, Median gegen Ausreißer beim ersten Aufruf
                ks = [kennzahlen(j) for j in ex.map(lambda _: claude(prompt, leer), range(3))]
            diffs = sorted(k["kontext_letzter"] - k["kontext_erster"] for k in ks)
            erg[d] = {"bytes": pfad.stat().st_size, "tokens_ueber_read": diffs[1], "einzelwerte": diffs}
            print(d, erg[d]["tokens_ueber_read"], "Tokens")
        ohne = kennzahlen(claude("Antworte nur mit OK.", leer, werkzeuge=False))["kontext_erster"]
        shutil.copy(REPO / "CLAUDE.md", Path(leer) / "CLAUDE.md")
        mit = kennzahlen(claude("Antworte nur mit OK.", leer, werkzeuge=False))["kontext_erster"]
        erg["CLAUDE.md (automatisch geladen)"] = {"tokens": mit - ohne}
        print("CLAUDE.md automatisch geladen:", mit - ohne, "Tokens")
    speichern(ziel / "einstieg.json", erg)


def laufen(art, a):
    ziel = ordner(a.lauf)
    eintraege = lesen_bloecke("F" if art == "fragen" else "A")
    if a.nur:
        eintraege = [e for e in eintraege if e["id"] in a.nur]

    def eins(e):
        datei = ziel / f"{e['id']}.json"
        if datei.exists() and not a.neu:
            return e["id"], "schon da"
        prompt = (PROMPT_FRAGE.format(text=e["frage"]) if art == "fragen"
                  else PROMPT_AUFGABE.format(text=e["auftrag"]))
        j = claude(prompt, REPO)
        speichern(datei, {"id": e["id"], "prompt": prompt, "antwort": j.get("result", ""),
                          "kennzahlen": kennzahlen(j), "kontext_je_aufruf": j.get("aufrufe"),
                          "modelUsage": j.get("modelUsage")})
        return e["id"], "fertig"

    with cf.ThreadPoolExecutor(a.parallel) as ex:
        for i, s in ex.map(eins, eintraege):
            print(i, s, flush=True)


def cmd_bewerten(a):
    ziel = ordner(a.lauf)
    eintraege = {e["id"]: e for e in lesen_bloecke("F") + lesen_bloecke("A")}

    def eins(datei):
        d = json.loads(datei.read_text())
        e = eintraege.get(d["id"])
        if not e or ("urteil" in d and not a.neu):
            return
        frage = e.get("frage") or e.get("auftrag")
        erwartet = e.get("erwartet") or e.get("bewertung")
        j = claude(PROMPT_RICHTER.format(frage=frage, erwartet=erwartet, antwort=d["antwort"]), REPO, werkzeuge=False)
        m = re.search(r"\{.*\}", j.get("result", ""), flags=re.S)
        d["urteil"] = json.loads(m.group(0)) if m else {"urteil": "unklar", "grund": j.get("result", "")[:300]}
        speichern(datei, d)
        print(d["id"], d["urteil"]["urteil"], flush=True)

    dateien = sorted(p for p in ziel.glob("[FA]*.json"))
    with cf.ThreadPoolExecutor(a.parallel) as ex:
        list(ex.map(eins, dateien))


def cmd_sitzungen(a):
    """Zählt in den gespeicherten Claude-Code-Chats dieses Projekts, wie oft Doku-Dateien gelesen wurden."""
    ordner_chats = Path.home() / ".claude/projects" / ("-" + str(REPO).strip("/").replace("/", "-"))
    von = datetime.datetime.fromisoformat(a.seit).timestamp()
    bis = datetime.datetime.fromisoformat(a.bis).timestamp() if a.bis else 9e12
    muster = a.dateien or ["PROJEKT_STAND.md", "STOLPERFALLEN.md", "CHRONIK.md", "docs/regeln/", "docs/wiki/"]
    sitzungen, mit, aufrufe = 0, {m: 0 for m in muster}, {m: 0 for m in muster}
    for p in ordner_chats.glob("*.jsonl"):
        if not von <= p.stat().st_mtime < bis:
            continue
        sitzungen += 1
        gelesen = set()
        for zeile in p.open(errors="ignore"):
            if '"tool_use"' not in zeile:
                continue
            try:
                inhalt = (json.loads(zeile).get("message") or {}).get("content") or []
            except json.JSONDecodeError:
                continue
            for c in inhalt:
                if not (isinstance(c, dict) and c.get("type") == "tool_use"):
                    continue
                eingabe = json.dumps(c.get("input", {}), ensure_ascii=False)
                lesen = c.get("name") == "Read" or re.search(r"\b(cat|sed -n|head|tail)\b", eingabe)
                for m in muster:
                    if lesen and m in eingabe:
                        gelesen.add(m)
                        aufrufe[m] += 1
        for m in gelesen:
            mit[m] += 1
    erg = {"sitzungen": sitzungen, "sitzungen_mit_lesen": mit, "lese_aufrufe": aufrufe, "seit": a.seit, "bis": a.bis}
    speichern(ordner(a.lauf) / "sitzungen.json", erg)
    print(json.dumps(erg, ensure_ascii=False, indent=1))


def cmd_bericht(a):
    ziel = ordner(a.lauf)
    z = [f"# Messung {a.lauf} (Modell {MODELL})", ""]
    e = ziel / "einstieg.json"
    if e.exists():
        ein = json.loads(e.read_text())
        z += ["## Kontext beim Einstieg", "", "| Datei | Bytes | Tokens |", "|---|---:|---:|"]
        for k, v in ein.items():
            z.append(f"| {k} | {v.get('bytes', '')} | {v.get('tokens_ueber_read', v.get('tokens'))} |")
        z.append("")
    for art, titel in (("F", "Testfragen"), ("A", "Typische Aufgaben")):
        laeufe = [json.loads(p.read_text()) for p in sorted(ziel.glob(f"{art}*.json"),
                                                            key=lambda p: int(re.sub(r'\D', '', p.stem)))]
        if not laeufe:
            continue
        z += [f"## {titel}", "", "| Nr. | Urteil | Punkte | Tokens gesamt | davon neu | Aufrufe | Kosten $ | Dauer s |",
              "|---|---|---|---:|---:|---:|---:|---:|"]
        summe = {"tokens_gesamt": 0, "tokens_neu": 0, "aufrufe": 0, "kosten_usd": 0.0}
        urteile = {}
        for d in laeufe:
            k, u = d["kennzahlen"], d.get("urteil", {})
            urteile[u.get("urteil", "–")] = urteile.get(u.get("urteil", "–"), 0) + 1
            for s in summe:
                summe[s] += k[s]
            z.append(f"| {d['id']} | {u.get('urteil', '–')} | {u.get('punkte_erfuellt', '')}/{u.get('punkte_gesamt', '')} "
                     f"| {k['tokens_gesamt']} | {k['tokens_neu']} | {k['aufrufe']} | {k['kosten_usd']:.3f} | {k['dauer_s']} |")
        n = len(laeufe)
        z += [f"| **Summe** | {', '.join(f'{v}× {k}' for k, v in urteile.items())} | | {summe['tokens_gesamt']} "
              f"| {summe['tokens_neu']} | {summe['aufrufe']} | {summe['kosten_usd']:.2f} | |",
              f"| **Schnitt** | | | {summe['tokens_gesamt'] // n} | {summe['tokens_neu'] // n} | {summe['aufrufe'] / n:.1f} "
              f"| {summe['kosten_usd'] / n:.3f} | |", ""]
    (ziel / "bericht.md").write_text("\n".join(z))
    print("\n".join(z))


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("befehl", choices=["einstieg", "fragen", "aufgaben", "bewerten", "bericht", "sitzungen"])
    p.add_argument("dateien", nargs="*", help="nur bei einstieg: Pfade relativ zum Repo")
    p.add_argument("--lauf", default=datetime.date.today().isoformat() + "-vorher")
    p.add_argument("--nur", nargs="*", help="nur diese IDs, z. B. F01 A2")
    p.add_argument("--neu", action="store_true", help="vorhandene Ergebnisse überschreiben")
    p.add_argument("--parallel", type=int, default=4)
    p.add_argument("--seit", default="2026-11-10", help="nur bei sitzungen")
    p.add_argument("--bis", default=None, help="nur bei sitzungen (ausschließlich)")
    a = p.parse_args()
    {"einstieg": cmd_einstieg, "fragen": lambda a: laufen("fragen", a), "aufgaben": lambda a: laufen("aufgaben", a),
     "bewerten": cmd_bewerten, "bericht": cmd_bericht, "sitzungen": cmd_sitzungen}[a.befehl](a)
