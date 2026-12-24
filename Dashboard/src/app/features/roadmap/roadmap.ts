import { ChangeDetectorRef, Component, ElementRef, HostListener, OnInit, ViewChild } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, Router } from '@angular/router';
import { ChartSeries } from '../dashboard/charts';

export type Lane = 'JETZT' | 'NAECHSTES' | 'SPAETER' | 'ERLEDIGT';
type Priority = 'MUSS' | 'SOLL' | 'KANN';
type Tab = 'zeitstrahl' | 'board' | 'chronik' | 'docs';
export interface Task { title: string; done: boolean; tag?: string | null; issue?: number | null; }
export interface Story {
  id: number; ref: string | null; title: string; story: string | null; area: string | null; lane: Lane; priority: Priority;
  target: string | null; points: number; tasks: Task[]; tags: string[]; sprint: string | null;
  githubIssue: number | null; doneOn: string | null; updatedAt: string;
}
export type DocKind = 'ENTSCHEIDUNG' | 'ZUSAMMENFASSUNG' | 'PROTOKOLL' | 'ANLEITUNG' | 'SONSTIGES';
export interface Doc {
  id: number; title: string; kind: DocKind; tags: string[]; storyId: number | null; fileName: string | null;
  contentType: string | null; fileSize: number | null; excerpt: string | null; content: string | null;
  createdAt: string; updatedAt: string;
}
interface SyncResult {
  applied: boolean; newStories: number; movedToDone: number; tasksChecked: number; filled: number; newDocs: number;
  changes: string[];
}
/** Aus scripts/roadmap-commits.mjs: jeder Commit mit den Stories (ref), zu denen er gehört */
interface Commit { hash: string; date: string; author: string; message: string; stories: string[]; topic?: string; }
interface CommitData { github: string; commits: Commit[]; }
interface Section {
  key: string; badge: string; title: string; dates: string | null; stories: Story[]; points: number; tasks: number; commits: number;
}
interface Bar {
  s: Story; left: number; width: number; reach: number; row: number; inside: boolean; planned: boolean; from: string; to: string;
}
interface Swimlane { name: string; top: number; height: number; bars: Bar[]; }
interface Band { label: string; left: number; width: number; kind: 'sprint' | 'sommer' | 'testflight' | 'plan'; alt: boolean; }

export const GITHUB_ISSUES = 'https://github.com/htl-leo-itp-25-27-4-5BHITM/Challengr/issues/';

/** Feste Farben für die Bereiche der alten GitHub-Labels, sonst eine Farbe aus dem Namen. */
const TAG_COLORS: Record<string, string> = {
  swift: '#3987e5', webapp: '#d95926', backend: '#199e70', dashboard: '#8a7fc4',
  github: '#9a8b93', orga: '#9a8b93', konzept: '#b3a6ad',
};
const PALETTE = ['#3987e5', '#d95926', '#199e70', '#8a7fc4', '#e0874a', '#4fb985', '#c6669c', '#4fa3b8', '#c09a45'];
export function tagColor(tag: string): string {
  const key = tag.toLowerCase();
  if (TAG_COLORS[key]) return TAG_COLORS[key];
  let h = 0;
  for (const ch of key) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  return PALETTE[h % PALETTE.length];
}

export function sameTag(a: string, b: string): boolean { return a.toLowerCase() === b.toLowerCase(); }

