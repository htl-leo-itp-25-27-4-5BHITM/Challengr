import { ChangeDetectorRef, Component, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, of, switchMap, tap } from 'rxjs';

interface ChallengeRow { text: string; category: string; }

@Component({
  selector: 'app-challenges',
  standalone: false,
  templateUrl: './challenges.html',
  styleUrls: ['../admin-tools.css', './challenges.css'],
})
export class Challenges {
  private http = inject(HttpClient);
  private cd = inject(ChangeDetectorRef);

  private refresh$ = new BehaviorSubject<void>(undefined);
  readonly letters = ['A', 'B', 'C', 'D'];
  readonly error = signal<string | null>(null);

  readonly challenges = toSignal(
    this.refresh$.pipe(
      switchMap(() =>
        this.http.get<ChallengeRow[]>('/api/challenges').pipe(
          tap(() => this.error.set(null)),
          catchError(() => {
            this.error.set('Challenges konnten nicht geladen werden.');
            return of(null);
          }),
        ),
      ),
    ),
    { initialValue: null },
  );

  readonly categories = computed(() => {
    const grouped = new Map<string, ChallengeRow[]>();
    for (const c of this.challenges() ?? []) grouped.set(c.category, [...(grouped.get(c.category) ?? []), c]);
    return [...grouped].map(([name, items]) => ({ name, items }));
  });

  private readonly picked = signal<string | null>(null);
  /** Ohne Auswahl ist die erste Kategorie offen */
  readonly selected = computed(() => this.categories().find((c) => c.name === this.picked()) ?? this.categories()[0]);

  // Create form model
  createText = '';
  createCategory = '';
  createChoices: string[] = ['', '', '', ''];
  createCorrectIndex: number | null = null;
  createError: string | null = null;
  isCreating = false;

  selectCategory(name: string) {
    this.picked.set(name);
  }

  reload() {
    this.refresh$.next();
  }

  get isWissenSelected(): boolean {
    return (this.createCategory || '').toLowerCase() === 'wissen';
  }

  /** Was zum Speichern noch fehlt, sonst null */
  get missing(): string | null {
    if (!this.createCategory) return 'Noch keine Kategorie gewählt';
    if (!this.createText.trim()) return 'Der Text fehlt noch';
    if (this.isWissenSelected && this.createChoices.some((c) => !c.trim())) return 'Es fehlen noch Antworten';
    if (this.isWissenSelected && this.createCorrectIndex === null) return 'Noch keine richtige Antwort angekreuzt';
    return null;
  }

  async createChallenge() {
    this.createError = null;
    if (!this.createText.trim()) {
      this.createError = 'Text ist erforderlich.';
      return;
    }
    if (!this.createCategory.trim()) {
      this.createError = 'Kategorie ist erforderlich.';
      return;
    }

    const payload: any = {
      text: this.createText.trim(),
      category: this.createCategory.trim(),
    };

    if (this.isWissenSelected) {
      if (this.createChoices.some((c) => !c.trim())) {
        this.createError = 'Bitte alle 4 Antworten ausfüllen.';
        return;
      }
      if (
        this.createCorrectIndex == null ||
        this.createCorrectIndex < 0 ||
        this.createCorrectIndex > 3
      ) {
        this.createError = 'Bitte die richtige Antwort ankreuzen.';
        return;
      }
      payload.choices = this.createChoices.map((c) => c.trim());
      payload.correctIndex = this.createCorrectIndex;
    }

    this.isCreating = true;
    try {
      await this.http.post('/api/challenges', payload).toPromise();
      this.createText = '';
      this.createChoices = ['', '', '', ''];
      this.createCorrectIndex = null;
      this.picked.set(payload.category);
      this.showModal = false;
      this.refresh$.next();
    } catch (e: any) {
      this.createError = e?.error?.message ?? e?.message ?? 'Fehler beim Erstellen.';
    } finally {
      this.isCreating = false;
      this.cd.markForCheck();
    }
  }
  showModal = false;

  openModal() {
    this.createCategory = this.selected()?.name ?? '';
    this.createError = null;
    this.showModal = true;
  }

  closeModal() {
    this.showModal = false;
  }
}
