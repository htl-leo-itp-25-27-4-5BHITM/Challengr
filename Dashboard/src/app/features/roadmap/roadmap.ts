import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';

type Lane = 'JETZT' | 'NAECHSTES' | 'SPAETER' | 'ERLEDIGT';
type Priority = 'MUSS' | 'SOLL' | 'KANN';
interface Task { title: string; done: boolean; }
interface Story {
  id: number; title: string; story: string | null; area: string | null; lane: Lane; priority: Priority;
  target: string | null; points: number; tasks: Task[]; updatedAt: string;
}

/** Roadmap: User Stories mit Unterpunkten in den Spalten Jetzt / Als Nächstes / Später / Erledigt. */
@Component({
  selector: 'app-roadmap',
  standalone: false,
  templateUrl: './roadmap.html',
  styleUrls: ['../admin-tools.css', './roadmap.css'],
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

  stories: Story[] = [];
  loaded = false;
  area = '';
  open = new Set<number>();
  editing: 'new' | number | null = null;
  form = this.empty();
  msg: string | null = null;
  error: string | null = null;
  busy = false;

  constructor(private http: HttpClient, private cd: ChangeDetectorRef) {}

  ngOnInit(): void { this.load(); }

  load(): void {
    this.http.get<Story[]>('/api/admin/roadmap').subscribe({
      next: (s) => { this.stories = s; this.loaded = true; this.error = null; this.cd.markForCheck(); },
      error: () => { this.error = 'Roadmap konnte nicht geladen werden.'; this.cd.markForCheck(); },
    });
  }

  get areas(): string[] {
    return [...new Set(this.stories.map((s) => s.area).filter((a): a is string => !!a))].sort();
  }

  inLane(lane: Lane): Story[] {
    return this.stories.filter((s) => s.lane === lane && (!this.area || s.area === this.area));
  }

  done(s: Story): number { return s.tasks.filter((t) => t.done).length; }
  pct(done: number, total: number): number { return total ? Math.round((done / total) * 100) : 0; }

  get totals() {
    const shown = this.stories.filter((s) => !this.area || s.area === this.area);
    const tasks = shown.flatMap((s) => s.tasks);
    return {
      stories: shown.length,
      finished: shown.filter((s) => s.lane === 'ERLEDIGT').length,
      tasks: tasks.length,
      tasksDone: tasks.filter((t) => t.done).length,
      openPoints: shown.filter((s) => s.lane !== 'ERLEDIGT').reduce((sum, s) => sum + s.points, 0),
    };
  }

  toggle(s: Story): void { this.open.has(s.id) ? this.open.delete(s.id) : this.open.add(s.id); }

  check(s: Story, i: number): void {
    const done = !s.tasks[i].done;
    s.tasks[i].done = done;
    this.http.put<Story>(`/api/admin/roadmap/${s.id}/tasks/${i}`, { done }).subscribe({
      next: (u) => this.replace(u),
      error: () => { s.tasks[i].done = !done; this.msg = 'Abhaken fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  move(s: Story, step: number): void {
    const i = this.lanes.findIndex((l) => l.id === s.lane) + step;
    if (i < 0 || i >= this.lanes.length) return;
    this.http.put<Story>(`/api/admin/roadmap/${s.id}/lane`, { lane: this.lanes[i].id }).subscribe({
      next: () => this.load(),
      error: () => { this.msg = 'Verschieben fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  empty(lane: Lane = 'NAECHSTES') {
    return { title: '', story: '', area: '', lane, priority: 'SOLL' as Priority, target: '', points: 0,
             tasks: [{ title: '', done: false }] as Task[] };
  }

  newStory(lane: Lane = 'NAECHSTES'): void { this.editing = 'new'; this.form = this.empty(lane); this.msg = null; }

  edit(s: Story): void {
    this.editing = s.id;
    this.form = { title: s.title, story: s.story ?? '', area: s.area ?? '', lane: s.lane, priority: s.priority,
                  target: s.target ?? '', points: s.points, tasks: s.tasks.map((t) => ({ ...t })) };
    this.msg = null;
  }

  addTask(): void { if (this.form.tasks.length < 30) this.form.tasks.push({ title: '', done: false }); }
  removeTask(i: number): void { this.form.tasks.splice(i, 1); }

  save(): void {
    if (this.busy) return;
    this.busy = true;
    const req = this.editing === 'new'
      ? this.http.post<Story>('/api/admin/roadmap', this.form)
      : this.http.put<Story>(`/api/admin/roadmap/${this.editing}`, this.form);
    req.subscribe({
      next: (s) => { this.busy = false; this.editing = null; this.open.add(s.id); this.msg = 'Gespeichert.'; this.load(); },
      error: (e) => { this.busy = false; this.msg = e?.error?.message ?? e?.error ?? 'Speichern fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  remove(s: Story): void {
    this.http.delete(`/api/admin/roadmap/${s.id}`).subscribe({
      next: () => { this.editing = null; this.msg = 'Gelöscht.'; this.load(); },
      error: () => { this.msg = 'Löschen fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  loadStarterPack(): void {
    this.busy = true;
    this.http.post<Story[]>('/api/admin/roadmap/start', {}).subscribe({
      next: (s) => { this.busy = false; this.stories = s; this.msg = `${s.length} Stories aus dem Projektstand geladen.`; this.cd.markForCheck(); },
      error: (e) => { this.busy = false; this.msg = e?.error?.message ?? e?.error ?? 'Laden fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  private replace(u: Story): void {
    this.stories = this.stories.map((s) => (s.id === u.id ? u : s));
    this.cd.markForCheck();
  }
}
