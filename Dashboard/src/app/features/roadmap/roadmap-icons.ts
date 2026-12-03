import { Component, Input } from '@angular/core';

/** Status einer Story als Kreis: gestrichelt = Später, Ring = Als Nächstes, Ring mit Fortschritt = Jetzt, Haken = Erledigt. */
@Component({
  selector: 'app-rm-status',
  standalone: false,
  template: `
    <svg [attr.width]="size" [attr.height]="size" viewBox="0 0 16 16" aria-hidden="true">
      @switch (lane) {
        @case ('ERLEDIGT') {
          <circle cx="8" cy="8" r="7" fill="var(--st-done)" />
          <path d="M4.9 8.3l2 2 4.2-4.4" fill="none" stroke="var(--bg)" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
        }
        @case ('JETZT') {
          <circle cx="8" cy="8" r="6.2" fill="none" stroke="var(--st-now)" stroke-width="1.6" />
          <circle cx="8" cy="8" r="2.6" fill="none" stroke="var(--st-now)" stroke-width="5.2" [attr.stroke-dasharray]="pie" transform="rotate(-90 8 8)" />
        }
        @case ('NAECHSTES') {
          <circle cx="8" cy="8" r="6.2" fill="none" stroke="var(--st-next)" stroke-width="1.6" />
          <circle cx="8" cy="8" r="1.6" fill="var(--st-next)" />
        }
        @default {
          <circle cx="8" cy="8" r="6.2" fill="none" stroke="var(--st-later)" stroke-width="1.6" stroke-dasharray="2.3 2.3" />
        }
      }
    </svg>
  `,
  styles: [':host { display: inline-flex; flex: none; }'],
})
export class RoadmapStatus {
  @Input() lane = 'SPAETER';
  /** 0–1, nur für „Jetzt“ */
  @Input() progress = 0;
  @Input() size = 16;

  get pie(): string {
    const c = 2 * Math.PI * 2.6;
    return `${Math.max(0.08, Math.min(1, this.progress)) * c} ${c}`;
  }
}

/** Priorität als Balken wie ein Empfangssymbol: MUSS 3, SOLL 2, KANN 1. */
@Component({
  selector: 'app-rm-prio',
  standalone: false,
  template: `
    <svg width="14" height="14" viewBox="0 0 14 14" aria-hidden="true" [class]="'prio-' + level">
      <rect x="1" y="8" width="3" height="5" rx="1" [attr.fill]="level >= 1 ? 'currentColor' : 'var(--surface-3)'" />
      <rect x="5.5" y="5" width="3" height="8" rx="1" [attr.fill]="level >= 2 ? 'currentColor' : 'var(--surface-3)'" />
      <rect x="10" y="2" width="3" height="11" rx="1" [attr.fill]="level >= 3 ? 'currentColor' : 'var(--surface-3)'" />
    </svg>
  `,
  styles: [':host { display: inline-flex; flex: none; } .prio-3 { color: var(--st-now); } .prio-2 { color: var(--text-2); } .prio-1 { color: var(--text-3); }'],
})
export class RoadmapPrio {
  @Input() priority = 'SOLL';
  get level(): number { return this.priority === 'MUSS' ? 3 : this.priority === 'SOLL' ? 2 : 1; }
}
