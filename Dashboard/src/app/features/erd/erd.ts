import {
  Component, computed, effect, ElementRef, HostListener, inject, OnDestroy, PLATFORM_ID, signal, ViewChild,
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, map, of, switchMap } from 'rxjs';

type ErdColumn = { name: string; type: string; nullable: boolean };
type ErdTable = { name: string; columns: ErdColumn[]; primaryKey: string[]; rowCount: number };
type ErdRelation = {
  fromTable: string; fromColumns: string[]; toTable: string; toColumns: string[]; name: string; logical: boolean;
};
type ErdResponse = { catalog: string | null; schema: string | null; tables: ErdTable[]; relations: ErdRelation[] };
type TableDataResponse = { table: string; columns: string[]; rows: Array<Record<string, unknown>> };

type Lane = { id: string; label: string; color: string; tables: ErdTable[] };
type Wire = { key: string; d: string; logical: boolean; from: string; to: string; sx: number; sy: number; ex: number; ey: number };

/** Fachliche Gruppen, je zwei stehen im Diagramm übereinander (`columns`). Unbekannte Tabellen landen in „Sonstiges“. */
const GROUPS: Array<{ id: string; label: string; color: string; tables: string[] }> = [
  { id: 'social', label: 'Freunde & Moderation', color: '#8a7fc4',
    tables: ['friendship', 'friend_request', 'friend_gift', 'player_block', 'player_report'] },
  { id: 'items', label: 'Items & Quests', color: '#d9a514',
    tables: ['shop_item', 'player_item', 'sticker_stock', 'quest_claim', 'quest_event'] },
  { id: 'player', label: 'Spieler', color: '#d23a4f',
    tables: ['player', 'rank', 'character_progress', 'player_activity', 'push_token'] },
  { id: 'battle', label: 'Duelle & Quiz', color: '#3987e5',
    tables: ['battle', 'battle_metric', 'challenges', 'challenge_categories', 'quiz_stat', 'quiz_report'] },
  { id: 'map', label: 'Karte', color: '#199e70',
    tables: ['hotspot_checkin', 'custom_spot', 'landmark', 'landmark_tile', 'landmark_hidden'] },
  { id: 'admin', label: 'Admin & Roadmap', color: '#e0874a',
    tables: ['admin_audit', 'announcement', 'feedback_status', 'roadmap_story', 'roadmap_doc'] },
];

/** Spalten am Desktop (links → rechts), Spieler in der Mitte, weil dort die meisten Linien enden. */
const COLUMNS = [['social', 'items'], ['player', 'admin'], ['battle', 'map']];
/** Schmaler werden die Spaltennamen unlesbar; darunter verkleinert „Einpassen“ das Diagramm. */
const MIN_CANVAS_WIDTH = 760;

