import { Component } from '@angular/core';
import { AuthService } from '../auth/auth.service';

interface NavGroup {
  title: string;
  links: { path: string; icon: string; label: string }[];
}

/** Rahmen aller Seiten: Marke, Navigation in drei Gruppen und Konto in der Seitenleiste. */
@Component({
  selector: 'app-layout',
  standalone: false,
  templateUrl: './layout.html',
  styleUrl: './layout.css',
})
export class Layout {
  readonly groups: NavGroup[] = [
    { title: 'Spielbetrieb', links: [
      { path: '/', icon: 'overview', label: 'Übersicht' },
      { path: '/users', icon: 'users', label: 'Spieler' },
      { path: '/reports', icon: 'flag', label: 'Meldungen' },
      { path: '/feedback', icon: 'message', label: 'Feedback' },
    ] },
    { title: 'Inhalte', links: [
      { path: '/challenges', icon: 'trophy', label: 'Challenges' },
      { path: '/quiz', icon: 'quiz', label: 'Quiz' },
      { path: '/events', icon: 'calendar', label: 'Events' },
      { path: '/spots', icon: 'pin', label: 'Orte' },
    ] },
    { title: 'Projekt', links: [
      { path: '/roadmap', icon: 'roadmap', label: 'Roadmap' },
      { path: '/system', icon: 'pulse', label: 'System' },
      { path: '/erd', icon: 'database', label: 'Datenbank' },
    ] },
  ];

  constructor(public auth: AuthService) {}

  get initials(): string {
    return (this.auth.userName || '?').slice(0, 2).toUpperCase();
  }

  /** Handy: Das Menü ist eine Zeile zum Wischen, darum den aktiven Punkt in die Mitte rollen. */
  reveal(nav: HTMLElement, link: HTMLElement): void {
    if (typeof requestAnimationFrame === 'undefined') return; // Server
    requestAnimationFrame(() => {
      if (nav.scrollWidth <= nav.clientWidth) return;
      const n = nav.getBoundingClientRect(), l = link.getBoundingClientRect();
      nav.scrollLeft += l.left + l.width / 2 - (n.left + n.width / 2);
    });
  }

  logout(): void {
    this.auth.logout();
  }
}
