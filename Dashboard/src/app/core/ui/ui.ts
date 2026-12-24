import { AfterViewInit, Component, ElementRef, EventEmitter, Input, Output, ViewChild } from '@angular/core';

/** Laden fehlgeschlagen: deckender Kasten mit Ursache und „Nochmal versuchen“. Leere Listen dann ausblenden. */
@Component({
  selector: 'app-load-error',
  standalone: false,
  template: `
    <div class="error load-error" role="alert">
      <app-icon name="alert" [size]="22" />
      <span>{{ text }}</span>
      <button type="button" class="btn" (click)="retry.emit()"><app-icon name="refresh" [size]="15" />Nochmal versuchen</button>
    </div>
  `,
  styles: [`
    .load-error { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
    span { flex: 1; min-width: 200px; }
  `],
})
export class LoadError {
  @Input() text = '';
  @Output() retry = new EventEmitter<void>();
}

/** Knopf mit Rückfrage an Ort und Stelle, für alles, was Spieler sofort merken oder was weg ist. */
@Component({
  selector: 'app-confirm',
  standalone: false,
  template: `
    @if (asking) {
      <span class="ask" role="group" [attr.aria-label]="question" (keydown.escape)="asking = false">
        <span class="q">{{ question }}</span>
        <button type="button" class="btn btn--primary" [disabled]="disabled" (click)="asking = false; confirmed.emit()">{{ yes }}</button>
        <button type="button" class="btn" #no (click)="asking = false">Nein</button>
      </span>
    } @else {
      <button type="button" class="btn" [class.btn--danger]="!primary" [class.btn--primary]="primary" [disabled]="disabled" (click)="asking = true">{{ label }}</button>
    }
  `,
  styles: [`
    :host { display: inline-flex; max-width: 100%; }
    .ask { display: inline-flex; align-items: center; gap: 8px; flex-wrap: wrap; }
    .q { font-size: 13px; font-weight: 600; }
    @media (max-width: 860px) { .q { flex-basis: 100%; } }
  `],
})
export class Confirm {
  @Input() label = 'Löschen';
  @Input() question = 'Wirklich löschen?';
  @Input() yes = 'Ja';
  @Input() disabled = false;
  @Input() primary = false;
  @Output() confirmed = new EventEmitter<void>();
  asking = false;

  /** Nach dem Öffnen steht der Fokus auf „Nein“, damit ein zweiter Druck auf Enter nichts auslöst. */
  @ViewChild('no') set no(el: ElementRef<HTMLButtonElement> | undefined) { el?.nativeElement.focus(); }
}

/** Fenster zum Anlegen und Bearbeiten. Schließt mit X, Escape oder „Abbrechen“, nicht beim Klick daneben (Eingaben wären weg). */
@Component({
  selector: 'app-dialog',
  standalone: false,
  template: `
    <dialog #d [attr.aria-label]="heading" (cancel)="$event.preventDefault(); closed.emit()">
      <header>
        <h2>{{ heading }}</h2>
        <button type="button" class="x" (click)="closed.emit()" aria-label="Schließen"><app-icon name="close" [size]="16" /></button>
      </header>
      <ng-content />
    </dialog>
  `,
  styles: [`
    dialog { width: min(720px, calc(100vw - 24px)); max-width: none; max-height: calc(100dvh - 32px); overflow-y: auto; padding: 0 22px 22px;
             border: 0; border-radius: 20px; background: var(--surface-1); color: var(--text-1); box-shadow: 0 30px 60px rgba(34, 19, 26, 0.25); }
    dialog::backdrop { background: rgba(34, 19, 26, 0.55); }
    header { position: sticky; top: 0; z-index: 1; display: flex; align-items: center; justify-content: space-between; gap: 12px;
             margin: 0 -22px 6px; padding: 18px 22px 12px; background: var(--surface-1); }
    h2 { font: 400 22px/1.25 var(--font-display); }
    .x { width: 40px; height: 40px; flex: none; display: grid; place-items: center; border: 0; border-radius: 50%; background: var(--surface-2); color: var(--text-1); cursor: pointer; }
    .x:hover { background: var(--surface-3); }
    @media (max-width: 560px) { dialog { padding: 0 16px 16px; } header { margin: 0 -16px 6px; padding: 14px 16px 10px; } }
  `],
})
export class Dialog implements AfterViewInit {
  @Input() heading = '';
  @Output() closed = new EventEmitter<void>();
  @ViewChild('d') private d!: ElementRef<HTMLDialogElement>;

  ngAfterViewInit(): void { this.d.nativeElement.showModal?.(); }
}