@Component({
  selector: 'app-erd',
  standalone: false,
  templateUrl: './erd.html',
  styleUrl: './erd.css',
})
export class Erd implements OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));

  @ViewChild('canvas') private canvas?: ElementRef<HTMLDivElement>;
  private observer?: ResizeObserver;

  private readonly refresh$ = new BehaviorSubject<void>(undefined);
  readonly erd = toSignal(
    this.refresh$.pipe(switchMap(() => this.http.get<ErdResponse>('/api/admin/erd').pipe(
      map((r) => ({ ok: true as const, data: r })),
      catchError((err) => {
        console.error('ERD konnte nicht geladen werden', err);
        return of({ ok: false as const, data: null });
      }),
    ))),
    { initialValue: null },
  );
  /** Älteres Backend liefert weder rowCount noch logical → Standardwerte. */
  readonly data = computed<ErdResponse | null>(() => {
    const d = this.erd()?.data;
    if (!d) return null;
    return {
      ...d,
      tables: d.tables.map((t) => ({ ...t, rowCount: t.rowCount ?? -1, columns: sortColumns(t, d.relations) })),
      relations: d.relations.map((r) => ({ ...r, logical: !!r.logical })),
    };
  });

  readonly search = signal('');
  readonly showLogical = signal(true);
  /** Handy: Bereiche untereinander statt nebeneinander, ohne Linien und Zoom (gleiche Grenze wie in erd.css). */
  readonly narrow = signal(this.isNarrow());
  readonly compact = signal(true);
  readonly zoom = signal(1);
  readonly scale = computed(() => (this.narrow() ? 1 : this.zoom()));
  /** Eingepasst (Start): folgt der Fensterbreite, bis jemand selbst zoomt. */
  readonly fitted = signal(true);
  /** Breite bei 100 %: füllt den sichtbaren Bereich, Zoom vergrößert das ganze Diagramm. */
  readonly canvasWidth = signal(MIN_CANVAS_WIDTH);
  readonly hovered = signal<string | null>(null);
  readonly selected = signal<string | null>(null);
  readonly wires = signal<Wire[]>([]);
  readonly canvasSize = signal({ w: 0, h: 0 });

  readonly tableData = signal<TableDataResponse | null>(null);
  readonly tableLoading = signal(false);
  readonly tableError = signal<string | null>(null);

  readonly relations = computed(() =>
    (this.data()?.relations ?? []).filter((r) => this.showLogical() || !r.logical),
  );

  readonly tablesByName = computed(() => new Map((this.data()?.tables ?? []).map((t) => [t.name, t])));

  readonly groupOf = computed(() => {
    const m = new Map<string, { label: string; color: string }>();
    for (const lane of this.lanes()) for (const t of lane.tables) m.set(t.name, lane);
    return m;
  });

  readonly lanes = computed<Lane[]>(() => {
    const tables = this.data()?.tables ?? [];
    const byName = new Map(tables.map((t) => [t.name, t]));
    const used = new Set<string>();
    const lanes: Lane[] = GROUPS.map((g) => ({
      id: g.id, label: g.label, color: g.color,
      tables: g.tables.map((n) => byName.get(n)).filter((t): t is ErdTable => !!t),
    }));
    lanes.forEach((l) => l.tables.forEach((t) => used.add(t.name)));
    const rest = tables.filter((t) => !used.has(t.name));
    if (rest.length) lanes.push({ id: 'other', label: 'Sonstiges', color: '#85777f', tables: rest });
    return lanes.filter((l) => l.tables.length);
  });

  readonly columns = computed<Lane[][]>(() => {
    const lanes = this.lanes();
    const cols = COLUMNS.map((ids) => ids.map((id) => lanes.find((l) => l.id === id)).filter((l): l is Lane => !!l));
    cols[cols.length - 1].push(...lanes.filter((l) => !COLUMNS.flat().includes(l.id)));
    return cols.filter((c) => c.length);
  });

  /** Tabelle → Spalte → Ziel der Beziehung (für Badges und Anker). */
  readonly fkByTable = computed(() => {
    const m = new Map<string, Map<string, ErdRelation>>();
    for (const r of this.data()?.relations ?? []) {
      if (!m.has(r.fromTable)) m.set(r.fromTable, new Map());
      // echter Fremdschlüssel gewinnt gegen eine logische Beziehung auf derselben Spalte
      r.fromColumns.forEach((c) => {
        const cur = m.get(r.fromTable)!.get(c);
        if (!cur || cur.logical) m.get(r.fromTable)!.set(c, r);
      });
    }
    return m;
  });

  readonly stats = computed(() => {
    const d = this.data();
    if (!d) return null;
    const logical = d.relations.filter((r) => r.logical).length;
    return {
      tables: d.tables.length,
      fk: d.relations.length - logical,
      logical,
      rows: d.tables.reduce((s, t) => s + Math.max(0, t.rowCount), 0),
    };
  });

  /** Fokus = gehoverte oder ausgewählte Tabelle; ihre Nachbarn bleiben hell. */
  readonly focus = computed(() => this.hovered() ?? this.selected());
  readonly neighbours = computed(() => {
    const f = this.focus();
    const out = new Set<string>();
    if (!f) return out;
    out.add(f);
    for (const r of this.relations()) {
      if (r.fromTable === f) out.add(r.toTable);
      if (r.toTable === f) out.add(r.fromTable);
    }
    return out;
  });

  readonly matches = computed(() => {
    const q = this.search().trim().toLowerCase();
    if (!q) return null;
    const out = new Set<string>();
    for (const t of this.data()?.tables ?? []) {
      if (t.name.includes(q) || t.columns.some((c) => c.name.includes(q))) out.add(t.name);
    }
    return out;
  });

  readonly selectedTable = computed(() => {
    const s = this.selected();
    return s ? this.tablesByName().get(s) ?? null : null;
  });
  readonly incoming = computed(() => {
    const s = this.selected();
    return s ? (this.data()?.relations ?? []).filter((r) => r.toTable === s) : [];
  });

  constructor() {
    // Nach jeder Änderung, die das Layout verschiebt, die Linien neu vermessen.
    effect(() => {
      this.lanes();
      this.compact();
      this.scale();
      this.relations();
      this.search();
      if (this.browser) setTimeout(() => { if (this.fitted()) this.fitWidth(); this.layout(); });
    });
  }

  ngOnDestroy() {
    this.observer?.disconnect();
  }

  @HostListener('document:keydown.escape')
  closeDrawer() {
    this.selected.set(null);
  }

  @HostListener('window:resize')
  onResize() {
    this.narrow.set(this.isNarrow());
    if (this.fitted()) this.fitWidth();
  }

  reload(): void { this.refresh$.next(); }

  private isNarrow(): boolean {
    return this.browser && matchMedia('(max-width: 860px)').matches;
  }

  /** Am Handy bliebe der Hover nach dem Antippen hängen und alles andere blass. */
  hover(name: string) {
    if (!this.narrow()) this.hovered.set(name);
  }

  /** Zoom von Hand: ab hier nicht mehr automatisch einpassen. */
  zoomTo(z: number) {
    this.fitted.set(false);
    this.setZoom(Math.round(z * 100) / 100);
  }

  private setZoom(z: number) {
    this.zoom.set(Math.min(1.4, Math.max(0.35, z)));
  }

  /** Füllt die sichtbare Breite; verkleinert nur, wenn das Fenster schmaler als das Diagramm ist. */
  fitWidth() {
    const vp = this.canvas?.nativeElement.parentElement;
    if (!vp || this.narrow()) return;
    this.fitted.set(true);
    this.canvasWidth.set(Math.max(MIN_CANVAS_WIDTH, vp.clientWidth));
    // abrunden, sonst bleibt ein waagrechter Rollbalken
    this.setZoom(Math.floor((vp.clientWidth / this.canvasWidth()) * 100) / 100);
  }

  visibleColumns(t: ErdTable): ErdColumn[] {
    if (!this.compact()) return t.columns;
    const fks = this.fkByTable().get(t.name);
    const q = this.search().trim().toLowerCase();
    return t.columns.filter((c) => t.primaryKey.includes(c.name) || fks?.has(c.name) || (q && c.name.includes(q)));
  }

  hiddenCount(t: ErdTable): number {
    return t.columns.length - this.visibleColumns(t).length;
  }

  isPk(t: ErdTable, c: ErdColumn) {
    return t.primaryKey.includes(c.name);
  }

  fk(t: ErdTable, c: ErdColumn): ErdRelation | undefined {
    return this.fkByTable().get(t.name)?.get(c.name);
  }

  columnMatches(c: ErdColumn) {
    const q = this.search().trim().toLowerCase();
    return !!q && c.name.includes(q);
  }

  dimmed(name: string): boolean {
    const m = this.matches();
    if (m && !m.has(name)) return true;
    return !!this.focus() && !this.neighbours().has(name);
  }

  wireActive(w: Wire) {
    const f = this.focus();
    return !!f && (w.from === f || w.to === f);
  }

  wireDimmed(w: Wire) {
    return (!!this.focus() && !this.wireActive(w)) || (!!this.matches() && !this.matches()!.has(w.from) && !this.matches()!.has(w.to));
  }

  shortType = shortType;
  formatValue = formatValue;

  select(name: string) {
    if (this.selected() === name) {
      this.selected.set(null);
      return;
    }
    this.selected.set(name);
    this.tableData.set(null);
    this.tableError.set(null);
    this.tableLoading.set(true);
    this.http
      .get<TableDataResponse>(`/api/admin/erd/table/${encodeURIComponent(name)}?limit=50`)
      .pipe(catchError(() => {
        this.tableError.set('Tabelleninhalt konnte nicht geladen werden.');
        return of(null);
      }))
      .subscribe((d) => {
        if (this.selected() !== name) return;
        this.tableData.set(d);
        this.tableLoading.set(false);
      });
  }

  /** Misst die Spalten-Zeilen und zeichnet je Beziehung eine Kurve von der FK-Spalte zur Zielspalte. */
  layout() {
    const el = this.canvas?.nativeElement;
    if (!el) return;
    if (!this.observer && typeof ResizeObserver !== 'undefined') {
      this.observer = new ResizeObserver(() => this.layout());
      this.observer.observe(el);
    }
    const base = el.getBoundingClientRect();
    const z = this.scale();
    this.canvasSize.set({ w: el.offsetWidth, h: el.offsetHeight });

    const box = (sel: string) => {
      const n = el.querySelector<HTMLElement>(sel);
      if (!n) return null;
      const r = n.getBoundingClientRect();
      return { l: (r.left - base.left) / z, r: (r.right - base.left) / z, y: (r.top - base.top + r.height / 2) / z };
    };
    const card = (t: string) => {
      const n = el.querySelector<HTMLElement>(`[data-table="${t}"]`);
      if (!n) return null;
      const r = n.getBoundingClientRect();
      return { l: (r.left - base.left) / z, r: (r.right - base.left) / z, y: (r.top - base.top) / z + 20 };
    };

    const sameLaneCount = new Map<string, number>();
    const wires: Wire[] = [];
    for (const r of this.relations()) {
      const s = box(`[data-col="${r.fromTable}.${r.fromColumns[0]}"]`) ?? card(r.fromTable);
      const t = box(`[data-col="${r.toTable}.${r.toColumns[0]}"]`) ?? card(r.toTable);
      if (!s || !t) continue;

      let sx: number, ex: number, d: string;
      const sy = s.y, ey = t.y;
      if (Math.abs(s.l - t.l) < 40) {
        // gleiche Spalte: Bogen rechts außen herum
        const n = sameLaneCount.get(r.toTable) ?? 0;
        sameLaneCount.set(r.toTable, n + 1);
        sx = s.r; ex = t.r;
        const bulge = 34 + n * 10;
        d = `M ${sx} ${sy} C ${sx + bulge} ${sy}, ${ex + bulge} ${ey}, ${ex} ${ey}`;
      } else {
        const right = s.l < t.l;
        sx = right ? s.r : s.l;
        ex = right ? t.l : t.r;
        const k = Math.max(50, Math.abs(ex - sx) * 0.45) * (right ? 1 : -1);
        d = `M ${sx} ${sy} C ${sx + k} ${sy}, ${ex - k} ${ey}, ${ex} ${ey}`;
      }
      wires.push({ key: `${r.fromTable}.${r.fromColumns.join(',')}`, d, logical: r.logical, from: r.fromTable, to: r.toTable, sx, sy, ex, ey });
    }
    this.wires.set(wires);
  }
}

