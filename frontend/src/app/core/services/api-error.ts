import { HttpErrorResponse } from '@angular/common/http';

/** Readable message from the backend's normalised error body. */
export function apiError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'Le serveur est injoignable.';
    }
    const body = error.error as { message?: string; fieldErrors?: Record<string, string> } | null;
    if (body?.fieldErrors) {
      return Object.entries(body.fieldErrors).map(([f, m]) => `${f} : ${m}`).join(' · ');
    }
    return body?.message ?? `Erreur ${error.status}`;
  }
  return 'Erreur inattendue';
}
