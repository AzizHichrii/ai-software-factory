import { Component, OnInit, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { apiError } from '../../core/services/api-error';
import { ProjectService } from '../../core/services/project.service';
import { Page, Project, ProjectStatus } from '../../shared/models/api.models';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';

@Component({
  selector: 'app-project-list',
  standalone: true,
  imports: [RouterLink, FormsModule, DatePipe, StatusBadgeComponent],
  template: `
    <div class="page-header">
      <h2>Projets</h2>
      <a class="btn" routerLink="/projects/new">+ Nouveau projet</a>
    </div>
    <div class="filters">
      <input placeholder="Rechercher par nom…" [(ngModel)]="q" (keyup.enter)="load(0)">
      <select [(ngModel)]="status" (change)="load(0)">
        <option value="">Tous les statuts</option>
        @for (s of statuses; track s) {
          <option [value]="s">{{ s }}</option>
        }
      </select>
      <button class="btn secondary" type="button" (click)="load(0)">Filtrer</button>
    </div>
    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (page; as p) {
      @if (p.content.length === 0) {
        <p class="muted">Aucun projet trouvé.</p>
      } @else {
        <table>
          <thead><tr><th>Nom</th><th>Statut</th><th>Étape</th><th>Type</th><th>Mis à jour</th></tr></thead>
          <tbody>
            @for (project of p.content; track project.id) {
              <tr>
                <td><a [routerLink]="['/projects', project.id]">{{ project.name }}</a></td>
                <td><app-status [value]="project.status" /></td>
                <td class="small">{{ project.currentStep ?? '—' }}</td>
                <td class="small">{{ project.appType }}</td>
                <td class="small">{{ project.updatedAt | date: 'short' }}</td>
              </tr>
            }
          </tbody>
        </table>
        <div class="pager">
          <button class="btn ghost" type="button" [disabled]="p.page === 0" (click)="load(p.page - 1)">‹ Précédent</button>
          <span>Page {{ p.page + 1 }} / {{ p.totalPages || 1 }}</span>
          <button class="btn ghost" type="button" [disabled]="p.page + 1 >= p.totalPages" (click)="load(p.page + 1)">Suivant ›</button>
        </div>
      }
    } @else if (!error) {
      <p>Chargement…</p>
    }
  `
})
export class ProjectListComponent implements OnInit {
  private readonly projects = inject(ProjectService);
  readonly statuses: ProjectStatus[] = ['DRAFT', 'IN_PROGRESS', 'WAITING_FOR_APPROVAL', 'COMPLETED', 'FAILED', 'ARCHIVED'];
  page: Page<Project> | null = null;
  q = '';
  status: ProjectStatus | '' = '';
  error: string | null = null;

  ngOnInit(): void {
    this.load(0);
  }

  load(pageIndex: number): void {
    this.projects.list(this.q.trim(), this.status, pageIndex).subscribe({
      next: (p) => (this.page = p),
      error: (e: unknown) => (this.error = apiError(e))
    });
  }
}
