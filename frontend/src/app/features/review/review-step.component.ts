import { Component, EventEmitter, Input, OnChanges, Output, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';
import { ReviewFinding, ReviewReport } from '../../shared/models/api.models';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';

interface ParsedReport {
  summary: string;
  conforming: string[];
  findings: ReviewFinding[];
  suggestions: string[];
  requirementCoverage?: { covered?: string[]; notCovered?: string[]; ratio?: number };
}

@Component({
  selector: 'app-review-step',
  standalone: true,
  imports: [DatePipe, StatusBadgeComponent],
  template: `
    <div class="actions">
      <button class="btn" type="button" [disabled]="busy" (click)="run()">Relancer la revue</button>
    </div>
    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (reports.length === 0) {
      <p class="muted">Aucun rapport de revue.</p>
    }
    @if (current; as r) {
      <section class="card">
        <div class="between">
          <h3>Décision : <app-status [value]="r.decision" /></h3>
          <span class="small muted">Code v{{ r.codeVersion }} · {{ r.createdAt | date: 'short' }}</span>
        </div>
        <div class="stats small-stats">
          <div class="stat ko"><span>{{ r.criticalCount }}</span>Critiques</div>
          <div class="stat warn"><span>{{ r.majorCount }}</span>Majeurs</div>
          <div class="stat"><span>{{ r.warningCount }}</span>Avertissements</div>
          @if (parsed?.requirementCoverage?.ratio !== undefined) {
            <div class="stat ok"><span>{{ ((parsed?.requirementCoverage?.ratio ?? 0) * 100).toFixed(0) }} %</span>Exigences couvertes</div>
          }
        </div>
        @if (parsed; as p) {
          <h4>Résumé</h4>
          <p>{{ p.summary }}</p>
          <h4>Points conformes</h4>
          <ul>
            @for (c of p.conforming; track $index) {
              <li>✔ {{ c }}</li>
            }
          </ul>
          <h4>Problèmes</h4>
          @if (p.findings.length === 0) {
            <p class="muted">Aucun.</p>
          }
          <table>
            <tbody>
              @for (f of p.findings; track $index) {
                <tr>
                  <td><span class="badge" [class]="'badge sev-' + f.severity">{{ f.severity }}</span></td>
                  <td class="small">{{ f.category }}</td>
                  <td>{{ f.message }}
                    @if (f.file) {
                      <div class="mono small muted">{{ f.file }}</div>
                    }
                    @if (f.recommendation) {
                      <div class="small">→ {{ f.recommendation }}</div>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
          <h4>Suggestions</h4>
          <ul>
            @for (s of p.suggestions; track $index) {
              <li>{{ s }}</li>
            }
          </ul>
          <p class="small muted">La décision repose sur la compilation, les tests et des contrôles déterministes ; le LLM ne fait que résumer.</p>
        }
      </section>
      @if (reports.length > 1) {
        <h4>Historique</h4>
        <ul class="list">
          @for (h of reports; track h.id) {
            <li><button class="link" type="button" (click)="select(h)">v{{ h.codeVersion }} — {{ h.decision }}</button>
              <span class="muted small">{{ h.createdAt | date: 'short' }}</span></li>
          }
        </ul>
      }
    }
  `
})
export class ReviewStepComponent implements OnChanges {
  private readonly factory = inject(FactoryService);
  @Input({ required: true }) projectId!: string;
  @Input() revision = 0;
  @Output() changed = new EventEmitter<void>();
  reports: ReviewReport[] = [];
  current: ReviewReport | null = null;
  parsed: ParsedReport | null = null;
  busy = false;
  error: string | null = null;

  ngOnChanges(): void {
    this.factory.reviews(this.projectId).subscribe({
      next: (r) => {
        this.reports = r;
        if (r.length) this.select(r[0]);
      },
      error: (e: unknown) => (this.error = apiError(e))
    });
  }

  select(r: ReviewReport): void {
    this.current = r;
    try {
      this.parsed = JSON.parse(r.report) as ParsedReport;
    } catch {
      this.parsed = null;
    }
  }

  run(): void {
    this.busy = true;
    this.factory.review(this.projectId).subscribe({
      next: () => {
        this.busy = false;
        this.changed.emit();
      },
      error: (e: unknown) => {
        this.busy = false;
        this.error = apiError(e);
      }
    });
  }
}
