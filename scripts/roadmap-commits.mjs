#!/usr/bin/env node
// Commits und ≈ Stunden pro Roadmap-Story → Backend/challengrbackend/src/main/resources/roadmap-commits.json
// (das Dashboard zeigt sie in der Roadmap; neu erzeugen, committen, Backend deployen).
//
//   node scripts/roadmap-commits.mjs
//
// Zuordnung Commit → Story:
//   bis zu den Sommerferien 2026: Sprint nach Datum; nennt der Commit ein Issue (#N) einer Story aus dem
//   gleichen oder einem Nachbar-Sprint, zählt diese Story.
//   danach: Regeln auf die Commit-Nachricht (REGELN unten, neue Features dort ergänzen).
//
// Stunden (es wurde nie Zeit erfasst, darum alles ≈; Gesamtzahlen = Schätzung Basti am 02.12.2026):
//   Schule   SCHUL_STUNDEN, verteilt nach Commit-Sitzungen pro Person (Commits mit < 2 h Abstand, + 45 min davor).
//   Sommer   ab den Sommerferien SOMMER_STUNDEN, verteilt nach geänderten Zeilen (gedämpft). Commit-Abstände taugen
//            da nicht, weil Claude am Ende eines Features mehrere Commits auf einmal macht. Die Claude-Verläufe auch
//            nicht: Claude Code löscht sie nach 30 Tagen, und Testen, Xcode, 3D-Pipeline usw. fehlen darin.
//   Für neue Commits: SOMMER_STUNDEN auf die geschätzte Gesamtzeit seit Sommer erhöhen.
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const REPO = join(dirname(fileURLToPath(import.meta.url)), '..');
const RES = join(REPO, 'Backend/challengrbackend/src/main/resources');
const OUT = join(RES, 'roadmap-commits.json');

const SCHUL_ENDE = '2026-07-01';
const SCHUL_STUNDEN = 700;
const SOMMER_STUNDEN = 600;
const GEWICHT_EXP = 0.7;
const H = 3600e3;
const SITZUNG_LUECKE = 2 * H;
const VORLAUF = 0.75 * H;
const DOKU_ERBT = 6 * H;

const AUTOREN = [
  [/lehner|basti/i, 'Sebastian Lehner'],
  [/binder/i, 'Dominik Binder'],
  [/julian|richter/i, 'Julian Richter'],
  [/IT210151/, 'Björn Wanson'],
];

// Nach den Sommerferien: erste passende Regel gewinnt. Ziel = Story-Schlüssel (ref), Liste = Zeit wird geteilt,
// { thema } = keine Story. DOKU erbt die Story des Commits davor (bis 6 h).
const DOKU = 'doku';
const ORGA = { thema: 'Doku & Organisation' };
const COMMITS = {
  '0a6f0c4': 'start-roadmap-2', '6f0154c': 'start-dashboard', '930713b': 'nach-feedback', '887668e': 'nach-feedback',
};
const REGELN = [
  [/^(Projektstand|Doku|Tester-Text|Übergabe|Offene Punkte)\b/, DOKU],
  [/Roadmap im Dashboard/, 'start-roadmap'],
  [/Roadmap/, 'start-roadmap-2'],
  [/Lasttest/, ['start-lasttest', 'start-performance']],
  [/Riss|Boss|Checkpoint/, { thema: 'Riss-Wächter' }],
  [/Android/, 'start-android'],
  [/Kopfgeld|Erzfeind|Chaos-Stunde|Figuren-Stufen|Glitch/, 'start-feature-paket'],
  [/Sticker/, 'gh-165'],
  [/Übungsmodus|Trainings-Dummy/, 'gh-168'],
  [/Blitzritter/, 'gh-171'],
  [/Figuren-Upgrade/, 'gh-169'],
  [/Figuren-Fehler|Steckbrief/, ['gh-169', 'gh-170']],
  [/Niederlage-Screen|Siegerehrung/, 'gh-166'],
  [/Länder-Kompass|Reaktions-Test|Zeitgefühl|Bereit machen/, ['gh-162', 'gh-163', 'gh-164']],
  [/Winter-Event|Aufgaben und Events/, 'gh-161'],
  [/Push/, 'nach-push'],
  [/TestFlight-Feedback|Seite Feedback|Feedback als PDF/, 'gh-167'],
  [/Checkliste|Datenschutz|Passwörter|TestFlight-Upload|Bundle-ID|Angemeldet bleiben/, 'start-sicherheit'],
  [/Dashboard|Systemstatus|Quizfrage melden/, 'start-dashboard'],
  [/Friendly: Quiz-Show/, 'nach-feedback'],
  [/Liga|Quiz-Show|Trophäen|Trophy Road|Wissensfragen/, 'start-liga'],
  [/Karte|MapLibre|Tag\/Nacht|OpenStreetMap|Gedränge/, 'nach-karte'],
  [/Feedback|Feinschliff|Logo|Namen ändern|Ranglisten|Einstellungen|Sounds|Freundes-Menü/, 'nach-feedback'],
  [/CLAUDE\.md|Regeldateien|Agenten|aufgeräumt|aufgeteilt|Kopie/, ORGA],
];
// Sommerferien bis zum Liga-Umbau: das neue Design mit 3D-Figuren
const SOMMER_STORY = ['nach-3d-karte', '2026-10-07'];

