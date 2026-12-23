import { Component, Input } from '@angular/core';

/** Figuren-Ids → Namen (wie CharacterCatalog im Backend). Bilder: public/figuren/<id>.png */
export const FIGURES: Record<string, string> = {
  'junge': 'Junge', 'maedchen': 'Mädchen', 'sir-brecht': 'Sir Brecht', 'ragnar': 'Ragnar', 'hayato': 'Hayato',
  'kage': 'Kage', 'kai': 'Kai', 'merlo': 'Merlo', 'lyra': 'Lyra', 'kaeptn-rex': "Käpt'n Rex", 'crash-dummy': 'Crash-Test-Dummy',
  'frost': 'Frost', 'glitch': 'Glitch', 'sir-brecht-blitz': 'Blitzritter', 'kaeptn-rex-jaeger': 'Kopfgeldjäger',
};

/** Rang → Farbe wie in der App (TrophyRank.uiColor), für Text auf weißem Grund abgedunkelt */
export const RANK_COLORS: Record<string, string> = {
  gray: '#75656e', red: '#c92f45', green: '#1c8450', yellow: '#8f6b00', orange: '#b85a0a', purple: '#7447c4',
};

/** Rang-Namen → Farbe (Tabelle rank im Backend), für Daten, die nur den Namen liefern */
export const RANK_COLOR_BY_NAME: Record<string, string> = {
  Quitter: RANK_COLORS['gray'], Punchbag: RANK_COLORS['red'], Scrapper: RANK_COLORS['green'], Contender: RANK_COLORS['yellow'],
  Tryhard: RANK_COLORS['orange'], Brawler: RANK_COLORS['red'], Dueler: RANK_COLORS['purple'], Challengr: RANK_COLORS['yellow'],
};

/** Id einer Figur aus Id oder Namen, sonst null */
export function figureId(figure: string): string | null {
  return FIGURES[figure] ? figure : Object.keys(FIGURES).find((k) => FIGURES[k] === figure) ?? null;
}

/** Porträt einer Spielfigur. Nimmt Id oder Namen; bei unbekannten Figuren steht der Anfangsbuchstabe da. */
@Component({
  selector: 'app-figure',
  standalone: false,
  template: `
    <span class="figure" [style.width.px]="size" [style.height.px]="size" [style.fontSize.px]="size * 0.4">
      @if (id; as i) {
        <img [src]="'figuren/' + i + '.png'" alt="" [attr.width]="size" [attr.height]="size" loading="lazy" />
      } @else {
        {{ figure.slice(0, 1).toUpperCase() }}
      }
    </span>
  `,
  styles: [`
    :host { display: inline-flex; flex: none; }
    .figure { display: grid; place-items: center; overflow: hidden; border-radius: 30%; background: var(--surface-3);
              color: var(--text-2); font-family: var(--font-display); font-weight: 400; }
    img { display: block; width: 100%; height: 100%; object-fit: cover; }
  `],
})
export class Figure {
  @Input() figure = '';
  @Input() size = 36;

  get id(): string | null {
    return figureId(this.figure);
  }
}
