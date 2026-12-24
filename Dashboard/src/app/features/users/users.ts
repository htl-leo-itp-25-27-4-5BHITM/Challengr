import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { forkJoin } from 'rxjs';
import { FIGURES, RANK_COLORS } from '../../core/figure/figure';

interface Rank { name: string; min: number; max: number; color: string; }

interface PlayerRow {
  id: string;
  name: string;
  trophies: number;
  highestTrophies: number;
  points: number;
  character: string;
  figure: string;
  rank: string;
  rankColor: string;
  lastSeenAt: string | null;
  createdAt: string | null;
  invisible: boolean;
  banUntil: string | null;
  banReason: string | null;
  active: boolean;
}

const ACTIVE_DAYS = 7;

export interface AuditRow {
  id: number; createdAt: string; adminName: string; action: string; playerId: string | null; playerName: string | null;
  oldValue: string | null; newValue: string | null; reason: string | null;
}

/** Protokoll-Aktionen lesbar */
export const ACTIONS: Record<string, string> = {
  TROPHIES: 'Trophäen', COINS: 'Coins', RECORD: 'Rekord', BACKUP: 'Backup', QUIZ_NEW: 'Frage neu', QUIZ_EDIT: 'Frage geändert',
  QUIZ_ON: 'Frage aktiviert', QUIZ_OFF: 'Frage deaktiviert', QUIZ_REPORTS: 'Fragen-Meldungen erledigt', EVENT_NEW: 'Event neu',
  EVENT_EDIT: 'Event geändert', EVENT_DELETE: 'Event gelöscht', SPOT_HIDE: 'Ort ausgeblendet', SPOT_SHOW: 'Ort eingeblendet',
  SPOT_NEW: 'Eigener Ort neu', SPOT_EDIT: 'Eigener Ort geändert', SPOT_OFF: 'Eigener Ort aus', ANNOUNCE: 'Ankündigung',
  ANNOUNCE_END: 'Ankündigung beendet', DELETE: 'Konto gelöscht',
  // Riss-Wächter (ausgebaut 12/2026) – nur noch für alte Einträge im Protokoll
  BOSS_SPAWN: 'Riss geöffnet', BOSS_CLOSE: 'Riss geschlossen', CHECKPOINT_NEW: 'Checkpoint gesetzt', CHECKPOINT_END: 'Checkpoint entfernt',
};

/** Spieler suchen, ansehen und sperren. */
@Component({
  selector: 'app-users',
  templateUrl: './users.html',
  standalone: false,
  styleUrls: ['./users.css'],
})
export class Users implements OnInit {
  users: PlayerRow[] = [];
  filteredUsers: PlayerRow[] = [];
  selectedUser: PlayerRow | null = null;

  totalUsers = 0;
  activeUsers = 0;
  bannedUsers = 0;

  search = '';
  orderBy: 'trophies' | 'name' | 'lastSeen' = 'trophies';
  error: string | null = null;
  loaded = false;
  /** /users?id=… (Link aus den Meldungen) öffnet diesen Spieler */
  private readonly linkedId = inject(Router).parseUrl(inject(Router).url).queryParamMap.get('id');

  /** Korrektur von Trophäen/Coins (mit Pflicht-Grund, landet im Protokoll) */
  fixTrophies: number | null = null;
  fixCoins: number | null = null;
  fixResetRecord = false;
  fixReason = '';
  fixBusy = false;
  fixMessage: string | null = null;
  history: AuditRow[] = [];

  banHours = 24;
  banReason = '';
  banBusy = false;
  banMessage: string | null = null;
  deleteName = '';

  constructor(private http: HttpClient, private cd: ChangeDetectorRef) {}

  ngOnInit(): void { this.load(); }

