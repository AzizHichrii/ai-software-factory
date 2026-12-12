import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subscription, interval } from 'rxjs';
import { environment } from '../../../environments/environment';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';
import { ProjectService } from '../../core/services/project.service';
import { AgentExecution, Project, Workflow } from '../../shared/models/api.models';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';
import { WorkflowTimelineComponent } from '../../shared/components/workflow-timeline.component';
import { OverviewComponent } from './overview.component';
import { SpecStepComponent } from '../requirements/spec-step.component';
import { CodeStepComponent } from '../code-generation/code-step.component';
import { TestsStepComponent } from '../testing/tests-step.component';
import { ReviewStepComponent } from '../review/review-step.component';
import { ExportStepComponent } from './export-step.component';

type Tab = 'overview' | 'requirements' | 'architecture' | 'database' | 'code' | 'tests' | 'review' | 'export';

@Component({
  selector: 'app-project-detail',
  standalone: true,
  imports: [RouterLink, StatusBadgeComponent, WorkflowTimelineComponent, OverviewComponent, SpecStepComponent,
    CodeStepComponent, TestsStepComponent, ReviewStepComponent, ExportStepComponent],
  template: `
    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (project; as p) {
      <div class="page-header">
        <div>
          <h2>{{ p.name }} <app-status [value]="p.status" /></h2>
          <p class="muted small">{{ p.description }}</p>
        </div>
        <div class="actions">
          <a class="btn ghost" [routerLink]="['/projects', p.id, 'edit']">Modifier</a>
          @if (p.status !== 'ARCHIVED') {
            <button class="btn ghost" type="button" (click)="archive()">Archiver</button>
          }
          <button class="btn danger" type="button" (click)="remove()">Supprimer</button>
        </div>
      </div>
      <app-timeline [workflow]="workflow" [executions]="executions" />
      @if (workflow?.message) {
        <div class="banner" [class.warn]="workflow?.status !== 'COMPLETED'">{{ workflow?.message }}</div>
      }
      <nav class="tabs">
        @for (t of tabs; track t.id) {
          <button type="button" [class.active]="tab === t.id" (click)="tab = t.id">{{ t.label }}</button>
        }
      </nav>
      @switch (tab) {
        @case ('overview') {
          <app-overview [project]="p" [workflow]="workflow" [executions]="executions" (changed)="refresh()" />
        }
        @case ('requirements') {
          <app-spec-step [projectId]="p.id" collection="requirements" items="requirements" [revision]="revision" (changed)="refresh()" />
        }
        @case ('architecture') {
          <app-spec-step [projectId]="p.id" collection="architecture" items="architectures" [revision]="revision" (changed)="refresh()" />
        }
        @case ('database') {
          <app-spec-step [projectId]="p.id" collection="database-design" items="database-designs" [revision]="revision" (changed)="refresh()" />
        }
        @case ('code') {
          <app-code-step [projectId]="p.id" [revision]="revision" (changed)="refresh()" />
        }
        @case ('tests') {
          <app-tests-step [projectId]="p.id" [revision]="revision" (changed)="refresh()" />
        }
        @case ('review') {
          <app-review-step [projectId]="p.id" [revision]="revision" (changed)="refresh()" />
        }
        @case ('export') {
          <app-export-step [projectId]="p.id" [projectName]="p.name" />
        }
      }
    } @else if (!error) {
      <p>Chargement…</p>
    }
  `
})
export class ProjectDetailComponent implements OnInit, OnDestroy {
  private readonly projects = inject(ProjectService);
  private readonly factory = inject(FactoryService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private poll?: Subscription;

  readonly tabs: { id: Tab; label: string }[] = [
    { id: 'overview', label: 'Vue d’ensemble' }, { id: 'requirements', label: 'Exigences' },
    { id: 'architecture', label: 'Architecture' }, { id: 'database', label: 'Base de données' },
    { id: 'code', label: 'Code' }, { id: 'tests', label: 'Tests' }, { id: 'review', label: 'Revue' },
    { id: 'export', label: 'Export' }
  ];
  tab: Tab = 'overview';
  project: Project | null = null;
  workflow: Workflow | null = null;
  executions: AgentExecution[] = [];
  revision = 0;
  error: string | null = null;
  private lastFingerprint = '';

  ngOnInit(): void {
    this.refresh();
    this.poll = interval(environment.pollIntervalMs).subscribe(() => {
      if (this.workflow?.status === 'RUNNING') this.refresh();
    });
  }

  ngOnDestroy(): void {
    this.poll?.unsubscribe();
  }

  refresh(): void {
    const id = this.route.snapshot.paramMap.get('id')!;
    this.projects.get(id).subscribe({
      next: (p) => {
        this.project = p;
        if (!p.activeWorkflowId) {
          this.workflow = null;
          this.executions = [];
          return;
        }
        this.factory.workflow(p.activeWorkflowId).subscribe((w) => {
          this.workflow = w;
          this.factory.executions(w.id).subscribe((ex) => {
            this.executions = ex;
            const fingerprint = w.status + ex.map((e) => e.id + e.status).join();
            if (fingerprint !== this.lastFingerprint) {
              this.lastFingerprint = fingerprint;
              this.revision++;
            }
          });
        });
      },
      error: (e: unknown) => (this.error = apiError(e))
    });
  }

  archive(): void {
    if (!this.project || !confirm('Archiver ce projet ?')) return;
    this.projects.archive(this.project.id).subscribe({ next: (p) => (this.project = p), error: (e: unknown) => (this.error = apiError(e)) });
  }

  remove(): void {
    if (!this.project || !confirm('Supprimer définitivement ce projet et ses fichiers générés ?')) return;
    this.projects.delete(this.project.id).subscribe({
      next: () => this.router.navigate(['/projects']),
      error: (e: unknown) => (this.error = apiError(e))
    });
  }
}