const git = (...a) => execFileSync('git', ['-C', REPO, ...a], { encoding: 'utf8', maxBuffer: 64 << 20 });

// ---------- Stories und Sprints ----------

const stories = JSON.parse(readFileSync(join(RES, 'roadmap-start.json'), 'utf8'));
const refs = new Set(stories.map((s) => s.ref));
const sprints = [];
const issueStory = new Map();
for (const s of stories) {
  const m = s.sprint?.match(/Sprint (\d+) · (\d\d)\.(\d\d)\.(\d{4})?–\d\d\.(\d\d)\.(\d{4})/);
  if (m) {
    const [, nr, d, mo, y, endMo, endY] = m;
    const year = y ?? (+mo > +endMo ? +endY - 1 : endY);
    const sp = sprints.find((x) => x.nr === +nr) ?? sprints[sprints.push({ nr: +nr, start: `${year}-${mo}-${d}`, refs: [] }) - 1];
    sp.refs.push(s.ref);
  }
  for (const n of [s.githubIssue, ...(s.tasks ?? []).map((t) => t.issue)]) if (n) issueStory.set(n, s.ref);
}
sprints.sort((a, b) => a.start.localeCompare(b.start));
const sprintOf = (ref) => sprints.findIndex((sp) => sp.refs.includes(ref));

/** Sprint 1 und 7 haben mehrere Stories: nach Stichwort, sonst die erste */
const SPRINT_STICHWORT = { 1: [[/swift|icon|color/i, 'gh-3'], [/web|html|fetch|design/i, 'gh-4']] };

