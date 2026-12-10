#!/usr/bin/env node
// Prüft Challengr auf offene Punkte und typische Fehler und gibt eine kurze Übersicht aus.
// Zum Token-Sparen: erst dieses Skript laufen lassen, dann nur die genannten Stellen lesen.
//
//   node scripts/pruefen.mjs                   # alles, je Prüfung die ersten Fundstellen
//   node scripts/pruefen.mjs englisch server   # nur diese Bereiche
//   node scripts/pruefen.mjs englisch --voll   # alle Fundstellen
//
// Bereiche: englisch, server, android, start, code, doku
// ✗ = offen, ! = von Hand ansehen, ✓ = in Ordnung.
// Den String-Katalog füllt nur `node scripts/katalog.mjs abgleichen` (nicht der Build); „englisch“ meldet, wenn das fehlt.
//
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, statSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const REPO = join(dirname(fileURLToPath(import.meta.url)), '..');
const APP = 'Swift/Challengr/Challengr';
const JAVA = 'Backend/challengrbackend/src/main/java';
const RES = 'Backend/challengrbackend/src/main/resources';

const args = process.argv.slice(2);
const NUR = args.filter(a => !a.startsWith('--'));
const ZEIGEN = args.includes('--voll') ? Infinity : 5;
const HEUTE = new Date();

const git = (...a) => execFileSync('git', a, { cwd: REPO, encoding: 'utf8' }).trim();
const DATEIEN = git('ls-files', '--cached', '--others', '--exclude-standard').split('\n')
  .filter(f => existsSync(join(REPO, f)));
const lies = p => readFileSync(join(REPO, p), 'utf8');
const gibt = p => existsSync(join(REPO, p));
const unter = (ordner, ...endungen) =>
  DATEIEN.filter(f => f.startsWith(ordner + '/') && endungen.some(e => f.endsWith(e)));
const datum = d => d.toLocaleDateString('de-AT', { day: '2-digit', month: '2-digit', year: 'numeric' });
const tageBis = d => Math.ceil((d - HEUTE) / 864e5);

const KOMMENTAR = /^\s*(\/\/|\/?\*)/;

// Zeilen, auf die `muster` passt (und `ohne` nicht): [{ ort, text }]
function suche(liste, muster, ohne) {
  const treffer = [];
  for (const f of liste) {
    lies(f).split('\n').forEach((z, i) => {
      if (muster.test(z) && !ohne?.test(z)) treffer.push({ ort: `${f}:${i + 1}`, text: z.trim() });
    });
  }
  return treffer;
}

// ---------- Ausgabe ----------

let anzahlOffen = 0, anzahlAnsehen = 0;
const kurz = s => (s.length > 110 ? s.slice(0, 107) + '…' : s);
function zeige(liste) {
  for (const t of liste.slice(0, ZEIGEN)) console.log(`      ${typeof t === 'string' ? kurz(t) : `${t.ort}  ${kurz(t.text)}`}`);
  if (liste.length > ZEIGEN) console.log(`      … ${liste.length - ZEIGEN} weitere (--voll)`);
}
const ok = text => console.log(`  ✓ ${text}`);
function offen(text, liste = []) { anzahlOffen++; console.log(`  ✗ ${text}`); zeige(liste); }
function ansehen(text, liste = []) { anzahlAnsehen++; console.log(`  ! ${text}`); zeige(liste); }
const pruefe = (bedingung, gut, schlecht, liste) => (bedingung ? ok(gut) : offen(schlecht, liste));

// ---------- Deutsche Texte erkennen ----------

const DEUTSCH = /[äöüÄÖÜß]|\b(der|die|das|dem|den|des|und|oder|nicht|kein|keine|ist|sind|bist|du|dich|dir|dein|deine|deinen|wir|ich|mit|für|auf|noch|schon|jetzt|ein|eine|einen|wird|hat|hast|gegen|von|zum|zur|bei|nach|aus|wenn|dann|alle|neu|neue|mehr|Spieler|Freund|Freunde|Sieg|Niederlage|Abbrechen|Fertig|Weiter|Speichern|Laden|Fehler|Aufgabe|Aufgaben|Geschenk|Figur|Figuren|Rangliste|Einstellungen|Profil|Herausforderung|Kategorie)\b/i;
const istDeutsch = s => /\p{L}{2}/u.test(s) && !/^[a-z0-9_.\-\/:]+$/.test(s) && DEUTSCH.test(s);

