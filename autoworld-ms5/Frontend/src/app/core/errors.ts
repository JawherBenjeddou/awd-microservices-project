import { HttpErrorResponse } from '@angular/common/http';

/** Turns a Spring ProblemDetail (or any HTTP error) into a readable French message. */
export function errorMessage(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    const body = err.error;
    if (body && typeof body === 'object') {
      const fieldErrors = body.errors ? Object.entries(body.errors).map(([f, m]) => `${f} : ${m}`).join(' · ') : '';
      return [body.detail, fieldErrors].filter(Boolean).join(' — ') || `Erreur ${err.status}`;
    }
    if (err.status === 0) return 'Serveur injoignable (Gateway démarrée ?)';
    if (err.status === 401) return 'Session expirée, reconnectez-vous';
    if (err.status === 403) return 'Accès refusé';
    return `Erreur ${err.status}`;
  }
  return 'Erreur inattendue';
}