function schulStory(c) {
  let i = sprints.findLastIndex((sp) => sp.start <= c.date.slice(0, 10));
  if (i < 0) i = 0;
  for (const [, n] of c.message.matchAll(/#(\d+)/g)) {
    const ref = issueStory.get(+n);
    if (ref && Math.abs(sprintOf(ref) - i) <= 1) return [ref];
  }
  const sp = sprints[i];
  for (const [re, ref] of SPRINT_STICHWORT[sp.nr] ?? []) if (re.test(c.message)) return [ref];
  return [sp.refs[0]];
}

// ---------- Commits ----------

const commits = [];
for (const block of git('log', '--no-merges', '--reverse', '--format=@@%h|%aI|%an <%ae>|%s', '--numstat').split('@@').slice(1)) {
  const [head, ...rest] = block.split('\n');
  const [hash, iso, who, ...msg] = head.split('|');
  const author = AUTOREN.find(([re]) => re.test(who))?.[1];
  if (!author) throw new Error('Unbekannter Autor: ' + who);
  // nur hinzugefügte Zeilen (Löschen und Verschieben kosten kaum Zeit), ohne erzeugte Dateien und Logs
  let lines = 0;
  for (const l of rest) {
    const [a, , file] = l.split('\t');
    if (!file || a === '-' || /package-lock|Package\.resolved|\.pbxproj$|\/logs\/|\.jsonl$|\.log$/.test(file)) continue;
    lines += Math.min(+a, 400);
  }
  commits.push({ hash, t: Date.parse(iso), date: iso, author, message: msg.join('|'), lines, stories: [], hours: 0, kind: '' });
}

let vorher = null;
for (const c of commits) {
  if (c.date < SCHUL_ENDE) { c.stories = schulStory(c); continue; }
  const ziel = COMMITS[c.hash] ?? (c.date < SOMMER_STORY[1] ? SOMMER_STORY[0] : REGELN.find(([re]) => re.test(c.message))?.[1]);
  if (ziel === DOKU) {
    if (vorher && c.t - vorher.t <= DOKU_ERBT) { c.stories = vorher.stories; c.thema = vorher.thema; } else c.thema = ORGA.thema;
    continue;
  }
  if (ziel === undefined) c.thema = 'Sonstiges';
  else if (ziel.thema) c.thema = ziel.thema;
  else c.stories = [].concat(ziel);
  for (const r of c.stories) if (!refs.has(r)) throw new Error(`Story ${r} fehlt in roadmap-start.json`);
  vorher = c;
}

// ---------- Stunden ----------

/** Commit-Sitzungen: jeder Commit bekommt die Zeit seit dem vorigen (bzw. 45 min am Sitzungsanfang). */
function sitzungen(list) {
  const last = new Map();
  for (const c of list) {
    const prev = last.get(c.author);
    c.raw = prev !== undefined && c.t - prev < SITZUNG_LUECKE ? c.t - prev : VORLAUF;
    last.set(c.author, c.t);
  }
  return list.reduce((n, c) => n + c.raw, 0);
}

const schule = commits.filter((c) => c.date < SCHUL_ENDE);
const sommer = commits.filter((c) => c.date >= SCHUL_ENDE);

const faktorSchule = SCHUL_STUNDEN * H / sitzungen(schule);
for (const c of schule) { c.hours = c.raw * faktorSchule; c.kind = 'schule'; }

const gewicht = (c) => Math.max(c.lines, 1) ** GEWICHT_EXP;
const summe = sommer.reduce((n, c) => n + gewicht(c), 0);
for (const c of sommer) { c.hours = SOMMER_STUNDEN * H * gewicht(c) / summe; c.kind = 'sommer'; }

// ---------- Ausgabe ----------

const r1 = (ms) => Math.round(ms / H * 100) / 100;
const out = {
  generated: new Date().toISOString().slice(0, 16),
  github: 'https://github.com/htl-leo-itp-25-27-4-5BHITM/Challengr/commit/',
  schoolEnd: SCHUL_ENDE,
  schoolHours: SCHUL_STUNDEN,
  summerHours: SOMMER_STUNDEN,
  commits: commits.map((c) => ({
    hash: c.hash, date: c.date.slice(0, 16), author: c.author, message: c.message, stories: c.stories,
    ...(c.thema && !c.stories.length ? { topic: c.thema } : {}), hours: r1(c.hours), kind: c.kind,
  })),
};
writeFileSync(OUT, JSON.stringify(out, null, 1) + '\n');

// Kurzbericht
console.log(`${commits.length} Commits → ${OUT.replace(REPO + '/', '')} (Schule: Faktor ${faktorSchule.toFixed(2)} auf Commit-Sitzungen)`);
const per = new Map();
for (const c of commits) {
  const keys = c.stories.length ? c.stories : ['(' + c.thema + ')'];
  for (const k of keys) {
    const e = per.get(k) ?? { n: 0, h: 0 };
    e.n++; e.h += c.hours / keys.length / H;
    per.set(k, e);
  }
}
for (const [k, e] of [...per].sort((a, b) => b[1].h - a[1].h)) console.log(`  ${k.padEnd(24)} ${String(e.n).padStart(3)} Commits  ≈ ${e.h.toFixed(1)} h`);
