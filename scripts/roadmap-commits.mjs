#!/usr/bin/env node
// Commits pro Roadmap-Story → Backend/challengrbackend/src/main/resources/roadmap-commits.json
// (das Dashboard zeigt sie in der Roadmap; neu erzeugen, committen, Backend deployen).
//
//   node scripts/roadmap-commits.mjs
//
// Zuordnung Commit → Story:
//   bis zu den Sommerferien 2026: Sprint nach Datum; nennt der Commit ein Issue (#N) einer Story aus dem
//   gleichen oder einem Nachbar-Sprint, zählt diese Story.
//   danach: Regeln auf die Commit-Nachricht (REGELN unten, neue Features dort ergänzen).
//
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const REPO = join(dirname(fileURLToPath(import.meta.url)), '..');
const RES = join(REPO, 'Backend/challengrbackend/src/main/resources');
const OUT = join(RES, 'roadmap-commits.json');

const SCHUL_ENDE = '2026-07-01';
const H = 3600e3;
const DOKU_ERBT = 6 * H;

const AUTOREN = [
  [/lehner|basti/i, 'Sebastian Lehner'],
  [/binder/i, 'Dominik Binder'],
  [/julian|richter/i, 'Julian Richter'],
  [/IT210151/, 'Björn Wanson'],
];

// Nach den Sommerferien: erste passende Regel gewinnt. Ziel = Story-Schlüssel (ref) oder Liste,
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
for (const line of git('log', '--no-merges', '--reverse', '--format=%h|%aI|%an <%ae>|%s').trim().split('\n')) {
  const [hash, iso, who, ...msg] = line.split('|');
  const author = AUTOREN.find(([re]) => re.test(who))?.[1];
  if (!author) throw new Error('Unbekannter Autor: ' + who);
  commits.push({ hash, t: Date.parse(iso), date: iso, author, message: msg.join('|'), stories: [] });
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

// ---------- Ausgabe ----------

const out = {
  generated: new Date().toISOString().slice(0, 16),
  github: 'https://github.com/htl-leo-itp-25-27-4-5BHITM/Challengr/commit/',
  commits: commits.map((c) => ({
    hash: c.hash, date: c.date.slice(0, 16), author: c.author, message: c.message, stories: c.stories,
    ...(c.thema && !c.stories.length ? { topic: c.thema } : {}),
  })),
};
writeFileSync(OUT, JSON.stringify(out, null, 1) + '\n');

// Kurzbericht
console.log(`${commits.length} Commits → ${OUT.replace(REPO + '/', '')}`);
const per = new Map();
for (const c of commits) for (const k of c.stories.length ? c.stories : ['(' + c.thema + ')']) per.set(k, (per.get(k) ?? 0) + 1);
for (const [k, n] of [...per].sort((a, b) => b[1] - a[1])) console.log(`  ${k.padEnd(24)} ${String(n).padStart(3)} Commits`);
