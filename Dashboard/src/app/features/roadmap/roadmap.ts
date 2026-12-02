import { ChangeDetectorRef, Component, HostListener, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, Router } from '@angular/router';
import { ChartSeries } from '../dashboard/charts';

export type Lane = 'JETZT' | 'NAECHSTES' | 'SPAETER' | 'ERLEDIGT';
type Priority = 'MUSS' | 'SOLL' | 'KANN';
type Tab = 'board' | 'verlauf' | 'docs';
export interface Task { title: string; done: boolean; tag?: string | null; issue?: number | null; }
export interface Story {
  id: number; title: string; story: string | null; area: string | null; lane: Lane; priority: Priority;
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
interface Section { key: string; title: string; dates: string | null; stories: Story[]; points: number; tasks: number; }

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

/** Roadmap: Board (Jetzt / Als Nächstes / Später / Erledigt), Verlauf nach Sprints und Dokumente. */
@Component({
  selector: 'app-roadmap',
  standalone: false,
  templateUrl: './roadmap.html',
  styleUrls: ['../admin-tools.css', './roadmap-shared.css', './roadmap.css'],
})
export class Roadmap implements OnInit {
  readonly lanes: { id: Lane; label: string; hint: string }[] = [
    { id: 'JETZT', label: 'Jetzt', hint: 'wird gerade gebaut' },
    { id: 'NAECHSTES', label: 'Als Nächstes', hint: 'kommt danach' },
    { id: 'SPAETER', label: 'Später', hint: 'Ideen und Pläne' },
    { id: 'ERLEDIGT', label: 'Erledigt', hint: 'fertig' },
  ];
  readonly priorities: Priority[] = ['MUSS', 'SOLL', 'KANN'];
  readonly areaSuggestions = ['App', 'Backend', 'Dashboard', 'Betrieb', 'Qualität', 'Inhalte'];
  readonly taskTagSuggestions = TASK_TAG_ORDER;
  readonly doneOnBoard = 6;
  readonly github = GITHUB_ISSUES;
  readonly tagColor = tagColor;

  tab: Tab = 'board';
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
  showAllTags = false;

  // abgeleitet (rebuild)
  shown: Story[] = [];
  byLane: Record<Lane, Story[]> = { JETZT: [], NAECHSTES: [], SPAETER: [], ERLEDIGT: [] };
  sections: Section[] = [];
  newestFirst = true;
  chartLabels: string[] = [];
  chartSeries: ChartSeries[] = [];
  tagCloud: { tag: string; count: number }[] = [];
  areas: string[] = [];
  totals = { stories: 0, finished: 0, tasks: 0, tasksDone: 0, openPoints: 0, donePoints: 0 };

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
    if (t === 'verlauf' || t === 'docs') this.tab = t;
    this.load();
    this.loadDocs();
  }

  get q(): string { return this._q; }
  set q(v: string) { this._q = v; this.rebuild(); }
  get tag(): string { return this._tag; }
  set tag(v: string) { this._tag = v; this.rebuild(); }
  get area(): string { return this._area; }
  set area(v: string) { this._area = v; this.rebuild(); }

  setTab(t: Tab): void {
    this.tab = t;
    this.router.navigate([], { relativeTo: this.route, queryParams: { tab: t === 'board' ? null : t }, replaceUrl: true });
  }

  toggleTag(t: string): void { this.tag = this.tag && sameTag(this.tag, t) ? '' : t; }

  load(): void {
    this.http.get<Story[]>('/api/admin/roadmap').subscribe({
      next: (s) => {
        this.stories = s; this.loaded = true; this.error = null;
        if (this.selected) this.selected = s.find((x) => x.id === this.selected!.id) ?? null;
        this.rebuild();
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

  // ---------- Filter und abgeleitete Listen ----------

  matches(s: Story): boolean {
    if (this.area && s.area !== this.area) return false;
    if (this.tag && !s.tags.some((t) => sameTag(t, this.tag)) && !s.tasks.some((t) => t.tag && sameTag(t.tag, this.tag))) return false;
    const q = this.q.trim().toLowerCase();
    if (!q) return true;
    const hay = [s.title, s.story ?? '', s.sprint ?? '', s.githubIssue ? '#' + s.githubIssue : '',
      ...s.tags, ...s.tasks.map((t) => t.title + (t.issue ? ' #' + t.issue : ''))];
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
    this.areas = [...new Set(this.stories.map((s) => s.area).filter((a): a is string => !!a))].sort();

    this.buildSections();
    this.cd.markForCheck();
  }

  private buildSections(): void {
    const groups = new Map<string, Section & { sortKey: string }>();
    for (const s of this.byLane.ERLEDIGT) {
      let key: string, title: string, dates: string | null = null;
      if (s.sprint) {
        key = s.sprint;
        [title, dates] = s.sprint.includes(' · ') ? s.sprint.split(' · ') : [s.sprint, null];
      } else if (s.doneOn) {
        key = s.doneOn.slice(0, 7);
        title = `${MONTHS[+key.slice(5, 7) - 1]} ${key.slice(0, 4)}`;
      } else {
        key = 'ohne'; title = 'Ohne Datum';
      }
      const g = groups.get(key) ?? { key, title, dates, stories: [], points: 0, tasks: 0, sortKey: '9999' };
      g.stories.push(s);
      g.points += s.points;
      g.tasks += s.tasks.length;
      if (s.doneOn && s.doneOn < g.sortKey) g.sortKey = s.doneOn;
      groups.set(key, g);
    }
    const chrono = [...groups.values()].sort((a, b) => a.sortKey.localeCompare(b.sortKey));
    for (const g of chrono) g.stories.sort((a, b) => (a.doneOn ?? '').localeCompare(b.doneOn ?? '') || a.id - b.id);

    // Diagramm: erledigte Unterpunkte je Abschnitt nach Bereich
    this.chartLabels = chrono.map((g) => g.title.replace(/^Sprint /, 'S').replace(/^(\S{3})\S* \d{2}(\d{2})$/, '$1 $2'));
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

  // ---------- kleine Helfer fürs Template ----------

  done(s: Story): number { return s.tasks.filter((t) => t.done).length; }
  pct(done: number, total: number): number { return total ? Math.round((done / total) * 100) : 0; }
  /** stroke-dasharray für den Fortschrittsring (r = 15.5) */
  ring(p: number): string { const c = 2 * Math.PI * 15.5; return `${(p / 100) * c} ${c}`; }
  lanePoints(l: Lane): number { return this.byLane[l].reduce((n, s) => n + s.points, 0); }
  laneLabel(l: Lane): string { return this.lanes.find((x) => x.id === l)?.label ?? l; }
  docsFor(s: Story): Doc[] { return this.docs.filter((d) => d.storyId === s.id); }
  storyTitle(id: number | null): string | null { return id === null ? null : this.stories.find((s) => s.id === id)?.title ?? null; }

  date(iso: string | null): string {
    if (!iso) return '';
    const [y, m, d] = iso.slice(0, 10).split('-');
    return `${d}.${m}.${y}`;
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

  openStory(s: Story): void { this.selected = s; this.editing = null; this.confirmDelete = false; this.msg = null; }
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