  load(): void {
    this.error = null;
    forkJoin({
      players: this.http.get<any[]>('/api/players'),
      ranks: this.http.get<Rank[]>('/api/ranks'),
    }).subscribe({
      next: ({ players, ranks }) => {
        const sorted = [...ranks].sort((a, b) => a.min - b.min);
        const weekAgo = Date.now() - ACTIVE_DAYS * 86_400_000;
        this.users = players
          .filter((p) => p.id !== 'deleted-player')
          .map((p) => {
            const rank = [...sorted].reverse().find((r) => (p.trophies ?? 0) >= r.min) ?? sorted[0];
            return {
              id: p.id,
              name: p.name ?? '(ohne Namen)',
              trophies: p.trophies ?? 0,
              highestTrophies: p.highestTrophies ?? p.trophies ?? 0,
              points: p.points ?? 0,
              character: FIGURES[p.character ?? 'junge'] ?? p.character,
              figure: p.character ?? 'junge',
              rank: rank?.name ?? '–',
              rankColor: RANK_COLORS[rank?.color ?? 'gray'] ?? RANK_COLORS['gray'],
              lastSeenAt: p.lastSeenAt ?? null,
              createdAt: p.createdAt ?? null,
              invisible: !!p.invisible,
              banUntil: p.banUntil ?? null,
              banReason: p.banReason ?? null,
              active: !!p.lastSeenAt && new Date(p.lastSeenAt).getTime() > weekAgo,
            };
          });
        this.loaded = true;
        this.calculateStats();
        this.applyFilters();
        const wanted = this.users.find((u) => u.id === this.linkedId);
        if (wanted) this.selectUser(wanted);
        this.cd.detectChanges();
      },
      error: (err) => {
        this.error = err?.status === 403 ? 'Dieses Konto hat keine Admin-Rolle.' : 'Spieler konnten nicht geladen werden.';
        this.cd.detectChanges();
      },
    });
  }

  isBanned(user: PlayerRow | null): boolean {
    if (!user?.banUntil) return false;
    const t = new Date(user.banUntil).getTime();
    return Number.isFinite(t) && t > Date.now();
  }

  lastSeen(iso: string | null): string {
    if (!iso) return 'nie';
    const mins = Math.round((Date.now() - new Date(iso).getTime()) / 60000);
    if (mins < 5) return 'gerade aktiv';
    if (mins < 60) return `vor ${mins} min`;
    const h = Math.round(mins / 60);
    if (h < 24) return `vor ${h} h`;
    const d = Math.round(h / 24);
    return d === 1 ? 'vor 1 Tag' : `vor ${d} Tagen`;
  }

  selectUser(user: PlayerRow): void {
    this.selectedUser = user;
    this.banMessage = null;
    this.deleteName = '';
    this.fixTrophies = user.trophies;
    this.fixCoins = user.points;
    this.fixResetRecord = false;
    this.fixReason = '';
    this.fixMessage = null;
    this.loadHistory(user.id);
  }

  /** Schmale Fenster zeigen das Detail statt der Liste: an dessen Anfang springen */
  showDetails(layout: HTMLElement): void {
    if (window.innerWidth <= 960) setTimeout(() => layout.scrollIntoView({ block: 'start' }));
  }

  loadHistory(playerId: string): void {
    this.history = [];
    this.http.get<AuditRow[]>(`/api/admin/audit?playerId=${encodeURIComponent(playerId)}&limit=20`).subscribe({
      next: (rows) => { this.history = rows; this.cd.detectChanges(); },
      error: () => {},
    });
  }

  get fixChanged(): boolean {
    const u = this.selectedUser;
    return !!u && (this.fixTrophies !== u.trophies || this.fixCoins !== u.points || this.fixResetRecord);
  }

