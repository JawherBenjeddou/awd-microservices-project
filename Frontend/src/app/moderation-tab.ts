import { ChangeDetectorRef, Component, inject, Input, OnDestroy, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { label, reasons, Report, request, Shell, stamp, whenFree } from './api';

// MS6 · Modération (Nader Ayedi): the administrator reads the reports users send about listings,
// rejects them or removes the listing, and follows the figures of the shared service.

/** GET admin/stats: one block per module of MS6. */
interface Stats {
  messagerie: { conversations: number; ouvertes: number; messages: number };
  paiements: {
    total: number;
    enAttente: number;
    payes: number;
    rembourses: number;
    annules: number;
    locations: number;
    commandesDePieces: number;
    montantEncaisse: number;
  };
  avis: { total: number; noteMoyenne: number | null };
  notifications: { total: number; nonLues: number };
  signalements: { total: number; enAttente: number; acceptes: number; rejetes: number };
}

@Component({
  selector: 'app-moderation-tab',
  imports: [FormsModule],
  templateUrl: './moderation-tab.html',
})
export class ModerationTab implements OnInit, OnDestroy {
  @Input({ required: true }) shell!: Shell;
  private changes = inject(ChangeDetectorRef);
  /** Timer of whenFree: a reload waiting for the request in progress to end. */
  waiting?: ReturnType<typeof setTimeout>;
  views = ['Signalements', 'Statistiques'];
  view = 'Signalements';
  label = label;
  stamp = stamp;
  reasons = reasons;
  statuses = ['EN_ATTENTE', 'ACCEPTE', 'REJETE'];
  private number = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });

  reports: Report[] = [];
  statusFilter = 'EN_ATTENTE';
  /** Report whose decision is being written. */
  deciding?: Report;
  comment = '';
  stats?: Stats;

  ngOnInit() {
    // After the first render: the shell shows its progress bar while the reports load.
    queueMicrotask(() => this.open(this.view));
  }
  ngOnDestroy() {
    clearTimeout(this.waiting);
  }

  /**
   * Runs an action through the shell (progress bar, notice, error). This component is only
   * re-rendered when it is marked: once now for the busy state, once when the action has ended.
   */
  private run(action: () => Promise<unknown>, success?: string | (() => string)) {
    const done = this.shell.run(action, success).finally(() => this.changes.markForCheck());
    this.changes.markForCheck();
    return done;
  }
  private api<T>(path: string, method = 'GET', body?: unknown) {
    return request<T>(this.shell.session.token, path, method, body);
  }
  format(value: number) {
    return this.number.format(value);
  }

  open(view: string) {
    if (this.shell.busy) return;
    this.view = view;
    this.deciding = undefined;
    this.run(async () => {
      if (view === 'Statistiques') this.stats = await this.api<Stats>('admin/stats');
      else await this.load();
    });
  }
  private async load() {
    this.reports = await this.api<Report[]>(
      'reports' + (this.statusFilter ? '?statut=' + this.statusFilter : ''),
    );
    if (this.deciding && !this.reports.some((r) => r.id === this.deciding!.id))
      this.deciding = undefined;
  }
  filter() {
    this.deciding = undefined;
    whenFree(this, () => this.run(() => this.load()));
  }
  decide(report: Report) {
    this.deciding = report;
    this.comment = '';
  }
  /**
   * RETIRER: MS6 publishes ListingRemoved; MS1 withdraws the listing and MS4 its attached offers.
   * REJETER: the report is closed and the listing stays on the market.
   */
  apply(decision: 'RETIRER' | 'REJETER') {
    const report = this.deciding!;
    this.run(
      async () => {
        await this.api(`reports/${report.id}/decision`, 'PUT', {
          decision,
          commentaire: this.comment.trim() || undefined,
        });
        this.deciding = undefined;
        await this.load();
      },
      decision === 'RETIRER'
        ? 'Annonce retirée du marché. Le vendeur et les auteurs des signalements sont prévenus.'
        : 'Signalement rejeté. Son auteur est prévenu.',
    );
  }
}
