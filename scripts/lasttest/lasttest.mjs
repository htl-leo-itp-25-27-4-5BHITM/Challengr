#!/usr/bin/env node
// Lasttest: viele simulierte Spieler (Bots) gegen ein LOKALES Test-Backend.
// Jeder Bot macht, was die App macht: Konto anlegen, WebSocket öffnen, alle 4 s "Spieler in der Nähe" laden,
// alle 10 s den Standort schicken, jede Minute die Chaos-Stunde prüfen – und sich gegenseitig zu Battles
// herausfordern (Liga-Quiz-Show oder Friendly), annehmen, antworten, Ergebnis abwarten.
//
//   node scripts/lasttest/lasttest.mjs --bots 1000 --dauer 180
//
// Optionen (alle optional):
//   --url http://localhost:8090   Backend (nur localhost – gegen die Leo Cloud geht es absichtlich nicht)
//   --bots 100                    Anzahl Bots
//   --dauer 120                   Sekunden Hauptphase (nach dem Anlauf)
//   --anlauf 30                   Sekunden, in denen die Bots nach und nach dazukommen
//   --gruppe 25                   Bots pro Ort (wie eine Klasse); die Orte liegen 1 km auseinander.
//                                 --gruppe 1000 = alle auf einem Fleck (Schulhof, schlimmster Fall für "nearby")
//   --modus quiz|friendly|gemischt   Art der Battles (gemischt: 3/4 Quiz-Show, 1/4 Friendly)
//   --pause 10                    mittlere Sekunden, die ein Bot zwischen zwei Herausforderungen wartet
//   --out datei.json              Bericht als JSON (Standard: scripts/lasttest/ergebnisse/<Zeit>.json)
//
// Das Backend muss dem Test-Login vertrauen (X-Player-Id bzw. ?playerId= beim WebSocket), also im Profil
// "dev" oder "test" laufen (scripts/lasttest/backend-starten.sh). Ablauf und Auswertung: docs/PERFORMANCE.md

import fs from 'node:fs';
import path from 'node:path';

// ---------------------------------------------------------------- Optionen

const args = Object.fromEntries(process.argv.slice(2).reduce((acc, a, i, all) => {
  if (a.startsWith('--')) acc.push([a.slice(2), all[i + 1] && !all[i + 1].startsWith('--') ? all[i + 1] : 'true']);
  return acc;
}, []));
const BASE = (args.url ?? 'http://localhost:8090').replace(/\/$/, '');
const BOTS = Number(args.bots ?? 100);
const DURATION_S = Number(args.dauer ?? 120);
const RAMP_S = Number(args.anlauf ?? 30);
const GROUP = Number(args.gruppe ?? 25);
const MODE = args.modus ?? 'quiz';
const THINK_S = Number(args.pause ?? 10);
const RUN = Date.now().toString(36);
const OUT = args.out ?? path.join(path.dirname(new URL(import.meta.url).pathname), 'ergebnisse',
  `lasttest-${new Date().toISOString().slice(0, 19).replace(/[:T]/g, '-')}-${BOTS}bots.json`);

const host = new URL(BASE).hostname;
if (!['localhost', '127.0.0.1', '::1', '[::1]'].includes(host)) {
  console.error(`❌ Nur gegen ein lokales Test-Backend (localhost), nicht gegen ${host}.`);
  process.exit(1);
}
if (!['quiz', 'friendly', 'gemischt'].includes(MODE)) {
  console.error('❌ --modus muss quiz, friendly oder gemischt sein');
  process.exit(1);
}
const WS_URL = BASE.replace(/^http/, 'ws') + '/ws/game';

// Ausgangspunkt: Linz (wie die Testdaten im Harness)
const CENTER = { lat: 48.30, lon: 14.29 };
const QUIZ_REVEAL_MS = 3500; // GameSocket.DEFAULT_QUIZ_REVEAL
const QUIZ_INTRO_MS = 3000;  // GameSocket.DEFAULT_QUIZ_INTRO
const STUCK_MS = 120_000;    // länger darf ein Battle nicht dauern

