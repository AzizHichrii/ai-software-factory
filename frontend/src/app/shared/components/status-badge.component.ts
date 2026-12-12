import { Component, Input } from '@angular/core';

const LABELS: Record<string, string> = {
  DRAFT: 'Brouillon', IN_PROGRESS: 'En cours', WAITING_FOR_APPROVAL: 'Validation attendue', COMPLETED: 'Terminé',
  FAILED: 'Échec', ARCHIVED: 'Archivé', RUNNING: 'En cours', WAITING_FOR_INPUT: 'Informations requises',
  CANCELLED: 'Annulé', PENDING: 'En attente', RETRYING: 'Relancé', PENDING_APPROVAL: 'À valider',
  NEEDS_INPUT: 'À compléter', APPROVED: 'Validé', REJECTED: 'Refusé', OBSOLETE: 'Obsolète', PASSED: 'Réussi',
  ERROR: 'Erreur', APPROVED_WITH_WARNINGS: 'Validé avec réserves', NEEDS_REVISION: 'À corriger',
  INDEXED: 'Indexé', PROCESSING: 'Traitement', UPLOADED: 'Téléversé'
};

@Component({
  selector: 'app-status',
  standalone: true,
  template: `<span class="badge" [class]="'badge ' + tone()">{{ label() }}</span>`
})
export class StatusBadgeComponent {
  @Input() value: string | null | undefined = null;

  label(): string {
    return this.value ? LABELS[this.value] ?? this.value : '—';
  }

  tone(): string {
    const v = this.value ?? '';
    if (['COMPLETED', 'APPROVED', 'PASSED', 'INDEXED'].includes(v)) return 'ok';
    if (['FAILED', 'REJECTED', 'ERROR', 'CANCELLED'].includes(v)) return 'ko';
    if (['WAITING_FOR_APPROVAL', 'PENDING_APPROVAL', 'NEEDS_INPUT', 'WAITING_FOR_INPUT', 'APPROVED_WITH_WARNINGS', 'NEEDS_REVISION'].includes(v)) return 'warn';
    if (['RUNNING', 'IN_PROGRESS', 'PROCESSING', 'RETRYING'].includes(v)) return 'run';
    return 'neutral';
  }
}
