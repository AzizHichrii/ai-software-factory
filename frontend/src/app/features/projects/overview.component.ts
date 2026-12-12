import { Component, EventEmitter, Input, Output, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Observable } from 'rxjs';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';
import { AgentExecution, Project, Workflow } from '../../shared/models/api.models';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';

@Component({
  selector: 'app-overview',
  standalone: true,
  imports: [DatePipe, StatusBadgeComponent],
  template: `
    <div class="grid2">
      <section class="card">
        <h3>Besoin métier</h3>
        <p class="prewrap">{{ project.initialPrompt }}</p>
        <p class="small muted">{{ project.appType }} · {{ project.targetStack }} · langue {{ project.language }}</p>
      </section>
      <section class="card">
        <h3>Workflow</h3>
        @if (workflow; as w) {
          <p>Statut : <app-status [value]="w.status" /> — étape : <strong>{{ w.currentStep ?? '—' }}</strong></p>
          <p class="small muted">Démarré {{ w.startedAt | date: 'short' }} · corrections : {{ w.correctionAttempts }}</p>
        } @else {
          <p class="muted">Aucun workflow lancé.</p>
        }
        @if (error) {
          <p class="error">{{ error }}</p>
        }
        <div class="actions">
          @if (!workflow || isTerminal(workflow)) {
            <button class="btn" type="button" [disabled]="busy" (click)="start()">Lancer le workflow complet</button>
          }
          @if (workflow && !isTerminal(workflow)) {
            <button class="btn danger" type="button" [disabled]="busy" (click)="cancel(workflow)">Annuler le workflow</button>
          }
        </div>
      </section>
    </div>
    <section class="card">
      <h3>Exécutions des agents</h3>
      @if (executions.length === 0) {
        <p class="muted">Aucune exécution.</p>
      } @else {
        <table>
          <thead><tr><th>Agent</th><th>Statut</th><th>Début</th><th>Durée</th><th>Modèle / prompt</th><th>Tokens</th><th>Résumé</th><th></th></tr></thead>
          <tbody>
            @for (e of executions; track e.id) {
              <tr>
                <td><strong>{{ e.agentType }}</strong> <span class="muted small">#{{ e.attempt }}</span></td>
                <td><app-status [value]="e.status" /></td>
                <td class="small">{{ e.startedAt | date: 'mediumTime' }}</td>
                <td class="small">{{ e.durationMs !== null ? (e.durationMs / 1000).toFixed(1) + ' s' : '…' }}</td>
                <td class="small">{{ e.modelName ?? '—' }} {{ e.promptVersion ?? '' }}</td>
                <td class="small">{{ e.tokensInput ?? 0 }} / {{ e.tokensOutput ?? 0 }}</td>
                <td class="small">
                  {{ summary(e) }}
                  @if (e.errorMessage) {
                    <div class="error">{{ e.errorMessage }}</div>
                  }
                  @for (w of warnings(e); track $index) {
                    <div class="warn-text">⚠ {{ w }}</div>
                  }
                </td>
                <td>
                  @if (e.status === 'FAILED' || e.status === 'CANCELLED') {
                    <button class="btn ghost small" type="button" (click)="retry(e)">Relancer</button>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
  `
})
export class OverviewComponent {
  private readonly factory = inject(FactoryService);
  @Input({ required: true }) project!: Project;
  @Input() workflow: Workflow | null = null;
  @Input() executions: AgentExecution[] = [];
  @Output() changed = new EventEmitter<void>();
  busy = false;
  error: string | null = null;

  isTerminal(w: Workflow): boolean {
    return ['COMPLETED', 'FAILED', 'CANCELLED'].includes(w.status);
  }

  summary(e: AgentExecution): string {
    try {
      return e.outputSummary ? (JSON.parse(e.outputSummary) as { summary?: string }).summary ?? '' : e.inputSummary ?? '';
    } catch {
      return '';
    }
  }

  warnings(e: AgentExecution): string[] {
    try {
      return e.warnings ? (JSON.parse(e.warnings) as string[]) : [];
    } catch {
      return [];
    }
  }

  start(): void {
    this.run(this.factory.startWorkflow(this.project.id));
  }

  cancel(w: Workflow): void {
    if (confirm('Annuler le workflow en cours ?')) this.run(this.factory.cancel(w.id));
  }

  retry(e: AgentExecution): void {
    this.run(this.factory.retry(e.id));
  }

  private run(obs: Observable<unknown>): void {
    this.busy = true;
    this.error = null;
    obs.subscribe({
      next: () => {
        this.busy = false;
        this.changed.emit();
      },
      error: (err: unknown) => {
        this.error = apiError(err);
        this.busy = false;
      }
    });
  }
}