// ---------------------------------------------------------------- Messwerte

const stats = {
  http: {},            // label -> { ms: [], ok, fail, codes: {} }
  wsConnectMs: [],
  wsConnectFail: 0,
  wsClosed: 0,
  wsErrors: {},        // Fehlermeldungen vom Server ("type":"error")
  requestMs: [],       // create-battle → battle-created
  acceptMs: [],        // ACCEPTED geschickt → battle-updated ACCEPTED
  roundCloseMs: [],    // beide haben geantwortet → quiz-round-result
  revealLateMs: [],    // Verspätung nach der 3,5-s-Auflösung (nächste Frage bzw. Ergebnis)
  introLateMs: [],     // Verspätung der ersten Frage nach dem 3-s-Intro
  battleMs: [],        // Annahme → Ergebnis
  requested: 0, accepted: 0, completed: 0, stuck: 0,
  rejected: {},        // Grund -> Anzahl
  outcomes: {},        // WIN / DRAW / CONFLICT
  timeline: [],
};

function http(label) {
  return stats.http[label] ??= { ms: [], ok: 0, fail: 0, codes: {} };
}

function pct(list, p) {
  if (!list.length) return null;
  const s = [...list].sort((a, b) => a - b);
  return Math.round(s[Math.min(s.length - 1, Math.floor((p / 100) * s.length))]);
}