// Platzhalter wie %@, %lld, %.1f, %1$@ → \u0001 (so vergleicht man Katalog-Schlüssel mit Swift-Texten)
const SPEZ = /%(?:\d+\$)?[-+ #0]*\d*(?:\.\d+)?(?:ll|l|hh|h|z|q|L)?[@dDiuUxXoOfFeEgGcCsSpaA]/g;
const norm = s => s.replace(/%%/g, '\u0002').replace(SPEZ, '\u0001').replace(/\u0002/g, '%');
const platzhalter = s => (s.replace(/%%/g, '').match(SPEZ) ?? []).map(p => p.replace(/\d+\$/, '')).sort().join(' ');

// String-Literale einer Swift-Datei ohne Kommentare; Interpolationen \( … ) werden zu \u0001,
// Strings in Interpolationen kommen als eigene Literale dazu.
// Zu jedem Literal: in welcher Klammer es steht (aufruf = Name vor der „(“, art = ( [ { oder \( )
// und der Code von dieser Klammer bis zum Literal (davor).
function swiftTexte(code) {
  const out = [];
  let i = 0, zeile = 1;
  const n = code.length;
  const stapel = [{ art: '{', name: '', start: 0 }];
  // Code mit geleerten Literalen, damit Kommas und Klammern in Strings nicht mitzählen
  const gerippe = code.split('');
  const auf = c => {
    const vorne = code.slice(Math.max(0, i - 120), i);
    const name = c === '(' ? (vorne.match(/([A-Za-z_][\w.]*)\s*$/)?.[1] ?? '')
      : c === '{' ? vorne.slice(Math.max(vorne.lastIndexOf('\n'), vorne.lastIndexOf('{'), vorne.lastIndexOf('}')) + 1).trim() : '';
    stapel.push({ art: c, name, start: i + 1 });
  };
  const zu = () => { if (stapel.length > 1) stapel.pop(); };
  function literal(mehrzeilig) {
    let text = '';
    const start = zeile, anfang = i;
    // Reine Klammern wie in „a ? "x" : (b ? "y" : "z")“ zählen zum Aufruf darüber
    let k = stapel.length - 1;
    while (k > 0 && stapel[k].art === '(' && !stapel[k].name) k--;
    const rahmen = stapel[k];
    const davor = gerippe.slice(rahmen.start, i - (mehrzeilig ? 3 : 1)).join('');
    while (i < n) {
      const c = code[i];
      if (mehrzeilig ? code.startsWith('"""', i) : c === '"') { i += mehrzeilig ? 3 : 1; break; }
      if (c === '\n') { zeile++; if (!mehrzeilig) break; }
      if (c === '\\') {
        const d = code[i + 1];
        if (d === '(') { i += 2; ausdruck(); text += '\u0001'; continue; }
        if (d === 'u' && code[i + 2] === '{') {
          const e = code.indexOf('}', i);
          text += String.fromCodePoint(parseInt(code.slice(i + 3, e), 16));
          i = e + 1;
          continue;
        }
        text += { n: '\n', t: '\t', r: '\r', 0: '\0' }[d] ?? d;
        i += 2;
        continue;
      }
      text += c;
      i++;
    }
    for (let p = anfang; p < i - (mehrzeilig ? 3 : 1); p++) if (gerippe[p] !== '\n') gerippe[p] = ' ';
    // Nächste umschließende Eigenschaft oder Funktion (für return "…" in var title: String { … })
    const deklaration = stapel.slice(0, k + 1).reverse().find(r => r.art === '{' && /\b(var|func)\s/.test(r.name))?.name ?? '';
    out.push({ text, zeile: start, aufruf: rahmen.name, art: rahmen.art, davor, deklaration, ende: i, offen: stapel.length - 1 - k });
  }
  // Rest des Arguments nach dem Literal (bis „,“ oder „)“ des Aufrufs), erst wenn alle Literale geleert sind
  function danach({ ende, offen }) {
    let tiefe = 0, p = ende;
    for (; p < Math.min(n, ende + 400); p++) {
      const c = gerippe[p];
      if (c === '(' || c === '[' || c === '{') tiefe++;
      else if (c === ')' || c === ']' || c === '}') { if (--tiefe < -offen) break; }
      else if (c === ',' && tiefe === -offen) break;
    }
    return gerippe.slice(ende, p).join('');
  }
  function ausdruck() {
    stapel.push({ art: '\\(', name: '', start: i });
    const unten = stapel.length;
    while (i < n && stapel.length >= unten) {
      const c = code[i];
      if (c === '"') { const m = code.startsWith('"""', i); i += m ? 3 : 1; literal(m); continue; }
      if (c === '(' || c === '[' || c === '{') auf(c);
      else if (c === ')' || c === ']' || c === '}') stapel.pop();
      else if (c === '\n') zeile++;
      i++;
    }
  }
  while (i < n) {
    const c = code[i];
    if (c === '\n') { zeile++; i++; }
    else if (code.startsWith('//', i)) { while (i < n && code[i] !== '\n') i++; }
    else if (code.startsWith('/*', i)) {
      const e = code.indexOf('*/', i + 2);
      for (const ende = e < 0 ? n : e + 2; i < ende; i++) if (code[i] === '\n') zeile++;
    }
    else if (c === '"') { const m = code.startsWith('"""', i); i += m ? 3 : 1; literal(m); }
    else { if (c === '(' || c === '[' || c === '{') auf(c); else if (c === ')' || c === ']' || c === '}') zu(); i++; }
  }
  for (const t of out) t.danach = danach(t);
  return out;
}

// Übersetzt SwiftUI an dieser Stelle selbst? Nur direkt im ersten Argument eines SwiftUI-Aufrufs
// (auch als Zweig eines „? :“), in String(localized:) oder ServerText.localized. Eigene Bausteine
// nehmen String (kein LocalizedStringKey in der App), dort, nach return, in Tupeln, Closures, „??“ oder „+“
// bleibt der Text deutsch, auch wenn er im Katalog steht.
const SWIFTUI = new Set(('Text Button Label Toggle Picker Section Link Menu TextField SecureField Stepper DatePicker GroupBox ' +
  'DisclosureGroup NavigationLink ContentUnavailableView LabeledContent ShareLink Tab ProgressView Annotation Marker ' +
  'LocalizedStringKey LocalizedStringResource LocalizationValue navigationTitle alert confirmationDialog help badge ' +
  'accessibilityLabel accessibilityHint accessibilityValue value').split(' '));
function wirdUebersetzt({ art, aufruf, davor, danach }) {
  if (art !== '(') return false;
  // Inhalt geschlossener innerer Klammern entfernen, dann zählt nur, was auf dieser Ebene steht
  let flach = davor;
  for (let vorher; vorher !== flach;) { vorher = flach; flach = flach.replace(/\([^()]*\)|\[[^\[\]]*\]|\{[^{}]*\}/g, '_'); }
  if (aufruf.endsWith('ServerText.localized')) return true;
  if (aufruf === 'String') return /^\s*localized\s*:\s*$/.test(flach);
  if (!SWIFTUI.has(aufruf.split('.').at(-1)) || /,|\?\?|\+|^\s*\w+\s*:(?!:)/.test(flach)) return false;
  // Allein im Argument oder als Zweig von „a ? "x" : b ? "y" : "z"“, aber nur, wenn jeder Zweig ein Literal (◊) ist:
  // Text(frei ? name : "???") oder Text("x".uppercased()) bekommen einen String und bleiben deutsch
  let g = (davor + '◊' + danach).replace(/"+[ \n]*"+/g, '◊');
  for (let vorher; vorher !== g;) { vorher = g; g = g.replace(/\([^()◊]*\)|\[[^\[\]◊]*\]|\{[^{}◊]*\}/g, '_'); }
  const teile = g.split(/(\s\?\s|:)/);
  for (let j = 0; j < teile.length; j += 2) {
    const istBedingung = teile[j + 1]?.trim() === '?';
    if (!istBedingung && teile[j].replace(/[\s()]/g, '') !== '◊') return false;
  }
  return true;
}

// Geht das Literal sichtbar auf den Bildschirm, ohne übersetzt zu werden? Argument title:/label:/name: …
// eines eigenen Bausteins oder Rückgabe einer String-Eigenschaft wie displayName/title.
const ANZEIGE = /^(title|subtitle|label|name|text|message|headline|caption|header|placeholder|hint|detail|badge)$/i;
// Geprüft und bleiben so: Namen und Texte, die schon englisch sind
const BLEIBT = new Set(['FRIENDLY', 'Current', 'Best', 'Shop', 'Sticker', 'Common', 'Uncommon', 'Rare', 'Epic', 'Legendary',
  'Gogogo', 'MVP', 'Oida', 'Baba', 'Volksgarten', 'Park']);
function anzeigeStelle(t) {
  if (BLEIBT.has(t.text) || t.text.includes('_') || wirdUebersetzt(t)) return false;
  if (t.art === '(') {
    // name: "scope" in URLQueryItem ist ein Bezeichner, kein Text
    if (t.aufruf === 'available' || /^[a-z]+$/.test(t.text)) return false;
    let flach = t.davor;
    for (let vorher; vorher !== flach;) { vorher = flach; flach = flach.replace(/\([^()]*\)|\[[^\[\]]*\]|\{[^{}]*\}/g, '_'); }
    return ANZEIGE.test(flach.split(',').at(-1).match(/^\s*(\w+)\s*:/)?.[1] ?? '');
  }
  const kopf = t.deklaration.match(/\b(?:var|func)\s+(\w+).*?(?::|->)\s*String\??\s*$/);
  return t.art === '{' && !!kopf && /title|label|name|text|headline|caption|message|subtitle|hint/i.test(kopf[1]) &&
    !/(scene|asset|image|file|icon|symbol|sound|animation)Name/i.test(kopf[1]) && /(return|:|^)\s*$/.test(t.davor.split('\n').at(-1));
}

// Java-Strings einer Zeile (ohne Kommentare, Log-Ausgaben und Text-Blöcke)
const JAVA_LOG = /System\.(out|err)|\bLOG\.|\bLog\.|\blog\.|logger\.|@(Scheduled|Path|Query|Column|Table|NamedQuery)/;
function javaTexte(liste) {
  const treffer = [];
  for (const f of liste) {
    lies(f).split('\n').forEach((z, i) => {
      const t = z.trim();
      if (t.startsWith('//') || t.startsWith('*') || t.startsWith('/*') || JAVA_LOG.test(z)) return;
      for (const m of z.matchAll(/"((?:[^"\\]|\\.)*)"/g)) {
        if (istDeutsch(m[1])) treffer.push({ ort: `${f}:${i + 1}`, text: m[1], zeile: z });
      }
    });
  }
  return treffer;
}

