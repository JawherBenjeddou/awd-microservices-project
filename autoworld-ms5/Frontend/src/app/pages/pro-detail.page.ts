import { Component, OnInit, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { DAYS, Pro, STATUT_LABELS, TYPE_PRO_LABELS } from '../core/models';

@Component({
  selector: 'app-pro-detail',
  imports: [RouterLink, DatePipe],
  template: `
    <a routerLink="/recherche" class="back">← Retour à la recherche</a>
    @if (error()) { <div class="alert error">{{ error() }}</div> }
    @if (pro(); as p) {
      <section class="hero">
        <div>
          <h1>{{ p.raisonSociale }}</h1>
          <p class="muted">{{ typeLabels[p.type] }} · {{ p.adresse ? p.adresse + ', ' : '' }}{{ p.ville }}</p>
        </div>
        <span class="status big" [attr.data-s]="p.statut">{{ statutLabels[p.statut] }}</span>
      </section>

      <div class="grid two">
        <section class="card">
          <h2>Informations</h2>
          @if (p.description) { <p>{{ p.description }}</p> }
          <dl class="kv">
            <dt>Note</dt><dd>★ {{ p.noteMoyenne.toFixed(1) }} ({{ p.nombreAvis }} avis)</dd>
            <dt>Téléphone</dt><dd>{{ p.telephone || '—' }}</dd>
            @if (p.latitude != null) {
              <dt>Carte</dt>
              <dd><a [href]="'https://www.openstreetmap.org/?mlat=' + p.latitude + '&mlon=' + p.longitude + '#map=16/' + p.latitude + '/' + p.longitude"
                     target="_blank" rel="noopener">Voir sur OpenStreetMap</a></dd>
            }
          </dl>
        </section>

        <section class="card">
          <h2>Horaires</h2>
          <table class="hours readonly">
            @for (d of days; track d.value) {
              <tr>
                <td>{{ d.label }}</td>
                <td>{{ hoursFor(p, d.value) }}</td>
              </tr>
            }
          </table>
        </section>
      </div>

      <section class="card">
        <h2>Promotions</h2>
        <ul class="list">
          @for (pr of activePromos(p); track pr.id) {
            <li>
              <div>
                <strong>{{ pr.titre }}</strong> @if (pr.pourcentageRemise) { <span class="pill">-{{ pr.pourcentageRemise }}%</span> }
                <br /><span class="muted small">{{ pr.debut | date: 'dd/MM/yyyy' }} → {{ pr.fin | date: 'dd/MM/yyyy' }} · {{ pr.description }}</span>
              </div>
            </li>
          } @empty {
            <li class="muted">Aucune promotion en cours.</li>
          }
        </ul>
      </section>
    }
  `,
})
export class ProDetailPage implements OnInit {
  private readonly api = inject(ApiService);

  /** Route param :id (withComponentInputBinding) */
  readonly id = input.required<string>();

  protected readonly pro = signal<Pro | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly days = DAYS;
  protected readonly typeLabels = TYPE_PRO_LABELS;
  protected readonly statutLabels = STATUT_LABELS;

  ngOnInit(): void {
    this.api.getPro(+this.id()).subscribe({
      next: (p) => this.pro.set(p),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  hoursFor(p: Pro, day: string): string {
    const h = p.horaires.find((x) => x.jour === day);
    return h ? `${h.ouverture.slice(0, 5)} – ${h.fermeture.slice(0, 5)}` : 'Fermé';
  }

  activePromos(p: Pro) {
    return p.promotions.filter((x) => x.enCours);
  }
}
