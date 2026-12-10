#!/usr/bin/env node
// String-Katalog der App abgleichen und Englisch eintragen, ohne Xcode zu öffnen.
//
//   node scripts/katalog.mjs abgleichen > neu.txt   # Xcode übernimmt neue Texte aus dem Code, Liste ohne Englisch
//   node scripts/katalog.mjs offen > neu.txt        # nur die Liste, ohne Xcode (schnell)
//   node scripts/katalog.mjs eintragen neu.txt      # Englisch aus der Datei in den Katalog schreiben
//
// Liste und Datei: eine Zeile pro Text, „deutscher Text|englischer Text“, \n für Zeilenumbrüche, # = Kommentar.
// Also Liste ausgeben, Englisch hinter das | schreiben, eintragen. Zeilen ohne Englisch werden übersprungen.
// Texte, die noch nicht im Katalog stehen (Server-Texte für ServerText.localized, Push-loc-key), legt eintragen
// als „manual“ an. Die kennt Xcode nicht aus dem Code und markiert sie deshalb nie als veraltet.
// `build` schreibt den Katalog nicht, nur -exportLocalizations (das macht abgleichen).
//
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const REPO = join(dirname(fileURLToPath(import.meta.url)), '..');
const KATALOG = join(REPO, 'Swift/Challengr/Challengr/Localizable.xcstrings');
const [befehl, datei] = process.argv.slice(2);

const SPEZ = /%(?:\d+\$)?[-+ #0]*\d*(?:\.\d+)?(?:ll|l|hh|h|z|q|L)?[@dDiuUxXoOfFeEgGcCsSpaA]/g;
const platzhalter = s => (s.replace(/%%/g, '').match(SPEZ) ?? []).map(p => p.replace(/\d+\$/, '')).sort().join(' ');
const melde = text => console.error(text);

const lies = () => JSON.parse(readFileSync(KATALOG, 'utf8'));
// Wie Xcode: Schlüssel sortiert, " : " und leere Objekte über zwei Zeilen, kein Zeilenumbruch am Ende
function schreibe(katalog) {
  const sortiert = {};
  for (const k of Object.keys(katalog.strings).sort((a, b) => a.localeCompare(b, undefined, { numeric: true }))) {
    sortiert[k] = katalog.strings[k];
  }
  katalog.strings = sortiert;
  writeFileSync(KATALOG, JSON.stringify(katalog, null, 2)
    .replace(/^(\s*)("(?:[^"\\]|\\.)*"): /gm, '$1$2 : ')
    .replace(/^(\s*)(.*)\{\}(,?)$/gm, '$1$2{\n\n$1}$3'));
}

// Texte ohne Englisch als Zeilen „deutsch|“; Texte ohne Buchstaben (%@, "–", "🏆") bekommen „nicht übersetzen“
function offen() {
  const katalog = lies();
  const ohneBuchstaben = [];
  for (const [k, e] of Object.entries(katalog.strings)) {
    if (!/\p{L}/u.test(k) && e.shouldTranslate !== false && !e.localizations?.en) { e.shouldTranslate = false; ohneBuchstaben.push(k); }
  }
  if (ohneBuchstaben.length) { schreibe(katalog); melde(`${ohneBuchstaben.length} Texte ohne Buchstaben auf „nicht übersetzen“: ${ohneBuchstaben.map(k => `"${k}"`).join(', ')}`); }
  const fehlt = Object.keys(katalog.strings).filter(k => katalog.strings[k].shouldTranslate !== false && !katalog.strings[k].localizations?.en);
  const veraltet = Object.keys(katalog.strings).filter(k => katalog.strings[k].extractionState === 'stale');
  for (const k of fehlt) console.log(`${k.replace(/\n/g, '\\n')}|`);
  melde(`${Object.keys(katalog.strings).length} Texte im Katalog, ${fehlt.length} ohne Englisch` +
    (veraltet.length ? `, ${veraltet.length} veraltet (nicht mehr im Code): ${veraltet.slice(0, 10).map(k => `"${k}"`).join(', ')}` : ''));
}

if (befehl === 'abgleichen') {
  const ziel = mkdtempSync(join(tmpdir(), 'katalog-'));
  const log = join(ziel, 'xcodebuild.log');
  melde('Xcode übernimmt die Texte aus dem Code (dauert etwa eine Minute) …');
  try {
    execFileSync('sh', ['-c', `xcodebuild -exportLocalizations -project Swift/Challengr/Challengr.xcodeproj ` +
      `-localizationPath "${ziel}/export" -exportLanguage en > "${log}" 2>&1`], { cwd: REPO });
  } catch {
    const fehler = readFileSync(log, 'utf8').split('\n').filter(z => /error:|fatal/i.test(z));
    melde(`xcodebuild ist fehlgeschlagen:\n${fehler.slice(0, 20).join('\n')}\nganzes Log: ${log}`);
    process.exit(1);
  }
  rmSync(ziel, { recursive: true, force: true });
  offen();
} else if (befehl === 'offen') {
  offen();
} else if (befehl === 'eintragen' && datei) {
  const katalog = lies();
  let neu = 0, geaendert = 0, leer = 0;
  const probleme = [], manuell = [];
  for (const zeile of readFileSync(datei, 'utf8').split('\n')) {
    if (!zeile.trim() || zeile.startsWith('#')) continue;
    const trenner = zeile.indexOf('|');
    if (trenner < 0) { probleme.push(`ohne |: ${zeile}`); continue; }
    const key = zeile.slice(0, trenner).replace(/\\n/g, '\n');
    const englisch = zeile.slice(trenner + 1).trim().replace(/\\n/g, '\n');
    if (!englisch) { leer++; continue; }
    // Leerzeichen am Rand wie im deutschen Text (" und einen Sticker")
    const wert = key.match(/^\s*/)[0] + englisch + key.match(/\s*$/)[0];
    if (platzhalter(key) !== platzhalter(wert)) { probleme.push(`Platzhalter passen nicht: "${key}" → "${wert}"`); continue; }
    let eintrag = katalog.strings[key];
    if (!eintrag) { eintrag = katalog.strings[key] = { extractionState: 'manual' }; manuell.push(key); }
    const alt = eintrag.localizations?.en?.stringUnit?.value;
    if (alt === wert) continue;
    if (alt === undefined) neu++; else geaendert++;
    eintrag.localizations ??= {};
    eintrag.localizations.en = { stringUnit: { state: 'translated', value: wert } };
  }
  schreibe(katalog);
  melde(`${neu} neu übersetzt, ${geaendert} geändert, ${leer} Zeilen ohne Englisch übersprungen`);
  if (manuell.length) melde(`davon ${manuell.length} neu als „manual“ angelegt (nicht aus dem Code): ${manuell.map(k => `"${k}"`).join(', ')}`);
  for (const p of probleme) melde(`  ✗ ${p}`);
  if (probleme.length) process.exit(1);
} else {
  melde('node scripts/katalog.mjs abgleichen | offen | eintragen <datei>');
  process.exit(1);
}