const TASK_TAG_ORDER = ['Swift', 'WebApp', 'Backend', 'Dashboard', 'Konzept', 'Orga'];
const MONTHS = ['Jänner', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'];
const MONTHS_SHORT = ['Jän', 'Feb', 'Mär', 'Apr', 'Mai', 'Jun', 'Jul', 'Aug', 'Sep', 'Okt', 'Nov', 'Dez'];
const AREA_ORDER = ['App', 'WebApp', 'Backend', 'Dashboard', 'Betrieb', 'Qualität', 'Inhalte'];

/** Tage seit 1970 (UTC) – damit rechnet der Zeitstrahl */
function dayOf(iso: string): number { return Math.floor(Date.UTC(+iso.slice(0, 4), +iso.slice(5, 7) - 1, +iso.slice(8, 10)) / 864e5); }
function isoOf(day: number): string { return new Date(day * 864e5).toISOString().slice(0, 10); }

/** „Sprint 3 · 19.11.–03.12.2025“ → Anfang und Ende */
function sprintRange(label: string | null): { nr: number; start: number; end: number } | null {
  const m = label?.match(/Sprint (\d+) · (\d\d)\.(\d\d)\.(\d{4})?–(\d\d)\.(\d\d)\.(\d{4})/);
  if (!m) return null;
  const [, nr, d, mo, y, ed, emo, ey] = m;
  const year = y ?? String(+mo > +emo ? +ey - 1 : +ey);
  return { nr: +nr, start: dayOf(`${year}-${mo}-${d}`), end: dayOf(`${ey}-${emo}-${ed}`) };
}

/** Meilensteine auf dem Zeitstrahl */
const MILESTONES = [
  { date: '2025-10-15', label: 'Projektstart' },
  { date: '2026-06-10', label: 'Schuljahresende' },
  { date: '2026-10-13', label: 'TestFlight öffentlich' },
  { date: '2027-01-31', label: 'Start App Store' },
  { date: '2027-02-07', label: 'Start Play Store' },
];

/** Roadmap: Zeitstrahl, Board (Jetzt / Als Nächstes / Später / Erledigt), Chronik nach Sprints und Dokumente. */
@Component({
  selector: 'app-roadmap',
  standalone: false,
  templateUrl: './roadmap.html',
  styleUrls: ['../admin-tools.css', './roadmap-shared.css', './roadmap.css', './roadmap-timeline.css'],
})
export class Roadmap implements OnInit {
  readonly lanes: { id: Lane; label: string; hint: string }[] = [
    { id: 'JETZT', label: 'Jetzt', hint: 'wird gerade gebaut' },
    { id: 'NAECHSTES', label: 'Als Nächstes', hint: 'kommt danach' },
    { id: 'SPAETER', label: 'Später', hint: 'Ideen und Pläne' },
    { id: 'ERLEDIGT', label: 'Erledigt', hint: 'fertig' },
  ];
  readonly overviewOrder: Lane[] = ['ERLEDIGT', 'JETZT', 'NAECHSTES', 'SPAETER'];
  readonly priorities: Priority[] = ['MUSS', 'SOLL', 'KANN'];
  readonly areaSuggestions = AREA_ORDER;
  readonly taskTagSuggestions = TASK_TAG_ORDER;
  readonly doneOnBoard = 8;
  readonly github = GITHUB_ISSUES;
  readonly tagColor = tagColor;
  readonly zooms = [{ label: 'Weit', ppd: 1.7 }, { label: 'Normal', ppd: 2.8 }, { label: 'Nah', ppd: 4.6 }];

  tab: Tab = 'zeitstrahl';
  stories: Story[] = [];
  docs: Doc[] = [];
  loaded = false;
  error: string | null = null;
  msg: string | null = null;
  busy = false;

  // Filter
  private _q = '';
  private _tag = '';
  private _area = '';
  showFilters = false;

  // abgeleitet (rebuild)
  shown: Story[] = [];
  byLane: Record<Lane, Story[]> = { JETZT: [], NAECHSTES: [], SPAETER: [], ERLEDIGT: [] };
  sections: Section[] = [];
  newestFirst = true;
  chartLabels: string[] = [];
  chartSeries: ChartSeries[] = [];
  tagCloud: { tag: string; count: number }[] = [];
  areas: string[] = [];
  totals = { stories: 0, finished: 0, tasks: 0, tasksDone: 0, openPoints: 0, donePoints: 0, commits: 0 };

  // Commits je Story (über ref)
  commitsBase = '';
  private commitsByRef = new Map<string, Commit[]>();
  showAllCommits = false;

  // Zeitstrahl
  @ViewChild('tl') tlRef?: ElementRef<HTMLElement>;
  ppd = 2.8;
  tlWidth = 0;
  tlHeight = 0;
  todayX = 0;
  swimlanes: Swimlane[] = [];
  months: { left: number; label: string; year: string | null }[] = [];
  bands: Band[] = [];
  milestones: { left: number; label: string; top: number }[] = [];
  todayTop = 0;
  /** Höhe des Streifens für Meilensteine und „Heute“ */
  msHeight = 24;
  private t0 = dayOf('2025-10-01');
  private drag: { x: number; left: number; moved: boolean } | null = null;

  // Seitenleiste
  selected: Story | null = null;
  editing: 'new' | number | null = null;
  form = this.empty();
  tagDraft = '';
  confirmDelete = false;
  openDocId: number | null = null;

  sync: SyncResult | null = null;

  constructor(private http: HttpClient, private cd: ChangeDetectorRef, private route: ActivatedRoute, private router: Router) {}

  ngOnInit(): void {
    const t = this.route.snapshot.queryParamMap.get('tab');
    // Handy: Der Zeitstrahl ist dort zu schmal, darum mit dem Board anfangen
    if (!t && typeof window !== 'undefined' && window.innerWidth <= 760) this.tab = 'board';
    if (t === 'zeitstrahl' || t === 'board' || t === 'chronik' || t === 'docs') this.tab = t;
    this.load();
    this.loadDocs();
    this.loadCommits();
  }

  get q(): string { return this._q; }
  set q(v: string) { this._q = v; this.rebuild(); }
  get tag(): string { return this._tag; }
  set tag(v: string) { this._tag = v; this.rebuild(); }
  get area(): string { return this._area; }
  set area(v: string) { this._area = v; this.rebuild(); }
  get filterCount(): number { return (this.tag ? 1 : 0) + (this.area ? 1 : 0); }

  setTab(t: Tab): void {
    this.tab = t;
    this.router.navigate([], { relativeTo: this.route, queryParams: { tab: t }, replaceUrl: true });
    if (t === 'zeitstrahl') this.scrollToToday();
  }

  toggleTag(t: string): void { this.tag = this.tag && sameTag(this.tag, t) ? '' : t; }
  resetFilters(): void { this._q = ''; this._tag = ''; this._area = ''; this.rebuild(); }

  load(): void {
    this.http.get<Story[]>('/api/admin/roadmap').subscribe({
      next: (s) => {
        const first = !this.loaded;
        this.stories = s; this.loaded = true; this.error = null;
        if (this.selected) this.selected = s.find((x) => x.id === this.selected!.id) ?? null;
        this.rebuild();
        if (first && this.tab === 'zeitstrahl') this.scrollToToday();
      },
      error: () => { this.error = 'Roadmap konnte nicht geladen werden.'; this.cd.markForCheck(); },
    });
  }

  loadDocs(): void {
    this.http.get<Doc[]>('/api/admin/roadmap/docs').subscribe({
      next: (d) => { this.docs = d; this.rebuild(); },
      error: () => { this.docs = []; this.cd.markForCheck(); },
    });
  }

  loadCommits(): void {
    this.http.get<CommitData>('/api/admin/roadmap/commits').subscribe({
      next: (d) => {
        this.commitsBase = d.github;
        this.commitsByRef.clear();
        for (const c of d.commits) for (const r of c.stories) this.commitsByRef.set(r, [...(this.commitsByRef.get(r) ?? []), c]);
        for (const list of this.commitsByRef.values()) list.sort((a, b) => b.date.localeCompare(a.date));
        this.rebuild();
      },
      error: () => { this.commitsByRef.clear(); this.cd.markForCheck(); },
    });
  }

  // ---------- Filter und abgeleitete Listen ----------

  matches(s: Story): boolean {
    if (this.area && s.area !== this.area) return false;
    if (this.tag && !s.tags.some((t) => sameTag(t, this.tag)) && !s.tasks.some((t) => t.tag && sameTag(t.tag, this.tag))) return false;
    const q = this.q.trim().toLowerCase();
    if (!q) return true;
    const hay = [s.title, s.story ?? '', s.sprint ?? '', s.githubIssue ? '#' + s.githubIssue : '', ...s.tags,
      ...s.tasks.map((t) => t.title + (t.issue ? ' #' + t.issue : '')), ...this.commitsOf(s).map((c) => c.hash + ' ' + c.message)];
    return hay.some((x) => x.toLowerCase().includes(q));
  }

  private rebuild(): void {
    this.shown = this.stories.filter((s) => this.matches(s));
    for (const l of this.lanes) this.byLane[l.id] = this.shown.filter((s) => s.lane === l.id);

    const tasks = this.shown.flatMap((s) => s.tasks);
    this.totals = {
      stories: this.shown.length,
      finished: this.byLane.ERLEDIGT.length,
      tasks: tasks.length,
      tasksDone: tasks.filter((t) => t.done).length,
      openPoints: this.shown.filter((s) => s.lane !== 'ERLEDIGT').reduce((n, s) => n + s.points, 0),
      donePoints: this.byLane.ERLEDIGT.reduce((n, s) => n + s.points, 0),
      commits: new Set(this.shown.flatMap((s) => this.commitsOf(s).map((c) => c.hash))).size,
    };

    const counts = new Map<string, { tag: string; count: number }>();
    const add = (t: string) => {
      const k = t.toLowerCase();
      const e = counts.get(k) ?? { tag: t, count: 0 };
      e.count++;
      counts.set(k, e);
    };
    for (const s of this.stories) {
      s.tags.forEach(add);
      new Set(s.tasks.map((t) => t.tag).filter((t): t is string => !!t)).forEach(add);
    }
    this.docs.forEach((d) => d.tags.forEach(add));
    this.tagCloud = [...counts.values()].sort((a, b) => b.count - a.count || a.tag.localeCompare(b.tag));
    this.areas = [...new Set(this.stories.map((s) => s.area).filter((a): a is string => !!a))]
      .sort((a, b) => this.areaRank(a) - this.areaRank(b));

    this.buildSections();
    this.buildTimeline();
    this.cd.markForCheck();
  }

  private areaRank(a: string): number { const i = AREA_ORDER.indexOf(a); return i < 0 ? 50 : i; }

  private buildSections(): void {
    const groups = new Map<string, Section & { sortKey: string }>();
    for (const s of this.byLane.ERLEDIGT) {
      let key: string, title: string, badge: string, dates: string | null = null;
      if (s.sprint) {
        key = s.sprint;
        [title, dates] = s.sprint.includes(' · ') ? s.sprint.split(' · ') : [s.sprint, null];
        badge = title.replace(/^Sprint /, 'S');
      } else if (s.doneOn) {
        key = s.doneOn.slice(0, 7);
        title = `${MONTHS[+key.slice(5, 7) - 1]} ${key.slice(0, 4)}`;
        badge = MONTHS_SHORT[+key.slice(5, 7) - 1];
      } else {
        key = 'ohne'; title = 'Ohne Datum'; badge = '–';
      }
      const g = groups.get(key) ?? { key, badge, title, dates, stories: [], points: 0, tasks: 0, commits: 0, sortKey: '9999' };
      g.stories.push(s);
      g.points += s.points;
      g.tasks += s.tasks.length;
      g.commits += this.commitsOf(s).length;
      if (s.doneOn && s.doneOn < g.sortKey) g.sortKey = s.doneOn;
      const r = sprintRange(s.sprint);
      if (r && isoOf(r.start) < g.sortKey) g.sortKey = isoOf(r.start);
      groups.set(key, g);
    }
    const chrono = [...groups.values()].sort((a, b) => a.sortKey.localeCompare(b.sortKey));
    for (const g of chrono) g.stories.sort((a, b) => (a.doneOn ?? '').localeCompare(b.doneOn ?? '') || a.id - b.id);

    // Diagramm: erledigte Unterpunkte je Abschnitt nach Bereich
    this.chartLabels = chrono.map((g) => (/^S\d/.test(g.badge) ? g.badge : `${g.badge} ${g.title.slice(-2)}`));
    const cols: { name: string; color: string; test: (t: Task) => boolean }[] = [
      { name: 'Swift', color: 'var(--series-1)', test: (t) => t.tag === 'Swift' },
      { name: 'WebApp', color: 'var(--series-2)', test: (t) => t.tag === 'WebApp' },
      { name: 'Backend', color: 'var(--series-3)', test: (t) => t.tag === 'Backend' },
      { name: 'Dashboard', color: 'var(--series-4)', test: (t) => t.tag === 'Dashboard' },
      { name: 'Sonstiges', color: 'var(--text-3)', test: (t) => !['Swift', 'WebApp', 'Backend', 'Dashboard'].includes(t.tag ?? '') },
    ];
    this.chartSeries = cols.map((c) => ({
      name: c.name, color: c.color,
      values: chrono.map((g) => g.stories.reduce((n, s) => n + s.tasks.filter((t) => t.done && c.test(t)).length, 0)),
    })).filter((c) => c.values.some((v) => v > 0));

    this.sections = this.newestFirst ? [...chrono].reverse() : chrono;
  }

  flipOrder(): void { this.newestFirst = !this.newestFirst; this.buildSections(); }

  // ---------- Zeitstrahl ----------

  get today(): number {
    const d = new Date();
    return Math.floor(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 864e5);
  }

  /** Ende eines Zeitpunkts in Worten: „Dezember“ → Monatsende (nächstes Vorkommen), „2027“ → Mitte 2027, sonst null */
  private targetEnd(target: string | null): number | null {
    if (!target) return null;
    const low = target.toLowerCase();
    const now = new Date();
    let m = MONTHS.findIndex((x) => low.includes(x.toLowerCase()));
    if (m < 0 && low.includes('januar')) m = 0;
    if (m >= 0) {
      const y = m < now.getMonth() ? now.getFullYear() + 1 : now.getFullYear();
      return Math.floor(Date.UTC(y, m + 1, 0) / 864e5);
    }
    const yr = low.match(/20\d\d/);
    return yr ? dayOf(`${yr[0]}-06-30`) : null;
  }

  /** Von–bis eines Balkens: Sprint-Stories über den Sprint, andere erledigte vom ersten Commit bis „erledigt am“,
   *  offene ab heute (Jetzt), in 3 Wochen (Als Nächstes) oder in 2 Monaten (Später), Länge aus Zeitpunkt oder Story Points */
  private span(s: Story): { start: number; end: number; planned: boolean } {
    const today = this.today;
    const cs = this.commitsOf(s);
    const firstCommit = cs.length ? dayOf(cs[cs.length - 1].date) : null;
    const lastCommit = cs.length ? dayOf(cs[0].date) : null;
    if (s.lane === 'ERLEDIGT') {
      const r = sprintRange(s.sprint);
      if (r) return { start: r.start, end: r.end, planned: false };
      const end = s.doneOn ? dayOf(s.doneOn) : lastCommit ?? today;
      const start = firstCommit !== null ? Math.max(Math.min(firstCommit, end - 2), end - 60) : end - 6;
      return { start, end: Math.max(end, start + 2), planned: false };
    }
    let start = today + (s.lane === 'JETZT' ? 0 : s.lane === 'NAECHSTES' ? 21 : 60);
    if (s.lane === 'JETZT' && firstCommit !== null) start = Math.max(Math.min(firstCommit, today), today - 45);
    const tEnd = this.targetEnd(s.target);
    let end = tEnd !== null && tEnd > start + 7 ? tEnd : start + Math.max(14, (s.points || 3) * (s.lane === 'SPAETER' ? 5 : 3));
    if (s.lane === 'SPAETER' && end - start > 180) start = end - 120;
    if (s.lane === 'JETZT' && end < today + 7) end = today + 7;
    return { start, end, planned: true };
  }

  private buildTimeline(): void {
    const ppd = this.ppd, t0 = this.t0, today = this.today;
    const lanes = new Map<string, Bar[]>();
    let maxDay = today + 120;
    for (const s of this.shown) {
      const { start, end, planned } = this.span(s);
      const left = (start - t0) * ppd;
      const width = Math.max(10, (end - start) * ppd);
      const label = s.title.length * 6.6 + 46;
      const inside = width >= label;
      const bar: Bar = { s, left, width, reach: left + (inside ? width : width + label - 14), row: 0, inside, planned,
                         from: isoOf(start), to: isoOf(end) };
      maxDay = Math.max(maxDay, Math.ceil(bar.reach / ppd) + t0 + 10);
      const name = s.area ?? 'Ohne Bereich';
      lanes.set(name, [...(lanes.get(name) ?? []), bar]);
    }

    const ROW = 30, PAD = 10;
    this.todayX = (today - t0) * ppd;
    this.layoutMilestones();
    let top = this.msHeight;
    this.swimlanes = [...lanes.entries()]
      .sort((a, b) => this.areaRank(a[0]) - this.areaRank(b[0]) || a[0].localeCompare(b[0]))
      .map(([name, bars]) => {
        bars.sort((a, b) => a.left - b.left);
        const rowEnds: number[] = [];
        for (const b of bars) {
          let r = rowEnds.findIndex((e) => e + 10 <= b.left);
          if (r < 0) { r = rowEnds.length; rowEnds.push(0); }
          rowEnds[r] = b.reach;
          b.row = r;
        }
        const lane: Swimlane = { name, top, height: Math.max(1, rowEnds.length) * ROW + PAD * 2, bars };
        top += lane.height;
        return lane;
      });

    this.tlWidth = (maxDay - t0) * ppd;
    this.tlHeight = top;

    // Monate
    this.months = [];
    const d0 = new Date(t0 * 864e5);
    for (let y = d0.getUTCFullYear(), m = d0.getUTCMonth(); ; m++) {
      if (m > 11) { m = 0; y++; }
      const day = Math.floor(Date.UTC(y, m, 1) / 864e5);
      if (day > maxDay) break;
      this.months.push({ left: (day - t0) * ppd, label: MONTHS_SHORT[m], year: m === 0 || this.months.length === 0 ? (ppd < 2.3 ? '’' + String(y).slice(2) : String(y)) : null });
    }

    // Abschnitte: Sprints, Sommer, TestFlight-Phase, Geplant
    const sprints = new Map<number, { start: number; end: number }>();
    for (const s of this.stories) { const r = sprintRange(s.sprint); if (r) sprints.set(r.nr, r); }
    const sorted = [...sprints.entries()].sort((a, b) => a[0] - b[0]);
    this.bands = sorted.map(([nr, r], i) => ({ label: 'S' + nr, left: (r.start - t0) * ppd, width: (r.end - r.start) * ppd,
                                                kind: 'sprint' as const, alt: i % 2 === 1 }));
    const lastSprint = sorted.length ? sorted[sorted.length - 1][1].end : dayOf('2026-06-10');
    const tf = dayOf('2026-10-09');
    this.bands.push({ label: 'Sommer · neuer Look', left: (lastSprint - t0) * ppd, width: (tf - lastSprint) * ppd, kind: 'sommer', alt: false });
    this.bands.push({ label: 'TestFlight', left: (tf - t0) * ppd, width: (today - tf) * ppd, kind: 'testflight', alt: false });
    this.bands.push({ label: 'Geplant', left: (today - t0) * ppd, width: (maxDay - today) * ppd, kind: 'plan', alt: false });
  }

  /** Meilensteine und „Heute“ auf Zeilen verteilen: Wer in ein Schild davor laufen würde, rückt eine Zeile
      tiefer. Jede Linie beginnt erst in ihrer Zeile und läuft so durch kein fremdes Schild. */
  private layoutMilestones(): void {
    const ROW = 24, GAP = 8, TODAY_HALF = 26;
    const items = [
      ...MILESTONES.map((m) => {
        const x = (dayOf(m.date) - this.t0) * this.ppd;
        return { x, from: x - 5, to: x + 24 + m.label.length * 6.2, label: m.label, today: false };
      }),
      { x: this.todayX, from: this.todayX - TODAY_HALF, to: this.todayX + TODAY_HALF, label: 'Heute', today: true },
    ].sort((a, b) => a.x - b.x);
    const ends: number[] = []; // je Zeile: wo das letzte Schild aufhört
    this.milestones = [];
    for (const i of items) {
      let row = ends.length;
      while (row > 0 && ends[row - 1] + GAP <= i.from) row--;
      ends[row] = i.to;
      if (i.today) this.todayTop = row * ROW;
      else this.milestones.push({ left: i.x, label: i.label, top: row * ROW });
    }
    this.msHeight = ends.length * ROW;
  }

  setZoom(ppd: number): void {
    const el = this.tlRef?.nativeElement;
    const centerDay = el ? (el.scrollLeft + el.clientWidth / 2) / this.ppd : null;
    this.ppd = ppd;
    this.buildTimeline();
    this.cd.markForCheck();
    if (el && centerDay !== null) setTimeout(() => { el.scrollLeft = centerDay * ppd - el.clientWidth / 2; });
  }

  scrollToToday(): void {
    setTimeout(() => {
      const el = this.tlRef?.nativeElement;
      if (el) el.scrollLeft = Math.max(0, this.todayX - el.clientWidth * 0.62);
    }, 30);
  }

  /** Ziehen mit der Maus verschiebt den Zeitstrahl (Klicks auf Balken bleiben Klicks) */
  dragStart(e: PointerEvent): void {
    if (e.button !== 0 || (e.target as HTMLElement).closest('.tl-bar')) return;
    const el = this.tlRef?.nativeElement;
    if (el) this.drag = { x: e.clientX, left: el.scrollLeft, moved: false };
  }

  @HostListener('document:pointermove', ['$event'])
  dragMove(e: PointerEvent): void {
    const el = this.tlRef?.nativeElement;
    if (!this.drag || !el) return;
    const dx = e.clientX - this.drag.x;
    if (Math.abs(dx) > 3) this.drag.moved = true;
    el.scrollLeft = this.drag.left - dx;
  }

  @HostListener('document:pointerup')
  dragEnd(): void { this.drag = null; }

  barTitle(b: Bar): string {
    return `${b.s.title}\n${this.laneLabel(b.s.lane)} · ${this.date(b.from)} – ${this.date(b.to)}${b.planned ? ' (geplant)' : ''}`;
  }

  // ---------- kleine Helfer fürs Template ----------

  commitsOf(s: Story): Commit[] { return s.ref ? this.commitsByRef.get(s.ref) ?? [] : []; }
  done(s: Story): number { return s.tasks.filter((t) => t.done).length; }
  progress(s: Story): number { return s.tasks.length ? this.done(s) / s.tasks.length : 0; }
  pct(done: number, total: number): number { return total ? Math.round((done / total) * 100) : 0; }
  lanePoints(l: Lane): number { return this.byLane[l].reduce((n, s) => n + s.points, 0); }
  laneShare(l: Lane): number { return this.totals.stories ? (this.byLane[l].length / this.totals.stories) * 100 : 0; }
  laneLabel(l: Lane): string { return this.lanes.find((x) => x.id === l)?.label ?? l; }
  docsFor(s: Story): Doc[] { return this.docs.filter((d) => d.storyId === s.id); }
  sprintShort(s: Story): string | null { return s.sprint ? s.sprint.split(' · ')[0] : null; }
  initials(name: string): string { return name.split(/\s+/).map((p) => p[0]).join('').slice(0, 2).toUpperCase(); }
  /** stroke-dasharray für den Fortschrittsring (r = 15.5) */
  ring(p: number): string { const c = 2 * Math.PI * 15.5; return `${(p / 100) * c} ${c}`; }

  date(iso: string | null): string {
    if (!iso) return '';
    const [y, m, d] = iso.slice(0, 10).split('-');
    return `${d}.${m}.${y}`;
  }

  shortDate(iso: string): string {
    const [y, m, d] = iso.slice(0, 10).split('-');
    return `${+d}. ${MONTHS_SHORT[+m - 1]} ${y.slice(2)}`;
  }

  /** Unterpunkte nach Bereich gruppiert, mit dem Index in s.tasks (zum Abhaken) */
  taskGroups(s: Story): { tag: string; items: { t: Task; i: number }[]; done: number }[] {
    const map = new Map<string, { t: Task; i: number }[]>();
    s.tasks.forEach((t, i) => {
      const k = t.tag ?? '';
      map.set(k, [...(map.get(k) ?? []), { t, i }]);
    });
    const rank = (k: string) => (k === '' ? 99 : TASK_TAG_ORDER.indexOf(k) < 0 ? 50 : TASK_TAG_ORDER.indexOf(k));
    return [...map.entries()].sort((a, b) => rank(a[0]) - rank(b[0]))
      .map(([tag, items]) => ({ tag, items, done: items.filter((x) => x.t.done).length }));
  }

  // ---------- Seitenleiste: ansehen, abhaken, verschieben ----------

  openStory(s: Story): void {
    if (this.drag?.moved) return;
    this.selected = s; this.editing = null; this.confirmDelete = false; this.msg = null; this.showAllCommits = false;
  }
  close(): void { this.selected = null; this.editing = null; this.confirmDelete = false; }

  @HostListener('document:keydown.escape')
  onEscape(): void { if (this.selected || this.editing !== null) this.close(); }

  check(s: Story, i: number): void {
    const done = !s.tasks[i].done;
    s.tasks[i].done = done;
    this.rebuild();
    this.http.put<Story>(`/api/admin/roadmap/${s.id}/tasks/${i}`, { done }).subscribe({
      next: (u) => this.replace(u),
      error: () => { s.tasks[i].done = !done; this.msg = 'Abhaken fehlgeschlagen.'; this.rebuild(); },
    });
  }

  moveTo(s: Story, lane: Lane): void {
    if (s.lane === lane) return;
    this.http.put<Story>(`/api/admin/roadmap/${s.id}/lane`, { lane }).subscribe({
      next: (u) => this.replace(u),
      error: () => { this.msg = 'Verschieben fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  remove(s: Story): void {
    this.http.delete(`/api/admin/roadmap/${s.id}`).subscribe({
      next: () => { this.close(); this.msg = `„${s.title}“ gelöscht.`; this.load(); this.loadDocs(); },
      error: () => { this.msg = 'Löschen fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  openDoc(d: Doc): void { this.close(); this.openDocId = d.id; this.setTab('docs'); }

  private replace(u: Story): void {
    this.stories = this.stories.map((s) => (s.id === u.id ? u : s));
    if (this.selected?.id === u.id) this.selected = u;
    this.rebuild();
  }

  // ---------- Bearbeiten ----------

  empty(lane: Lane = 'NAECHSTES') {
    return { title: '', story: '', area: '', lane, priority: 'SOLL' as Priority, target: '', points: 0, sprint: '',
             githubIssue: null as number | null, tags: [] as string[], tasks: [{ title: '', done: false }] as Task[] };
  }

  newStory(lane: Lane = 'NAECHSTES'): void {
    this.selected = null; this.editing = 'new'; this.form = this.empty(lane); this.tagDraft = ''; this.msg = null;
    if (this.tag) this.form.tags = [this.tag];
  }

  edit(s: Story): void {
    this.editing = s.id;
    this.form = { title: s.title, story: s.story ?? '', area: s.area ?? '', lane: s.lane, priority: s.priority,
                  target: s.target ?? '', points: s.points, sprint: s.sprint ?? '', githubIssue: s.githubIssue,
                  tags: [...s.tags], tasks: s.tasks.map((t) => ({ ...t })) };
    this.tagDraft = ''; this.msg = null;
  }

  addTag(): void {
    const t = this.tagDraft.replace(/,/g, '').trim();
    if (t && !this.form.tags.some((x) => sameTag(x, t)) && this.form.tags.length < 12) this.form.tags.push(t.slice(0, 24));
    this.tagDraft = '';
  }

  tagKey(e: KeyboardEvent): void {
    if (e.key === 'Enter' || e.key === ',') { e.preventDefault(); this.addTag(); }
    else if (e.key === 'Backspace' && !this.tagDraft) this.form.tags.pop();
  }

  addTask(): void { if (this.form.tasks.length < 40) this.form.tasks.push({ title: '', done: false }); }
  removeTask(i: number): void { this.form.tasks.splice(i, 1); }

  save(): void {
    if (this.busy) return;
    this.addTag();
    this.busy = true;
    const body = { ...this.form, githubIssue: this.form.githubIssue || null,
                   doneOn: this.editing !== 'new' ? this.selected?.doneOn ?? null : null };
    const req = this.editing === 'new'
      ? this.http.post<Story>('/api/admin/roadmap', body)
      : this.http.put<Story>(`/api/admin/roadmap/${this.editing}`, body);
    req.subscribe({
      next: (s) => {
        this.busy = false; this.editing = null; this.msg = null;
        this.stories = this.stories.some((x) => x.id === s.id) ? this.stories.map((x) => (x.id === s.id ? s : x)) : [...this.stories, s];
        this.selected = s;
        this.load();
      },
      error: (e) => { this.busy = false; this.msg = e?.error?.message ?? e?.error ?? 'Speichern fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  cancelEdit(): void {
    if (this.editing === 'new') this.close();
    else this.editing = null;
  }

  // ---------- Abgleichen mit dem Repo ----------

  previewSync(): void {
    this.busy = true; this.msg = null;
    this.http.post<SyncResult>('/api/admin/roadmap/sync?dryRun=true', {}).subscribe({
      next: (r) => {
        this.busy = false;
        if (r.changes.length === 0) { this.sync = null; this.msg = 'Alles auf dem Stand des Repos – nichts abzugleichen.'; }
        else this.sync = r;
        this.cd.markForCheck();
      },
      error: (e) => { this.busy = false; this.msg = e?.error?.message ?? 'Abgleich fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  applySync(): void {
    this.busy = true;
    this.http.post<SyncResult>('/api/admin/roadmap/sync', {}).subscribe({
      next: (r) => {
        this.busy = false; this.sync = null;
        const parts = [r.newStories && `${r.newStories} neue Stories`, r.movedToDone && `${r.movedToDone} nach Erledigt`,
          r.tasksChecked && `${r.tasksChecked} Unterpunkte abgehakt`, r.filled && `${r.filled} ergänzt`, r.newDocs && `${r.newDocs} Dokumente`];
        this.msg = 'Übernommen: ' + parts.filter(Boolean).join(', ') + '.';
        this.load(); this.loadDocs();
      },
      error: (e) => { this.busy = false; this.msg = e?.error?.message ?? 'Abgleich fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }
}