  saveFix(): void {
    const u = this.selectedUser;
    if (!u || this.fixBusy || !this.fixChanged || this.fixReason.trim().length < 3) return;
    this.fixBusy = true;
    this.fixMessage = null;
    this.http.post<{ trophies: number; highestTrophies: number; coins: number }>(
      `/api/admin/corrections/${encodeURIComponent(u.id)}`, {
        trophies: this.fixTrophies !== u.trophies ? this.fixTrophies : null,
        coins: this.fixCoins !== u.points ? this.fixCoins : null,
        resetRecord: this.fixResetRecord,
        reason: this.fixReason.trim(),
      }).subscribe({
      next: (r) => {
        u.trophies = r.trophies;
        u.highestTrophies = r.highestTrophies;
        u.points = r.coins;
        this.fixBusy = false;
        this.fixReason = '';
        this.fixResetRecord = false;
        this.fixMessage = 'Gespeichert und protokolliert.';
        this.loadHistory(u.id);
        this.applyFilters();
        this.cd.detectChanges();
      },
      error: (e) => {
        this.fixBusy = false;
        this.fixMessage = e?.error?.message ?? e?.error ?? 'Speichern fehlgeschlagen.';
        this.cd.detectChanges();
      },
    });
  }

  actionText(a: string): string {
    return ACTIONS[a] ?? a;
  }

  banSelected(): void {
    const user = this.selectedUser;
    const hours = Number(this.banHours);
    if (!user || this.banBusy || !Number.isFinite(hours) || hours <= 0) return;
    this.banBusy = true;
    this.http
      .post<any>(`/api/admin/players/${encodeURIComponent(user.id)}/ban`, {
        durationSeconds: Math.round(hours * 3600),
        reason: this.banReason || null,
      })
      .subscribe({
        next: (res) => this.afterBan(user, res, `${user.name} ist für ${hours} h gesperrt.`),
        error: () => this.afterBanError(),
      });
  }

  unbanSelected(): void {
    const user = this.selectedUser;
    if (!user || this.banBusy) return;
    this.banBusy = true;
    this.http.post<any>(`/api/admin/players/${encodeURIComponent(user.id)}/unban`, {}).subscribe({
      next: (res) => this.afterBan(user, res, `Sperre von ${user.name} aufgehoben.`),
      error: () => this.afterBanError(),
    });
  }

  /** Löschanfrage per E-Mail: wie „Konto löschen“ in der App, nur mit genau eingetipptem Namen. */
  deleteSelected(): void {
    const user = this.selectedUser;
    if (!user || this.banBusy || this.deleteName.trim() !== user.name) return;
    this.banBusy = true;
    this.http
      .delete(`/api/admin/accounts/${encodeURIComponent(user.id)}`, { params: { confirmName: this.deleteName.trim() } })
      .subscribe({
        next: () => {
          this.users = this.users.filter((u) => u.id !== user.id);
          this.applyFilters();
          this.selectedUser = null;
          this.banBusy = false;
          this.deleteName = '';
          this.calculateStats();
          this.cd.detectChanges();
        },
        error: () => this.afterBanError(),
      });
  }

  private afterBan(user: PlayerRow, res: any, message: string): void {
    user.banUntil = res?.banUntil ?? null;
    user.banReason = res?.banReason ?? null;
    this.banBusy = false;
    this.banMessage = message;
    this.calculateStats();
    this.cd.detectChanges();
  }

  private afterBanError(): void {
    this.banBusy = false;
    this.banMessage = 'Das hat nicht geklappt – bitte nochmal versuchen.';
    this.cd.detectChanges();
  }

  calculateStats(): void {
    this.totalUsers = this.users.length;
    this.activeUsers = this.users.filter((u) => u.active).length;
    this.bannedUsers = this.users.filter((u) => this.isBanned(u)).length;
  }

  applyFilters(): void {
    const q = this.search.trim().toLowerCase();
    this.filteredUsers = this.users
      .filter((u) => !q || u.name.toLowerCase().includes(q) || u.id.toLowerCase().includes(q))
      .sort((a, b) => {
        if (this.orderBy === 'name') return a.name.localeCompare(b.name, 'de');
        if (this.orderBy === 'lastSeen') return (b.lastSeenAt ?? '').localeCompare(a.lastSeenAt ?? '');
        return b.trophies - a.trophies;
      });
  }
}
