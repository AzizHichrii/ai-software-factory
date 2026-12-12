import { Component, OnInit, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { apiError } from '../../core/services/api-error';
import { ProjectService } from '../../core/services/project.service';
import { Dashboard } from '../../shared/models/api.models';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink, DatePipe, StatusBadgeComponent],
  template: `
    <div class="page-header">
      <h2>Tableau de bord</h2>
      <a class="btn" routerLink="/projects/new">+ Nouveau projet</a>
    </div>
    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (data; as d) {
      <div class="stats">
        <div class="stat"><span>{{ d.totalProjects }}</span>Projets</div>
        <div class="stat"><span>{{ d.inProgress }}</span>En cours</div>
        <div class="stat"><span>{{ d.waitingForApproval }}</span>À valider</div>
        <div class="stat"><span>{{ d.completed }}</span>Terminés</div>
        <div class="stat"><span>{{ d.failed }}</span>En échec</div>
      </div>
      <div class="grid2">
        <section class="card">
          <h3>Projets récents</h3>
          @if (d.recentProjects.length === 0) {
            <p class="muted">Aucun projet. <a routerLink="/projects/new">Créez le premier.</a></p>
          }
          <ul class="list">
            @for (p of d.recentProjects; track p.id) {
              <li>
                <a [routerLink]="['/projects', p.id]">{{ p.name }}</a>
                <app-status [value]="p.status" />
                @if (p.currentStep) {
                  <span class="muted small">{{ p.currentStep }}</span>
                }
              </li>
            }
          </ul>
        </section>
        <section class="card">
          <h3>Dernières activités</h3>
          <ul class="list">
            @for (a of d.recentActivity; track $index) {
              <li><span class="mono small">{{ a.action }}</span> <span class="muted small">{{ a.createdAt | date: 'short' }}</span></li>
            }
          </ul>
        </section>
      </div>
    } @else if (!error) {
      <p>Chargement…</p>
    }
  `
})
export class DashboardComponent implements OnInit {
  private readonly projects = inject(ProjectService);
  data: Dashboard | null = null;
  error: string | null = null;

  ngOnInit(): void {
    this.projects.dashboard().subscribe({ next: (d) => (this.data = d), error: (e: unknown) => (this.error = apiError(e)) });
  }
}