function summary(list) {
  return { n: list.length, p50: pct(list, 50), p95: pct(list, 95), p99: pct(list, 99), max: list.length ? Math.round(Math.max(...list)) : null };
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const rand = (a, b) => a + Math.random() * (b - a);
const pick = (list) => list[Math.floor(Math.random() * list.length)];

async function call(label, method, url, playerId, body) {
  const t = performance.now();
  const h = http(label);
  try {
    const res = await fetch(BASE + url, {
      method,
      headers: { 'X-Player-Id': playerId, ...(body ? { 'Content-Type': 'application/json' } : {}) },
      body: body ? JSON.stringify(body) : undefined,
      signal: AbortSignal.timeout(15_000),
    });
    const text = await res.text();
    h.ms.push(performance.now() - t);
    h.codes[res.status] = (h.codes[res.status] ?? 0) + 1;
    if (res.ok) h.ok++; else h.fail++;
    return res.ok && text ? JSON.parse(text) : null;
  } catch (e) {
    h.fail++;
    const code = e.name === 'TimeoutError' ? 'timeout' : 'netz';
    h.codes[code] = (h.codes[code] ?? 0) + 1;
    return null;
  }
}

// ---------------------------------------------------------------- Bot

let friendlyChallengeIds = [];
let stopping = false;
const bots = [];

class Bot {
  constructor(i) {
    this.i = i;
    this.id = `lt-${RUN}-${i}`;
    this.name = `Bot${i}`;
    const group = Math.floor(i / GROUP);
    // Orte auf einem Gitter, je 1 km auseinander (außerhalb des 300-m-Radius von "nearby")
    const gx = group % 20, gy = Math.floor(group / 20);
    this.lat = CENTER.lat + gy * 0.009 + rand(-0.0004, 0.0004);
    this.lon = CENTER.lon + gx * 0.0135 + rand(-0.0006, 0.0006);
    this.nearby = [];
    this.state = 'idle';     // idle | asking | battle
    this.battle = null;      // { id, mode, acceptedAt, ... }
    this.timers = [];
  }

  async start() {
    await call('POST /api/players', 'POST', '/api/players', this.id, { name: this.name, latitude: this.lat, longitude: this.lon });
    await this.connect();
    this.every(4000, () => this.loadNearby());
    this.every(10_000, () => this.move());
    this.every(60_000, () => call('GET /api/chaos', 'GET', '/api/chaos', this.id));
    this.loop();
  }

  every(ms, fn) {
    const first = setTimeout(() => { fn(); this.timers.push(setInterval(fn, ms)); }, rand(0, ms));
    this.timers.push(first);
  }

  connect() {
    return new Promise((resolve) => {
      const t = performance.now();
      const ws = new WebSocket(`${WS_URL}?playerId=${encodeURIComponent(this.id)}`);
      this.ws = ws;
      let opened = false;
      ws.onopen = () => { opened = true; stats.wsConnectMs.push(performance.now() - t); resolve(); };
      ws.onerror = () => { if (!opened) { stats.wsConnectFail++; resolve(); } };
      ws.onclose = () => { if (opened && !stopping) stats.wsClosed++; };
      ws.onmessage = (m) => { try { this.onMessage(JSON.parse(m.data)); } catch { /* kein JSON */ } };
    });
  }

  send(obj) {
    if (this.ws?.readyState === WebSocket.OPEN) this.ws.send(JSON.stringify(obj));
  }

  async loadNearby() {
    const list = await call('GET /api/players/nearby', 'GET', `/api/players/nearby?latitude=${this.lat}&longitude=${this.lon}&radius=300`, this.id);
    if (Array.isArray(list)) this.nearby = list.map((p) => p.id).filter((id) => id?.startsWith(`lt-${RUN}-`));
  }

  async move() {
    this.lat += rand(-0.00004, 0.00004);
    this.lon += rand(-0.00006, 0.00006);
    await call('PUT /api/players/{id}', 'PUT', `/api/players/${this.id}`, this.id, { id: this.id, name: this.name, latitude: this.lat, longitude: this.lon });
  }

  /** Ab und zu jemanden aus der Nähe herausfordern. */
  async loop() {
    while (!stopping) {
      await sleep(rand(THINK_S * 500, THINK_S * 1500));
      if (stopping) break;
      if (this.state === 'battle' && Date.now() - this.battle.since > STUCK_MS) {
        stats.stuck++;
        this.reset();
      }
      if (this.state !== 'idle' || !this.nearby.length) continue;
      const mode = MODE === 'quiz' ? 'RANKED_KNOWLEDGE' : MODE === 'friendly' ? 'FRIENDLY' : (Math.random() < 0.75 ? 'RANKED_KNOWLEDGE' : 'FRIENDLY');
      const msg = { type: 'create-battle', fromId: this.id, toId: pick(this.nearby), mode };
      if (mode === 'FRIENDLY') {
        if (!friendlyChallengeIds.length) continue;
        msg.challengeId = pick(friendlyChallengeIds);
      }
      this.state = 'asking';
      this.lastMode = mode;
      this.pendingId = null;
      this.askedAt = performance.now();
      stats.requested++;
      this.send(msg);
      // Keine Antwort binnen 70 s (Anfrage läuft nach 60 s ab) → wieder frei
      const asked = this.askedAt;
      setTimeout(() => { if (this.state === 'asking' && this.askedAt === asked) this.reset(); }, 70_000);
    }
  }

  reset() {
    this.state = 'idle';
    this.battle = null;
  }

  onMessage(m) {
    switch (m.type) {
      case 'battle-created':
        if (this.state === 'asking') this.pendingId = m.battleId;
        if (this.askedAt) { stats.requestMs.push(performance.now() - this.askedAt); this.askedAt = null; }
        break;
      case 'battle-rejected':
        stats.rejected[m.reason ?? '?'] = (stats.rejected[m.reason ?? '?'] ?? 0) + 1;
        if (this.state === 'asking') this.reset();
        break;
      case 'battle-requested':
        if (m.toPlayerId === this.id && m.fromPlayerId !== this.id) {
          if (this.state === 'idle') {
            this.state = 'battle';
            this.battle = { id: m.battleId, mode: m.mode, since: Date.now() };
            setTimeout(() => {
              this.acceptSentAt = performance.now();
              this.send({ type: 'update-battle-status', battleId: m.battleId, status: 'ACCEPTED' });
            }, rand(500, 2000));
          } else {
            this.send({ type: 'update-battle-status', battleId: m.battleId, status: 'DECLINED' });
          }
        }
        break;
      case 'battle-updated':
        this.onStatus(m);
        break;
      case 'quiz-question':
        this.onQuestion(m);
        break;
      case 'quiz-opponent-answered':
        if (this.battle?.id === m.battleId) this.battle.opponentAt = performance.now();
        break;
      case 'quiz-round-result':
        this.onRoundResult(m);
        break;
      case 'battle-result':
        if (this.battle?.id === m.battleId) {
          if (this.battle.lastRevealAt) stats.revealLateMs.push(performance.now() - this.battle.lastRevealAt - QUIZ_REVEAL_MS);
          if (this.battle.acceptedAt) stats.battleMs.push(performance.now() - this.battle.acceptedAt);
          // jedes Battle nur einmal zählen (beim Herausforderer)
          if (this.battle.mine) {
            stats.completed++;
            stats.outcomes[m.outcome] = (stats.outcomes[m.outcome] ?? 0) + 1;
          }
          this.reset();
        }
        break;
      case 'error':
        stats.wsErrors[m.message ?? '?'] = (stats.wsErrors[m.message ?? '?'] ?? 0) + 1;
        break;
    }
  }

  onStatus(m) {
    const mine = this.state === 'asking' && m.battleId === this.pendingId && m.status === 'ACCEPTED';
    if (mine) {
      this.state = 'battle';
      this.battle = { id: m.battleId, mode: this.lastMode, since: Date.now(), mine: true };
      stats.accepted++;
    }
    if (this.state === 'asking' && m.battleId === this.pendingId && m.status !== 'ACCEPTED' && m.status !== 'REQUESTED') {
      this.reset();
      return;
    }
    if (this.battle?.id !== m.battleId) return;
    if (m.status === 'ACCEPTED') {
      this.battle.acceptedAt = performance.now();
      if (!mine && this.acceptSentAt) { stats.acceptMs.push(performance.now() - this.acceptSentAt); this.acceptSentAt = null; }
      if (this.battle.mode === 'FRIENDLY') {
        setTimeout(() => this.send({ type: 'friendly-finished', battleId: m.battleId }), rand(3000, 10_000));
      }
    } else if (['DECLINED', 'CANCELLED', 'EXPIRED', 'ABANDONED'].includes(m.status)) {
      this.reset();
    }
  }

  onQuestion(m) {
    if (this.battle?.id !== m.battleId) return;
    const now = performance.now();
    if (m.round === 1 && this.battle.acceptedAt) stats.introLateMs.push(now - this.battle.acceptedAt - QUIZ_INTRO_MS);
    else if (this.battle.lastRevealAt) stats.revealLateMs.push(now - this.battle.lastRevealAt - QUIZ_REVEAL_MS);
    this.battle.lastRevealAt = null;
    this.battle.answeredAt = null;
    this.battle.opponentAt = null;
    const round = m.round;
    setTimeout(() => {
      if (this.battle?.id !== m.battleId) return;
      this.battle.answeredAt = performance.now();
      this.send({ type: 'quiz-answer', battleId: m.battleId, round, answerIndex: Math.floor(Math.random() * 4) });
    }, rand(1000, 10_000));
  }

  onRoundResult(m) {
    if (this.battle?.id !== m.battleId) return;
    const now = performance.now();
    const b = this.battle;
    // Antwortzeit des Servers: beide haben geantwortet → Auflösung (nur messbar, wenn beide rechtzeitig waren)
    if (b.answeredAt && b.opponentAt) stats.roundCloseMs.push(now - Math.max(b.answeredAt, b.opponentAt));
    b.lastRevealAt = now;
  }

  stop() {
    this.timers.forEach((t) => { clearTimeout(t); clearInterval(t); });
    try { this.ws?.close(); } catch { /* egal */ }
  }
}

// ---------------------------------------------------------------- Ablauf

function line() {
  const running = bots.filter((b) => b.state === 'battle').length;
  const nb = http('GET /api/players/nearby').ms.slice(-400);
  const entry = {
    t: Math.round((Date.now() - startedAt) / 1000),
    bots: bots.length,
    online: bots.filter((b) => b.ws?.readyState === WebSocket.OPEN).length,
    inBattle: running,
    fertig: stats.completed,
    nearbyP95: pct(nb, 95),
    verspaetungP95: pct(stats.revealLateMs.slice(-200), 95),
  };
  stats.timeline.push(entry);
  console.log(`${String(entry.t).padStart(4)} s · ${entry.online}/${entry.bots} online · ${entry.inBattle} im Battle · ${entry.fertig} Battles fertig · nearby p95 ${entry.nearbyP95 ?? '–'} ms · Quiz-Verspätung p95 ${entry.verspaetungP95 ?? '–'} ms`);
}

let startedAt = Date.now();

async function main() {
  console.log(`Lasttest gegen ${BASE}: ${BOTS} Bots, ${GROUP} pro Ort, Modus ${MODE}, Anlauf ${RAMP_S} s, Dauer ${DURATION_S} s`);
  const health = await fetch(BASE + '/api/challenges/categories', { headers: { 'X-Player-Id': 'lt-check' } }).catch(() => null);
  if (!health?.ok) {
    console.error(`❌ Backend antwortet nicht (oder ohne Test-Login): ${BASE} – läuft es im Profil dev/test?`);
    process.exit(1);
  }
  if (MODE !== 'quiz') {
    const list = await call('GET /api/challenges/{kat}', 'GET', '/api/challenges/Fitness', 'lt-check');
    friendlyChallengeIds = Array.isArray(list) ? list.map((c) => c.id) : [];
  }

  startedAt = Date.now();
  const ticker = setInterval(line, 10_000);
  process.on('SIGINT', () => { console.log('\nAbgebrochen – Bericht mit dem bisherigen Stand'); finish(ticker); });
  for (let i = 0; i < BOTS; i++) {
    const bot = new Bot(i);
    bots.push(bot);
    bot.start();
    await sleep((RAMP_S * 1000) / BOTS);
  }
  console.log(`Alle ${BOTS} Bots gestartet – Hauptphase ${DURATION_S} s`);
  await sleep(DURATION_S * 1000);

  stopping = true;
  console.log('Hauptphase vorbei – laufende Battles dürfen noch 45 s fertig spielen');
  await sleep(45_000);
  finish(ticker);
}

function finish(ticker) {
  stopping = true;
  clearInterval(ticker);
  line();
  bots.forEach((b) => b.stop());

  const report = {
    am: new Date().toISOString(), url: BASE, bots: BOTS, gruppe: GROUP, modus: MODE, anlaufS: RAMP_S, dauerS: DURATION_S,
    http: Object.fromEntries(Object.entries(stats.http).map(([k, v]) => [k, { ...summary(v.ms), ok: v.ok, fehler: v.fail, codes: v.codes }])),
    websocket: { verbinden: summary(stats.wsConnectMs), fehlgeschlagen: stats.wsConnectFail, unerwartetGeschlossen: stats.wsClosed, serverFehler: stats.wsErrors },
    battles: {
      angefragt: stats.requested, angenommen: stats.accepted, fertig: stats.completed, haengengeblieben: stats.stuck,
      abgelehnt: stats.rejected, ergebnisse: stats.outcomes,
      anfrageAntwort: summary(stats.requestMs), annahmeAntwort: summary(stats.acceptMs),
      rundeAufloesen: summary(stats.roundCloseMs), introVerspaetung: summary(stats.introLateMs),
      aufloesungVerspaetung: summary(stats.revealLateMs), dauerAnnahmeBisErgebnis: summary(stats.battleMs),
    },
    verlauf: stats.timeline,
  };
  fs.mkdirSync(path.dirname(OUT), { recursive: true });
  fs.writeFileSync(OUT, JSON.stringify(report, null, 2));
  printReport(report);
  console.log(`\nBericht: ${OUT}`);
  process.exit(0);
}

function printReport(r) {
  const row = (name, s, extra = '') => console.log(`  ${name.padEnd(34)} ${String(s.n).padStart(7)}  p50 ${String(s.p50 ?? '–').padStart(6)}  p95 ${String(s.p95 ?? '–').padStart(6)}  p99 ${String(s.p99 ?? '–').padStart(6)}  max ${String(s.max ?? '–').padStart(6)} ms ${extra}`);
  console.log('\n=== Ergebnis ===');
  console.log('HTTP (Anzahl, Antwortzeiten):');
  for (const [k, v] of Object.entries(r.http)) row(k, v, v.fehler ? `· ${v.fehler} Fehler ${JSON.stringify(v.codes)}` : '');
  console.log('WebSocket:');
  row('Verbinden', r.websocket.verbinden, `· ${r.websocket.fehlgeschlagen} fehlgeschlagen, ${r.websocket.unerwartetGeschlossen} unerwartet zu`);
  if (Object.keys(r.websocket.serverFehler).length) console.log('  Fehler vom Server:', r.websocket.serverFehler);
  const b = r.battles;
  console.log(`Battles: ${b.angefragt} angefragt, ${b.angenommen} angenommen, ${b.fertig} fertig, ${b.haengengeblieben} hängengeblieben`);
  if (Object.keys(b.abgelehnt).length) console.log('  abgelehnt:', b.abgelehnt);
  console.log('  Ergebnisse:', b.ergebnisse);
  row('Anfrage → Bestätigung', b.anfrageAntwort);
  row('Annehmen → Bestätigung', b.annahmeAntwort);
  row('Beide geantwortet → Auflösung', b.rundeAufloesen);
  row('Verspätung erste Frage (nach 3 s)', b.introVerspaetung);
  row('Verspätung nach Auflösung (3,5 s)', b.aufloesungVerspaetung);
  row('Annahme → Ergebnis', b.dauerAnnahmeBisErgebnis);

  const httpAll = Object.values(r.http);
  const calls = httpAll.reduce((s, v) => s + v.ok + v.fehler, 0);
  const fails = httpAll.reduce((s, v) => s + v.fehler, 0);
  const checks = [
    ['HTTP-Fehlerquote unter 1 %', calls > 0 && fails / calls < 0.01, `${calls ? ((100 * fails) / calls).toFixed(2) : '–'} %`],
    ['nearby p95 unter 500 ms', (r.http['GET /api/players/nearby']?.p95 ?? Infinity) < 500, `${r.http['GET /api/players/nearby']?.p95 ?? '–'} ms`],
    ['alle WebSockets verbunden', r.websocket.fehlgeschlagen === 0 && r.websocket.unerwartetGeschlossen === 0, `${r.websocket.fehlgeschlagen} + ${r.websocket.unerwartetGeschlossen}`],
    ['Quiz-Verspätung p95 unter 1 s', (b.aufloesungVerspaetung.p95 ?? Infinity) < 1000, `${b.aufloesungVerspaetung.p95 ?? '–'} ms`],
    ['kein Battle hängengeblieben', b.haengengeblieben === 0, String(b.haengengeblieben)],
    ['Battles fertig gespielt', b.fertig > 0, String(b.fertig)],
  ];
  console.log('\nAmpel:');
  for (const [name, ok, value] of checks) console.log(`  ${ok ? '✅' : '❌'} ${name} (${value})`);
}

main().catch((e) => { console.error(e); process.exit(1); });
