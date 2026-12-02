import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, OnDestroy, Output } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { firstValueFrom } from 'rxjs';
import { Doc, DocKind, Story, sameTag, tagColor } from './roadmap';

interface Upload { name: string; state: 'läuft' | 'fertig' | 'Fehler'; note?: string; id?: number; }

const MAX_FILE = 8 * 1024 * 1024;
const TEXT_FILE = /\.(md|markdown|txt)$/i;

function today(): string {
  const d = new Date();
  return `${String(d.getDate()).padStart(2, '0')}.${String(d.getMonth() + 1).padStart(2, '0')}.${d.getFullYear()}`;
}

/** Vorlagen für neue Dokumente (Markdown) */
const TEMPLATES: Partial<Record<DocKind, () => string>> = {
  ENTSCHEIDUNG: () => `# Titel der Entscheidung\n\n**Datum:** ${today()}\n\n## Worum ging es\n\n\n## Entscheidung\n\n\n## Folgen\n\n`,
  PROTOKOLL: () => `# Besprechung am ${today()}\n\n**Dabei:** \n\n## Themen\n- \n\n## Beschlüsse\n- \n\n## Aufgaben\n- [ ] \n`,
  ZUSAMMENFASSUNG: () => `# Titel\n\n**Stand:** ${today()}\n\n## Kurz gesagt\n\n\n## Details\n\n`,
  ANLEITUNG: () => `# So geht …\n\n## Voraussetzungen\n- \n\n## Schritte\n1. \n2. \n`,
};

/** Dokumente der Roadmap: Kacheln nach Art, Hochladen per Ziehen, Lesen (Markdown, PDF, Bilder) und Schreiben mit Vorschau. */
@Component({
  selector: 'app-roadmap-docs',
  standalone: false,
  templateUrl: './roadmap-docs.html',
  styleUrls: ['../admin-tools.css', './roadmap-shared.css', './roadmap-docs.css'],
})
export class RoadmapDocs implements OnDestroy {
  @Input() docs: Doc[] = [];
  @Input() stories: Story[] = [];
  @Input() q = '';
  @Input() tag = '';
  @Input() set openId(id: number | null) {
    if (id !== null) { this.open(id); setTimeout(() => this.opened.emit()); }
  }
  @Output() changed = new EventEmitter<void>();
  @Output() opened = new EventEmitter<void>();
  @Output() tagClick = new EventEmitter<string>();
  @Output() storyClick = new EventEmitter<Story>();

  readonly kinds: { id: DocKind; label: string; plural: string }[] = [
    { id: 'ENTSCHEIDUNG', label: 'Entscheidung', plural: 'Entscheidungen' },
    { id: 'ZUSAMMENFASSUNG', label: 'Zusammenfassung', plural: 'Zusammenfassungen' },
    { id: 'PROTOKOLL', label: 'Protokoll', plural: 'Protokolle' },
    { id: 'ANLEITUNG', label: 'Anleitung', plural: 'Anleitungen' },
    { id: 'SONSTIGES', label: 'Sonstiges', plural: 'Sonstiges' },
  ];
  readonly tagColor = tagColor;
  kind: DocKind | '' = '';

  // Lesen
  current: Doc | null = null;
  fileUrl: string | null = null;
  pdfUrl: SafeResourceUrl | null = null;
  loadingDoc = false;
  confirmDelete = false;

  // Schreiben
  editing: 'new' | number | null = null;
  form = this.empty();
  tagDraft = '';
  attach: File | null = null;
  showPreview = true;

  uploads: Upload[] = [];
  dragging = false;
  busy = false;
  msg: string | null = null;

  constructor(private http: HttpClient, private cd: ChangeDetectorRef, private sanitizer: DomSanitizer) {}

  ngOnDestroy(): void { this.revoke(); }

  // ---------- Liste ----------

  get shown(): Doc[] {
    const q = this.q.trim().toLowerCase();
    return this.docs.filter((d) => (!this.kind || d.kind === this.kind)
      && (!this.tag || d.tags.some((t) => sameTag(t, this.tag)))
      && (!q || [d.title, d.excerpt ?? '', d.fileName ?? '', ...d.tags, this.storyTitle(d.storyId) ?? '']
        .some((x) => x.toLowerCase().includes(q))));
  }

  get groups(): { label: string; kind: DocKind; items: Doc[] }[] {
    const shown = this.shown;
    return this.kinds.map((k) => {
      const items = shown.filter((d) => d.kind === k.id);
      if (k.id === 'PROTOKOLL') items.sort((a, b) => a.title.localeCompare(b.title, 'de', { numeric: true }));
      return { label: k.plural, kind: k.id, items };
    }).filter((g) => g.items.length);
  }

