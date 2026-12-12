import { Component, EventEmitter, Input, OnChanges, Output, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';
import { TestResult } from '../../shared/models/api.models';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';

interface Case {
  classname: string;
  name: string;
  status: string;
  message: string | null;
}

@Component({
  selector: 'app-tests-step',
  standalone: true,
  imports: [DatePipe, StatusBadgeComponent],
  template: `
    <div class="actions">
      <button class="btn" type="button" [disabled]="busy" (click)="run()">Relancer les tests</button>
    </div>
    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (results.length === 0) {
      <p class="muted">Aucun résultat de test.</p>
    } @else {
      <table>
        <thead><tr><th>Date</th><th>Code</th><th>Statut</th><th>Backend compilé</th><th>Frontend</th><th>Tests</th><th>Durée</th><th></th></tr></thead>
        <tbody>
          @for (r of results; track r.id) {
            <tr [class.selected]="selected?.id === r.id">
              <td class="small">{{ r.createdAt | date: 'short' }}</td>
              <td>v{{ r.codeVersion }}</td>
              <td><app-status [value]="r.status" /></td>
              <td>{{ r.backendCompiled ? '✔' : '✘' }}</td>
              <td>{{ r.frontendBuilt === null ? '—' : r.frontendBuilt ? '✔' : '✘' }}</td>
              <td>{{ r.passedTests }} ✔ / {{ r.failedTests }} ✘ / {{ r.skippedTests }} ⏭ ({{ r.totalTests }})</td>
              <td class="small">{{ (r.durationMs / 1000).toFixed(1) }} s</td>
              <td><button class="btn ghost small" type="button" (click)="open(r)">Détails</button></td>
            </tr>
          }
        </tbody>
      </table>
    }
    @if (selected; as s) {
      <section class="card">
        <h3>Résultat v{{ s.codeVersion }} — <app-status [value]="s.status" /></h3>
        @if (coverage(s) !== null) {
          <p>Couverture de lignes : <strong>{{ coverage(s) }} %</strong></p>
        }
        @if (cases.length > 0) {
          <table>
            <thead><tr><th>Classe</th><th>Test</th><th>Statut</th><th>Message</th></tr></thead>
            <tbody>
              @for (c of cases; track $index) {
                <tr>
                  <td class="small mono">{{ c.classname }}</td><td class="small">{{ c.name }}</td>
                  <td><app-status [value]="c.status" /></td><td class="small">{{ c.message }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
        <h4>Journaux</h4>
        <pre class="code logs">{{ s.logs }}</pre>
      </section>
    }
  `
})
export class TestsStepComponent implements OnChanges {
  private readonly factory = inject(FactoryService);
  @Input({ required: true }) projectId!: string;
  @Input() revision = 0;
  @Output() changed = new EventEmitter<void>();
  results: TestResult[] = [];
  selected: TestResult | null = null;
  cases: Case[] = [];
  busy = false;
  error: string | null = null;

  ngOnChanges(): void {
    this.factory.testResults(this.projectId).subscribe({
      next: (r) => {
        this.results = r;
        if (r.length > 0) this.open(r[0]);
      },
      error: (e: unknown) => (this.error = apiError(e))
    });
  }

  open(r: TestResult): void {
    this.factory.testResult(r.id).subscribe((full) => {
      this.selected = full;
      try {
        this.cases = full.details ? ((JSON.parse(full.details) as { cases?: Case[] }).cases ?? []) : [];
      } catch {
        this.cases = [];
      }
    });
  }

  coverage(r: TestResult): string | null {
    try {
      const line = (JSON.parse(r.details ?? '{}') as { coverage?: { line?: number } }).coverage?.line;
      return line === undefined ? null : (line * 100).toFixed(1);
    } catch {
      return null;
    }
  }

  run(): void {
    this.busy = true;
    this.factory.runTests(this.projectId).subscribe({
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