/** Primärschlüssel zuerst, dann Fremdschlüssel, dann der Rest alphabetisch. */
function sortColumns(t: ErdTable, relations: ErdRelation[]): ErdColumn[] {
  const fk = new Set(relations.filter((r) => r.fromTable === t.name).flatMap((r) => r.fromColumns));
  const rank = (c: ErdColumn) => (t.primaryKey.includes(c.name) ? 0 : fk.has(c.name) ? 1 : 2);
  return [...t.columns].sort((a, b) => rank(a) - rank(b) || a.name.localeCompare(b.name));
}

function shortType(type: string): string {
  const t = (type ?? '').toLowerCase();
  if (t.includes('int') || t === 'serial' || t === 'bigserial') return t.includes('8') || t.includes('big') ? 'bigint' : 'int';
  if (t.includes('float') || t.includes('double') || t.includes('numeric')) return 'decimal';
  if (t.includes('bool')) return 'bool';
  if (t.includes('timestamptz') || t.includes('with time zone')) return 'timestamptz';
  if (t.includes('timestamp')) return 'timestamp';
  if (t === 'date') return 'date';
  if (t.includes('bytea') || t.includes('binary') || t.includes('blob')) return 'bytes';
  if (t.includes('json')) return 'json';
  if (t === 'text' || t.includes('clob')) return 'text';
  if (t.includes('char')) return 'varchar';
  return t || '?';
}

function formatValue(v: unknown): string {
  if (v === null || v === undefined) return '–';
  if (typeof v === 'object') return JSON.stringify(v);
  const s = String(v);
  return s.length > 80 ? s.slice(0, 77) + '…' : s;
}