  get allTags(): string[] { return [...new Set(this.docs.flatMap((d) => d.tags))].sort(); }
  count(k: DocKind): number { return this.docs.filter((d) => d.kind === k).length; }
  kindLabel(k: DocKind): string { return this.kinds.find((x) => x.id === k)?.label ?? k; }
  storyTitle(id: number | null): string | null { return id === null ? null : this.stories.find((s) => s.id === id)?.title ?? null; }
  story(id: number | null): Story | null { return id === null ? null : this.stories.find((s) => s.id === id) ?? null; }
  get storyOptions(): Story[] { return [...this.stories].sort((a, b) => a.title.localeCompare(b.title, 'de')); }

  date(iso: string | null): string {
    if (!iso) return '';
    const [y, m, d] = iso.slice(0, 10).split('-');
    return `${d}.${m}.${y}`;
  }

  size(bytes: number | null): string {
    if (!bytes) return '';
    return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / 1024 / 1024).toFixed(1).replace('.', ',')} MB`;
  }

  fileType(d: Doc): string {
    const ext = d.fileName?.split('.').pop()?.toUpperCase();
    return ext && ext.length <= 5 ? ext : 'Datei';
  }

  /** Text ohne erste Überschrift, wenn sie nur den Titel wiederholt (der steht schon oben) */
  body(d: Doc): string {
    const c = d.content ?? '';
    const m = c.match(/^\s*#\s+(.+)\n?/);
    return m && m[1].trim().toLowerCase() === d.title.trim().toLowerCase() ? c.slice(m[0].length) : c;
  }

  isPdf(d: Doc): boolean { return d.contentType === 'application/pdf'; }
  isImage(d: Doc): boolean { return !!d.contentType?.startsWith('image/'); }

  // ---------- Lesen ----------

  open(id: number): void {
    this.closeReader();
    this.loadingDoc = true;
    this.http.get<Doc>(`/api/admin/roadmap/docs/${id}`).subscribe({
      next: (d) => {
        this.current = d; this.loadingDoc = false;
        if (d.fileName && (this.isPdf(d) || this.isImage(d))) this.loadFile(d);
        this.cd.markForCheck();
      },
      error: () => { this.loadingDoc = false; this.msg = 'Dokument nicht gefunden.'; this.cd.markForCheck(); },
    });
  }

  private loadFile(d: Doc): void {
    this.http.get(`/api/admin/roadmap/docs/${d.id}/file`, { responseType: 'blob' }).subscribe({
      next: (b) => {
        if (this.current?.id !== d.id) return;
        this.fileUrl = URL.createObjectURL(b);
        if (this.isPdf(d)) this.pdfUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.fileUrl);
        this.cd.markForCheck();
      },
      error: () => { this.msg = 'Datei konnte nicht geladen werden.'; this.cd.markForCheck(); },
    });
  }

  download(d: Doc): void {
    this.http.get(`/api/admin/roadmap/docs/${d.id}/file`, { responseType: 'blob' }).subscribe({
      next: (b) => {
        const url = URL.createObjectURL(b);
        const a = document.createElement('a');
        a.href = url; a.download = d.fileName ?? 'datei';
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: () => { this.msg = 'Herunterladen fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  private revoke(): void {
    if (this.fileUrl) URL.revokeObjectURL(this.fileUrl);
    this.fileUrl = null; this.pdfUrl = null;
  }

  closeReader(): void {
    this.revoke();
    this.current = null; this.editing = null; this.confirmDelete = false; this.msg = null; this.attach = null;
  }

  @HostListener('document:keydown.escape')
  onEscape(): void { if (this.current || this.editing !== null) this.closeReader(); }

  goToStory(id: number | null): void {
    const s = this.story(id);
    if (!s) return;
    this.closeReader();
    this.storyClick.emit(s);
  }

  filterTag(t: string): void { this.closeReader(); this.tagClick.emit(t); }

  remove(d: Doc): void {
    this.http.delete(`/api/admin/roadmap/docs/${d.id}`).subscribe({
      next: () => { this.closeReader(); this.changed.emit(); },
      error: () => { this.msg = 'Löschen fehlgeschlagen.'; this.cd.markForCheck(); },
    });
  }

  // ---------- Schreiben ----------

  empty() {
    return { title: '', kind: 'ENTSCHEIDUNG' as DocKind, tags: [] as string[], storyId: null as number | null, content: '' };
  }

  newDoc(): void {
    this.closeReader();
    this.editing = 'new';
    this.form = this.empty();
    if (this.kind) this.form.kind = this.kind;
    if (this.tag) this.form.tags = [this.tag];
    this.tagDraft = '';
  }

  edit(d: Doc): void {
    this.editing = d.id;
    this.form = { title: d.title, kind: d.kind, tags: [...d.tags], storyId: d.storyId, content: d.content ?? '' };
    this.tagDraft = ''; this.attach = null; this.msg = null;
  }

  hasTemplate(): boolean { return !!TEMPLATES[this.form.kind]; }
  useTemplate(): void { this.form.content = TEMPLATES[this.form.kind]?.() ?? this.form.content; }

  addTag(): void {
    const t = this.tagDraft.replace(/,/g, '').trim();
    if (t && !this.form.tags.some((x) => sameTag(x, t)) && this.form.tags.length < 12) this.form.tags.push(t.slice(0, 24));
    this.tagDraft = '';
  }

  tagKey(e: KeyboardEvent): void {
    if (e.key === 'Enter' || e.key === ',') { e.preventDefault(); this.addTag(); }
    else if (e.key === 'Backspace' && !this.tagDraft) this.form.tags.pop();
  }

  pickAttach(e: Event): void {
    const f = (e.target as HTMLInputElement).files?.[0] ?? null;
    if (f && f.size > MAX_FILE) { this.msg = 'Die Datei ist größer als 8 MB.'; return; }
    this.attach = f;
  }

  async save(): Promise<void> {
    if (this.busy) return;
    this.addTag();
    this.busy = true; this.msg = null;
    try {
      const d = this.editing === 'new'
        ? await firstValueFrom(this.http.post<Doc>('/api/admin/roadmap/docs', this.form))
        : await firstValueFrom(this.http.put<Doc>(`/api/admin/roadmap/docs/${this.editing}`, this.form));
      if (this.attach) await this.putFile(d.id, this.attach);
      this.busy = false;
      this.changed.emit();
      this.open(d.id);
    } catch (e: any) {
      this.busy = false;
      this.msg = e?.error?.message ?? (typeof e?.error === 'string' ? e.error : 'Speichern fehlgeschlagen.');
      this.cd.markForCheck();
    }
  }

  cancelEdit(): void {
    if (this.editing === 'new' || !this.current) this.closeReader();
    else this.editing = null;
  }

  // ---------- Hochladen ----------

  private putFile(id: number, f: File): Promise<Doc> {
    return firstValueFrom(this.http.put<Doc>(`/api/admin/roadmap/docs/${id}/file?name=${encodeURIComponent(f.name)}`, f,
      { headers: { 'Content-Type': f.type || 'application/octet-stream' } }));
  }

  private guessKind(text: string): DocKind {
    if (/protokoll|sprint|besprechung|meeting/i.test(text)) return 'PROTOKOLL';
    if (/entscheid|beschluss|\badr\b/i.test(text)) return 'ENTSCHEIDUNG';
    if (/zusammenfass|rückblick|ergebnis|bericht|summary/i.test(text)) return 'ZUSAMMENFASSUNG';
    if (/anleitung|how.?to|setup|readme/i.test(text)) return 'ANLEITUNG';
    return 'SONSTIGES';
  }

  /** Titel: erste Überschrift im Markdown, sonst der Dateiname ohne Endung */
  private titleFrom(name: string, text: string | null): string {
    const heading = text?.match(/^#{1,3}\s+(.+)$/m)?.[1]?.replace(/[*_`]/g, '').trim();
    const base = heading || name.replace(/\.[^.]+$/, '').replace(/[_-]+/g, ' ').trim();
    const t = base.length >= 3 ? base : `Dokument ${base}`.trim();
    return t.slice(0, 120);
  }

  onDrop(e: DragEvent): void {
    e.preventDefault();
    this.dragging = false;
    this.onFiles(e.dataTransfer?.files ?? null);
  }

  async onFiles(list: FileList | null): Promise<void> {
    const files = Array.from(list ?? []);
    if (!files.length) return;
    for (const f of files) {
      const u: Upload = { name: f.name, state: 'läuft' };
      this.uploads = [u, ...this.uploads].slice(0, 8);
      this.cd.markForCheck();
      let created: Doc | null = null;
      try {
        if (f.size > MAX_FILE) throw new Error('größer als 8 MB');
        const text = TEXT_FILE.test(f.name) ? await f.text() : null;
        const body = { title: this.titleFrom(f.name, text), kind: this.guessKind(`${f.name} ${text?.slice(0, 300) ?? ''}`),
                       tags: this.tag ? [this.tag] : [], storyId: null, content: text ?? '' };
        created = await firstValueFrom(this.http.post<Doc>('/api/admin/roadmap/docs', body));
        if (text === null) await this.putFile(created.id, f);
        u.state = 'fertig'; u.id = created.id;
      } catch (e: any) {
        if (created) this.http.delete(`/api/admin/roadmap/docs/${created.id}`).subscribe();
        u.state = 'Fehler';
        u.note = e?.status === 413 ? 'zu groß' : e?.error?.message ?? e?.message ?? 'fehlgeschlagen';
      }
      this.cd.markForCheck();
    }
    this.changed.emit();
    const done = this.uploads.filter((u) => u.state === 'fertig' && u.id);
    if (files.length === 1 && done[0]?.name === files[0].name) this.open(done[0].id!);
  }
}
