import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="layout">
      <aside class="sidebar">
        <div class="brand">⚙️ AI Software Factory</div>
        <nav>
          <a routerLink="/dashboard" routerLinkActive="active">Tableau de bord</a>
          <a routerLink="/projects" routerLinkActive="active">Projets</a>
          <a routerLink="/knowledge" routerLinkActive="active">Base documentaire</a>
          <a routerLink="/settings" routerLinkActive="active">Paramètres</a>
          @if (auth.isAdmin()) {
            <a routerLink="/admin" routerLinkActive="active">Administration</a>
          }
        </nav>
      </aside>
      <div class="main">
        <header class="topbar">
          <span></span>
          <div class="user">
            <span>{{ auth.user()?.firstName }} {{ auth.user()?.lastName }}</span>
            <button class="btn ghost" type="button" (click)="auth.logout()">Déconnexion</button>
          </div>
        </header>
        <main class="content"><router-outlet /></main>
      </div>
    </div>
  `
})
export class ShellComponent {
  readonly auth = inject(AuthService);
}