// Treffer je Datei zählen: ["Datei  12", …], meiste zuerst
function jeDatei(treffer) {
  const zahl = new Map();
  for (const t of treffer) { const f = t.ort.replace(/:\d+$/, ''); zahl.set(f, (zahl.get(f) ?? 0) + 1); }
  return [...zahl].sort((a, b) => b[1] - a[1]).map(([f, z]) => `${String(z).padStart(4)}  ${f}`);
}

// ---------- Bereiche ----------

function englisch() {
  const pfad = `${APP}/Localizable.xcstrings`;
  const katalog = JSON.parse(lies(pfad)).strings;
  const schluessel = Object.keys(katalog);
  const en = k => katalog[k].localizations?.en;
  const zuUebersetzen = schluessel.filter(k => katalog[k].shouldTranslate !== false);
  const ohneEn = zuUebersetzen.filter(k => !en(k));
  const ohneBuchstaben = ohneEn.filter(k => !/\p{L}/u.test(k));
  const pruefen = zuUebersetzen.filter(k => ['new', 'needs_review'].includes(en(k)?.stringUnit?.state));
  const veraltet = schluessel.filter(k => katalog[k].extractionState === 'stale');
  const falschePlatzhalter = zuUebersetzen
    .filter(k => en(k)?.stringUnit && platzhalter(k) !== platzhalter(en(k).stringUnit.value))
    .map(k => `"${kurz(k)}" → "${kurz(en(k).stringUnit.value)}"`);

  const alter = Math.floor((HEUTE - statSync(join(REPO, pfad)).mtime) / 864e5);
  console.log(`  Katalog: ${schluessel.length} Texte, zuletzt von Xcode geschrieben vor ${alter} Tag(en)`);
  pruefe(ohneEn.length === 0, 'alle Texte im Katalog haben Englisch',
    `${ohneEn.length} von ${zuUebersetzen.length} Texten ohne Englisch` +
    (ohneBuchstaben.length ? ` (davon ${ohneBuchstaben.length} ohne Buchstaben → „nicht übersetzen“ markieren)` : ''),
    ohneEn.map(k => `"${kurz(k)}"`));
  if (pruefen.length) ansehen(`${pruefen.length} Übersetzungen auf „neu“ oder „prüfen“`, pruefen.map(k => `"${kurz(k)}"`));
  if (falschePlatzhalter.length) offen(`${falschePlatzhalter.length} Übersetzungen mit anderen Platzhaltern als das Original (Absturzgefahr)`, falschePlatzhalter);
  if (veraltet.length) ansehen(`${veraltet.length} Texte im Katalog stehen nicht mehr im Code (veraltet, löschen)`, veraltet.map(k => `"${kurz(k)}"`));

  const plist = JSON.parse(lies(`${APP}/InfoPlist.xcstrings`)).strings;
  const plistOhne = Object.keys(plist)
    .filter(k => !/^CFBundle(Display)?Name$/.test(k) && !plist[k].localizations?.en && plist[k].shouldTranslate !== false);
  pruefe(plistOhne.length === 0, 'Berechtigungstexte (InfoPlist) haben Englisch', `${plistOhne.length} Berechtigungstexte ohne Englisch`, plistOhne);

  // Deutsche Texte im Code, die Xcode nicht in den Katalog übernommen hat, bleiben auf Englisch deutsch
  const imKatalog = new Set(schluessel.map(norm));
  const LOG = /\b(print|debugPrint|NSLog|fatalError|assert|assertionFailure|precondition|preconditionFailure)\s*\(|\blog(ger)?\.|Logger\(|os_log/;
  // Vergleiche mit Server-Texten (hasPrefix("Zeitgefühl"), trashTalk == "GG!") bleiben deutsch
  const VERGLEICH = /(hasPrefix\(|hasSuffix\(|contains\(|==|!=|\bcase)\s*$/;
  // Katalog-Texte, deren Englisch anders aussieht (bei „Challengr“ → „Challengr“ fällt nichts auf)
  const mitEnglisch = new Set(schluessel.filter(k => /\p{L}/u.test(k) && en(k)?.stringUnit && en(k).stringUnit.value !== k).map(norm));
  // Strings, die auch das Backend kennt (Kategorien wie „Mutprobe“), sind Server-Schlüssel und bleiben deutsch
  const serverStrings = new Set([...unter(JAVA, '.java'), `${RES}/reference-data.sql`]
    .flatMap(f => [...lies(f).matchAll(/"((?:[^"\\\n]|\\.)*)"|'((?:[^'\n]|'')*)'/g)].map(m => m[1] ?? m[2].replace(/''/g, "'"))));
  const fehlend = [], ohneKatalog = [], anzeige = [], nichtAbgeglichen = [];
  const zeigeText = t => `"${t.replace(/\u0001/g, '\\(…)').replace(/\n/g, '\\n')}"`;
  for (const f of unter(APP, '.swift')) {
    const code = lies(f);
    const zeilen = code.split('\n');
    for (const t of swiftTexte(code)) {
      const { text, zeile } = t;
      const z = zeilen[zeile - 1];
      const davor = z.slice(0, Math.max(0, z.indexOf('"' + text.split('\u0001')[0])));
      // Rohwerte wie case daily = "Täglich" sind Schlüssel, angezeigt wird title
      if (LOG.test(z) || VERGLEICH.test(davor) || /\bcase\s+\w+\s*=\s*$/.test(davor)) continue;
      if (wirdUebersetzt(t) && !imKatalog.has(norm(text))) nichtAbgeglichen.push({ ort: `${f}:${zeile}`, text: zeigeText(text) });
      else if (istDeutsch(text) && !imKatalog.has(norm(text))) fehlend.push({ ort: `${f}:${zeile}`, text: zeigeText(text) });
      else if (mitEnglisch.has(norm(text)) && !wirdUebersetzt(t) && !serverStrings.has(text)) {
        ohneKatalog.push({ ort: `${f}:${zeile}`, text: `${zeigeText(text)}  ← ${t.aufruf || t.art}` });
      }
      // Sieht nicht deutsch aus („Blitzritter“, „UNENTSCHIEDEN“), steht aber dort, wo Anzeigetext hingehört
      else if (!imKatalog.has(norm(text)) && /\p{L}{3}/u.test(text) && !/^[a-z]+[A-Z]\w*$|^[\w.\-\/]+\.\w+$/.test(text) &&
        anzeigeStelle(t) && !serverStrings.has(text)) {
        anzeige.push({ ort: `${f}:${zeile}`, text: `${zeigeText(text)}  ← ${t.art === '(' ? t.aufruf : t.deklaration}` });
      }
    }
  }
  pruefe(nichtAbgeglichen.length === 0, 'Katalog ist auf dem Stand des Codes',
    `${nichtAbgeglichen.length} übersetzbare Texte fehlen noch im Katalog → node scripts/katalog.mjs abgleichen`, nichtAbgeglichen);
  const dateien = jeDatei(fehlend);
  pruefe(fehlend.length === 0, 'alle deutschen Texte im Code gehen über den Katalog',
    `${fehlend.length} deutsche Texte in ${dateien.length} Swift-Dateien gehen nicht über den Katalog ` +
    '(String(localized:) fehlt, oder es ist ein Server-Schlüssel, der deutsch bleiben muss)',
    ZEIGEN === Infinity ? fehlend : dateien);
  pruefe(ohneKatalog.length === 0, 'Katalog-Texte werden überall übersetzt, wo sie stehen',
    `${ohneKatalog.length} Texte stehen im Katalog, bleiben an dieser Stelle aber deutsch ` +
    '(gehen als String an eigene Bausteine, return, Tupel, Closure …) → String(localized:) drumherum', ohneKatalog);
  if (anzeige.length) ansehen(`${anzeige.length} Anzeigetexte (title:, label:, return in displayName …) gehen nicht über den Katalog – ` +
    'Name oder Englisch ok, sonst String(localized:)', anzeige);

  const nachgeschlagen = suche(unter(APP, '.swift'), /ServerText\.localized/, /enum ServerText|static func localized/);
  pruefe(nachgeschlagen.length > 0, `ServerText.localized an ${nachgeschlagen.length} Stellen (Server-Texte über den Katalog)`,
    'ServerText.localized wird noch nirgends benutzt – Texte vom Server bleiben deutsch');
}

function server() {
  const zeilen = p => (gibt(p) ? lies(p).split('\n').filter(z => z.trim() && !z.startsWith('#')).length : 0);
  // „# bleibt deutsch: …“ in quiz-questions-en.txt zählt als erledigt (Frage nur auf Deutsch sinnvoll)
  const bleibt = gibt(`${RES}/quiz-questions-en.txt`) ? (lies(`${RES}/quiz-questions-en.txt`).match(/^# bleibt deutsch:/gm) ?? []).length : 0;
  const de = zeilen(`${RES}/quiz-questions.txt`), enZahl = zeilen(`${RES}/quiz-questions-en.txt`) + bleibt;
  pruefe(enZahl >= de, `Quiz-Fragen: ${enZahl} von ${de} auf Englisch`, `Quiz-Fragen: ${enZahl} von ${de} auf Englisch (quiz-questions-en.txt)`);

  const socket = lies(`${JAVA}/boundary/GameSocket.java`) + lies(`${APP}/WebSocket/GameSocketService.swift`);
  pruefe(/\blang\b/.test(socket), 'WebSocket kennt die Sprache (lang)', 'WebSocket schickt keine Sprache mit (?lang=en fehlt in GameSocketService/GameSocket)');
  // Push: jeder deutsche Satz in PushService ist ein loc-key und muss mit Englisch im Katalog der App stehen;
  // Chaos-Schlüssel entstehen pro Regel aus ChaosService (Titel/Beschreibung + fester Teil aus PushService)
  const push = lies(`${JAVA}/control/PushService.java`);
  const katalog = JSON.parse(lies(`${APP}/Localizable.xcstrings`)).strings;
  const pushSchluessel = [...push.matchAll(/(?:text\(|->\s*)"((?:[^"\\\n]|\\.)*)"(?!\s*\+)/g)].map(m => m[1]);
  const vorne = push.match(/text\("([^"]*)"\s*\+\s*rule\.title\)/)?.[1], hinten = push.match(/text\(rule\.description\s*\+\s*"([^"]*)"\)/)?.[1];
  for (const [, titel, text] of lies(`${JAVA}/control/ChaosService.java`).matchAll(/^\s*[A-Z_]+\("([^"]+)",\s*"([^"]+)"\)/gm)) {
    if (vorne !== undefined) pushSchluessel.push(vorne + titel);
    if (hinten !== undefined) pushSchluessel.push(text + hinten);
  }
  const pushOhne = pushSchluessel.filter(k => !katalog[k]?.localizations?.en);
  pruefe(/loc-key/.test(push) && pushOhne.length === 0, `Push-Mitteilungen: ${pushSchluessel.length} Texte als loc-key, alle mit Englisch im Katalog`,
    /loc-key/.test(push) ? `${pushOhne.length} Push-Texte fehlen im Katalog → node scripts/katalog.mjs eintragen` : 'Push-Mitteilungen fest auf Deutsch (kein loc-key in PushService)',
    pushOhne.map(k => `"${kurz(k)}"`));

  // Dashboard und Betrieb bleiben deutsch
  const nurIntern = /Admin|Roadmap|SystemStatus|TestFlightFeedback|AppStoreConnect|Backup|ProdSecretsGuard|ApnsClient|Seeder|Sync\.java/;
  // Erledigt: Text mit Englisch im Katalog (die App zeigt ihn über ServerText.localized), auch als Teil eines Schlüssels
  // („Der Name braucht mindestens “ + 3 + …). Kommt nie an: Exceptions außer BattleRejected – WebApplicationException
  // schickt einen leeren Body, die App zeigt dort eigene Texte. Namen (Gelöschter Spieler, Spieler-1234) bleiben deutsch,
  // Figurennamen nimmt die App aus GameCharacter, NameFilter-Wortliste und Regex sind keine Anzeige.
  const enSchluessel = Object.keys(katalog).filter(k => katalog[k].localizations?.en);
  const imKatalog = t => enSchluessel.some(k => k === t || (t.length > 8 && k.includes(t)));
  const BLEIBT_SERVER = new Set(['Gelöschter Spieler', 'Spieler-', 'scheiß', '[^a-zß]', '[^a-zß]+']);
  const javaDeutsch = javaTexte(unter(JAVA, '.java').filter(f => !nurIntern.test(f) && !/PushService|CharacterCatalog/.test(f)))
    .filter(t => !imKatalog(t.text) && !BLEIBT_SERVER.has(t.text) && !/new (?!BattleRejected)\w*Exception\(/.test(t.zeile));
  pruefe(javaDeutsch.length === 0, 'Server-Texte, die in der App ankommen, stehen mit Englisch im Katalog',
    `${javaDeutsch.length} deutsche Texte im Backend kommen in der App an und fehlen im Katalog → node scripts/katalog.mjs eintragen + ServerText.localized`,
    ZEIGEN === Infinity ? javaDeutsch : jeDatei(javaDeutsch));
  // Nur Challenges: Kategorie-Beschreibungen liest die App nicht, Ränge und Shop sind englisch
  const challengeSql = lies(`${RES}/reference-data.sql`).split(/INSERT INTO /).filter(b => b.startsWith('challenges ')).join('\n');
  const sql = [...challengeSql.matchAll(/'((?:[^']|'')*)'/g)].map(m => m[1].replace(/''/g, "'")).filter(t => istDeutsch(t) && !imKatalog(t));
  pruefe(sql.length === 0, 'Challenges aus reference-data.sql stehen mit Englisch im Katalog',
    `${sql.length} Challenges aus reference-data.sql fehlen im Katalog`, sql.map(t => `'${kurz(t)}'`));

  const publicDateien = unter('Dashboard/public', '.html');
  const datenschutz = publicDateien.find(f => /datenschutz\.html$/.test(f));
  pruefe(publicDateien.some(f => /privacy|datenschutz[-_]en/i.test(f)), 'Datenschutz-Seite auf Englisch vorhanden', 'keine englische Datenschutz-Seite (Dashboard/public)');
  if (datenschutz) pruefe(/android|google/i.test(lies(datenschutz)), 'Datenschutz-Seite erwähnt Android', 'Datenschutz-Seite erwähnt Android/Google noch nicht');
  const theme = 'keycloak-theme/challengr/login/resources/messages';
  if (gibt(`${theme}/messages_de.properties`)) {
    pruefe(gibt(`${theme}/messages_en.properties`), 'Login-Seite (Keycloak-Theme) hat englische Texte', 'Login-Seite: nur messages_de.properties, messages_en.properties fehlt');
  }
}

function android() {
  const java = unter(JAVA, '.java');
  const gefunden = muster => suche(java, muster).length > 0;
  pruefe(gefunden(/X-App-Platform/), 'Backend liest X-App-Platform', 'Backend kennt den Header X-App-Platform/X-App-Version noch nicht');
  pruefe(gefunden(/fcm\.googleapis|firebase/i), 'Push über Firebase (FCM) vorhanden', 'Push nur über APNs, Firebase (FCM) fehlt');
  pruefe(/platform/i.test(lies(`${JAVA}/entity/PushToken.java`)), 'PushToken speichert die Plattform', 'PushToken hat keine Plattform (iOS/Android) – nötig für FCM');
  const loeschSeite = DATEIEN.filter(f => f.startsWith('Dashboard/') && /konto-loeschen|delete-account|account-deletion|konto_loeschen/i.test(f));
  pruefe(loeschSeite.length > 0, `Web-Seite „Konto löschen“ vorhanden (${loeschSeite[0]})`, 'Web-Seite „Konto löschen“ fehlt (Pflicht bei Google Play)');
  const seedTest = suche(unter('Swift/Challengr/ChallengrTests', '.swift'), /ChallengeSeed/);
  pruefe(seedTest.length > 0, 'iOS-Test für ChallengeSeed vorhanden (Werte für den Android-Kreuztest)',
    'kein iOS-Test für ChallengeSeed – Tabelle Battle-ID 1…100 für den Android-Kreuztest fehlt');
  ansehen('Keycloak-Client challengr-android legt Basti in der Admin-Konsole an (nicht im Repo prüfbar)');
  pruefe(['Android', 'android', 'AndroidApp'].some(gibt), 'Android-Projekt angelegt', 'Android-Projekt noch nicht angelegt');
}

function start() {
  const swift = unter(APP, '.swift');
  const platzhalterShop = suche(swift, /"[^"]*\b(BALD|öffnet bald)\b[^"]*"/);
  pruefe(platzhalterShop.length === 0, 'keine „BALD“-Platzhalter im Shop', `${platzhalterShop.length} „BALD“-Stellen (müssen vor dem App-Store-Start weg)`, platzhalterShop);

  const boss = suche([...swift, ...unter(JAVA, '.java')], /BossFight|RiftGuard|Riss-?W[äa]chter|bossfight/i, KOMMENTAR);
  pruefe(boss.length === 0, 'keine Reste vom Riss-Wächter im Code', `${boss.length} Stellen erwähnen noch den Riss-Wächter`, boss);

  const keycloak = suche(unter('k8s', '.yaml', '.yml'), /start-dev/);
  pruefe(keycloak.length === 0, 'Keycloak läuft mit start', 'Keycloak läuft noch mit start-dev (vor dem Start auf start umstellen)', keycloak);

  const build = lies('docs/wiki/ueberblick.md').match(/Aktueller Build: \*\*`(\d{2})(\d{2})(\d{2})\d{4}`\*\*/);
  if (build) {
    const ablauf = new Date(2000 + +build[1], build[2] - 1, +build[3] + 90);
    const tage = tageBis(ablauf);
    const text = `TestFlight-Build ${build[0].match(/\d{10}/)[0]} läuft am ${datum(ablauf)} ab (noch ${tage} Tage)`;
    tage > 21 ? ok(text) : offen(text + ' – neuen Build hochladen');
  }

  const events = [...lies(`${JAVA}/control/QuestCatalog.java`)
    .matchAll(/LocalDate\.of\((\d+),\s*(\d+),\s*(\d+)\),\s*LocalDate\.of\((\d+),\s*(\d+),\s*(\d+)\),\s*"([^"]+)"/g)]
    .map(m => ({ id: m[7], von: new Date(m[1], m[2] - 1, m[3]), bis: new Date(m[4], m[5] - 1, m[6]) }));
  const laufend = events.filter(e => e.von <= HEUTE && tageBis(e.bis) >= 0);
  if (!laufend.length) ansehen('kein Event läuft gerade – der Event-Tab ist leer (QuestCatalog.EVENTS)');
  for (const e of laufend) {
    const text = `Event „${e.id}“ läuft bis ${datum(e.bis)} (noch ${tageBis(e.bis)} Tage)`;
    tageBis(e.bis) > 14 ? ok(text) : ansehen(text + ' – nächstes Event planen?');
  }
}

function code() {
  const swift = unter(APP, '.swift');
  const shader = suche(swift, /shaderModifiers|SCNProgram/, KOMMENTAR);
  pruefe(shader.length === 0, 'keine eigenen SceneKit-Shader', 'eigene SceneKit-Shader (auf echten Geräten Magenta)', shader);

  const stunde = suche([...swift, ...unter(JAVA, '.java')], /\.hour\b|getHour\(|LocalTime\b|component\(\.hour/);
  if (stunde.length) ansehen(`${stunde.length} Stellen rechnen mit der Uhrzeit – Optik oder Statistik ist ok, Spielvorteil nicht`, stunde);

  const erlaubt = /it220257\.cloud\.htl-leonding|HTL Leonding|htl-leonding|at\.htl\.leonding\.challengr\.binder/;
  const schule = suche([...swift, ...unter('keycloak-theme', '.properties', '.ftl', '.html'), ...unter('Dashboard/public', '.html'),
    'Swift/Challengr/Challengr.xcodeproj/project.pbxproj'], /\bhtl\b|htbla|leonding/i, erlaubt);
  pruefe(schule.length === 0, 'Schule wird in App, Login und Datenschutz nicht genannt', `${schule.length} Stellen nennen die Schule`, schule);

  // Ein echter Schlüssel hat nach der BEGIN-Zeile Base64; Code, der nur die Zeile entfernt, zählt nicht
  const text = DATEIEN.filter(f => !/\.(png|jpg|jpeg|gif|mp3|wav|m4a|scn|glb|usdz|pdf|ttf|otf|zip|xcstrings)$/i.test(f) && !f.startsWith('graphify-out/'));
  const geheim = [
    ...text.filter(f => /-----BEGIN [A-Z ]*PRIVATE KEY-----(\\n|\r?\n)[A-Za-z0-9+/=]{40}/.test(lies(f))).map(f => `${f}  privater Schlüssel`),
    ...suche(text, /(password|passwort|secret|api[_-]?key)\s*[:=]\s*["'][^"'$\s{]{8,}["']/i, /test|example|beispiel|changeme|\$\{/i),
  ];
  pruefe(geheim.length === 0, 'keine Schlüssel oder Passwörter im Repo gefunden', `${geheim.length} mögliche Geheimnisse im Repo`, geheim);

  const todo = suche([...swift, ...unter(JAVA, '.java'), ...unter('Dashboard/src', '.ts')], /\b(TODO|FIXME|HACK)\b/);
  if (todo.length) ansehen(`${todo.length} TODO/FIXME im Code`, todo);
}

function doku() {
  // Quellen-Liste des Wikis: alle genannten Dateien gibt es, und jede Doku-Datei außerhalb des Wikis steht drin
  const quellen = lies('docs/wiki/quellen.md');
  const fehlt = [];
  for (const zeile of quellen.split('\n').filter(z => z.startsWith('| `'))) {
    const spalte = zeile.split('|')[1];
    let ordner = 'docs';
    for (const [, name] of spalte.matchAll(/`([^`]+)`/g)) {
      if (name.includes('/')) ordner = join('docs', dirname(name));
      const pfad = name.includes('/') ? join('docs', name) : join(ordner, name);
      const vorhanden = pfad.includes('*') ? gibt(dirname(pfad)) : gibt(pfad.replace(/\/$/, ''));
      if (!vorhanden) fehlt.push(pfad);
    }
  }
  pruefe(fehlt.length === 0, 'alle Dateien aus docs/wiki/quellen.md gibt es', `${fehlt.length} Dateien aus quellen.md fehlen`, fehlt);

  const nichtGenannt = DATEIEN.filter(f => /^docs\/(projekt\/)?[^/]+\.md$/.test(f))
    .filter(f => !quellen.includes(f.replace(/^docs\/(projekt\/)?/, '')));
  if (nichtGenannt.length) ansehen(`${nichtGenannt.length} Doku-Dateien stehen nicht in docs/wiki/quellen.md`, nichtGenannt);

  // Wiki: Links zeigen auf vorhandene Seiten, jede Seite steht im Index, code:-Pfade gibt es
  const seiten = unter('docs/wiki', '.md');
  const index = lies('docs/wiki/index.md');
  const tot = [], ohneIndex = [], codeFehlt = [];
  for (const seite of seiten) {
    const text = lies(seite);
    for (const [, ziel] of text.matchAll(/\]\(([^)#\s]+\.md)\)/g)) {
      if (!gibt(join(dirname(seite), ziel))) tot.push(`${seite} → ${ziel}`);
    }
    const name = seite.replace('docs/wiki/', '');
    if (name !== 'index.md' && !index.includes(`(${name})`)) ohneIndex.push(seite);
    const kopf = text.startsWith('---') ? text.slice(3, text.indexOf('\n---', 3)) : '';
    for (const [, pfad] of kopf.matchAll(/^\s+- (\S+)$/gm)) if (!gibt(pfad)) codeFehlt.push(`${seite}: ${pfad}`);
  }
  pruefe(tot.length === 0, 'keine toten Links im Wiki', `${tot.length} tote Links im Wiki`, tot);
  pruefe(ohneIndex.length === 0, 'alle Wiki-Seiten stehen im Index', `${ohneIndex.length} Wiki-Seiten fehlen in index.md`, ohneIndex);
  pruefe(codeFehlt.length === 0, 'alle code:-Pfade im Wiki gibt es', `${codeFehlt.length} code:-Pfade im Wiki gibt es nicht`, codeFehlt);
  wikiPflege(seiten);

  // „Wo im Code“ in docs/wiki/systeme: genannte Dateien und Zeilen müssen existieren
  const kaputt = [];
  for (const regel of unter('docs/wiki/systeme', '.md')) {
    const text = lies(regel);
    const abschnitt = text.slice(text.indexOf('## Wo im Code'));
    for (const [, name, zeile] of abschnitt.matchAll(/`([\w/.-]+\.(?:java|swift|ts|sql|mjs|json|txt))(?::(\d+))?/g)) {
      const datei = DATEIEN.find(f => f.endsWith('/' + name) || f === name);
      if (!datei) kaputt.push(`${regel}: ${name} gibt es nicht`);
      else if (zeile && +zeile > lies(datei).split('\n').length) kaputt.push(`${regel}: ${name}:${zeile} hinter dem Dateiende`);
    }
  }
  pruefe(kaputt.length === 0, 'Regel-Dokus verweisen auf vorhandene Dateien', `${kaputt.length} veraltete Verweise in docs/wiki/systeme`, kaputt);

  const stand = git('log', '-1', '--format=%h', '--', 'docs/wiki');
  const seitdem = git('log', '--format=%h %s', `${stand}..HEAD`).split('\n').filter(Boolean);
  if (seitdem.length) ansehen(`${seitdem.length} Commits seit dem letzten Update des Wikis (einarbeiten oder doku-pfleger)`, seitdem);
  else ok('Wiki ist auf dem neuesten Commit-Stand');

  const geaendert = execFileSync('git', ['status', '--porcelain'], { cwd: REPO, encoding: 'utf8' }).split('\n').filter(Boolean);
  if (geaendert.length) ansehen(`${geaendert.length} Dateien nicht committet`, geaendert);
  try {
    const ungepusht = +git('rev-list', '--count', '@{u}..HEAD');
    if (ungepusht) ansehen(`${ungepusht} Commits nicht gepusht`);
    const nichtInMain = +git('rev-list', '--count', 'origin/main..HEAD');
    if (nichtInMain) ansehen(`${nichtInMain} Commits noch nicht in main (PR)`);
  } catch { /* kein Upstream */ }
}

// Wiki-Pflege: Frontmatter, veraltete Seiten (code: seit `stand` geändert), Seiten ohne eingehende Links
function wikiPflege(seiten) {
  const kopfFehlt = [], veraltet = [], ohneLinks = [];
  const verlinkt = new Set();
  const geaendert = new Set(execFileSync('git', ['status', '--porcelain', '--', 'docs/wiki'], { cwd: REPO, encoding: 'utf8' })
    .split('\n').filter(Boolean).map(z => z.slice(3)));

  for (const seite of seiten) {
    const text = lies(seite);
    const name = seite.replace('docs/wiki/', '');
    // Links aus index.md und log.md zählen nicht: der Index nennt alle Seiten, das Log nur, was geändert wurde
    if (name !== 'index.md' && name !== 'log.md') {
      for (const [, ziel] of text.matchAll(/\]\(([^)#\s]+\.md)\)/g)) verlinkt.add(join(dirname(seite), ziel));
    }
    if (name === 'index.md') continue;

    const kopf = text.startsWith('---\n') ? text.slice(4, text.indexOf('\n---', 3)) : null;
    // stand: JJJJ-MM-TT, optional mit Uhrzeit (wenn am selben Tag erneut geprüft wird, damit sich die Zeile ändert)
    const stand = kopf?.match(/^stand: (\d{4}-\d{2}-\d{2}(?: \d{2}:\d{2})?)\s*$/m)?.[1];
    if (!kopf || !/^titel: \S/m.test(kopf) || !stand) { kopfFehlt.push(seite); continue; }
    const code = [...kopf.matchAll(/^\s+- (\S+)$/gm)].map(m => m[1]).filter(gibt);
    if (!code.length) continue;
    // Bezugspunkt: der letzte Commit, der die stand:-Zeile der Seite geändert hat. Wird die Seite gerade
    // bearbeitet (nicht committet) und steht `stand` auf heute, gilt sie als aktuell.
    if (geaendert.has(seite) && stand.startsWith(HEUTE.toLocaleDateString('sv'))) continue;
    const bezug = git('log', '-1', '--format=%H', '-G^stand:', '--', seite) || git('log', '-1', '--format=%H', '--', seite);
    if (!bezug) continue;
    const neu = git('log', '--no-merges', '--format=%h %ad %s', '--date=short', `${bezug}..HEAD`, '--', ...code)
      .split('\n').filter(Boolean);
    if (neu.length) veraltet.push(`${seite} (stand ${stand}): ${neu.length} Commits, zuletzt ${neu[0]}`);
  }
  for (const seite of seiten) {
    if (seite !== 'docs/wiki/index.md' && !verlinkt.has(seite)) ohneLinks.push(seite);
  }

  pruefe(kopfFehlt.length === 0, 'alle Wiki-Seiten haben Frontmatter (titel, stand)', `${kopfFehlt.length} Wiki-Seiten ohne gültiges Frontmatter (titel, stand JJJJ-MM-TT)`, kopfFehlt);
  if (veraltet.length) ansehen(`${veraltet.length} Wiki-Seiten veraltet: ihr code: wurde seit stand geändert (Seite prüfen, stand setzen)`, veraltet);
  else ok('keine Wiki-Seite veraltet (code: seit stand unverändert)');
  if (ohneLinks.length) ansehen(`${ohneLinks.length} Wiki-Seiten ohne eingehenden Link (außer Index und Log)`, ohneLinks);
  else ok('jede Wiki-Seite wird von einer anderen verlinkt');
}

const BEREICHE = {
  englisch: ['Englisch in der App', englisch],
  server: ['Englisch am Server', server],
  android: ['Android-Vorarbeit', android],
  start: ['Vor dem Start', start],
  code: ['Stolperfallen im Code', code],
  doku: ['Doku und Git', doku],
};
for (const name of NUR) if (!BEREICHE[name]) { console.error(`Unbekannter Bereich: ${name} (${Object.keys(BEREICHE).join(', ')})`); process.exit(1); }
for (const [name, [titel, pruefung]] of Object.entries(BEREICHE)) {
  if (NUR.length && !NUR.includes(name)) continue;
  console.log(`\n## ${titel}`);
  pruefung();
}
console.log(`\n${anzahlOffen} offen, ${anzahlAnsehen} zum Ansehen`);
