import { Component, OnInit, inject } from '@angular/core';
import { DatePipe, KeyValuePipe } from '@angular/common';
import { apiError } from '../../core/services/api-error';
import { AdminService } from '../../core/services/admin.service';
import { AuthService } from '../../core/services/auth.service';
import { AdminStats, User } from '../../shared/models/api.models';

@Component({
  selector: 'app-admin',
  standalone: true,
  imports: [DatePipe, KeyValuePipe],
  template: `
    <h2>Administration</h2>
    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (stats; as s) {
      <div class="stats">
        <div class="stat"><span>{{ s.users }}</span>Utilisateurs</div>
        <div class="stat"><span>{{ s.projects }}</span>Projets</div>
        <div class="stat"><span>{{ s.completedWorkflows }}/{{ s.workflows }}</span>Workflows terminés</div>
        <div class="stat"><span>{{ s.llmCalls }}</span>Appels LLM ({{ s.llmFailures }} échecs)</div>
        <div class="stat"><span>{{ s.tokensInput + s.tokensOutput }}</span>Tokens</div>
        <div class="stat"><span>{{ s.knowledgeDocuments }}</span>Documents RAG</div>
      </div>
    }
    @if (llm; as l) {
      <section class="card">
        <h3>Modèle LLM</h3>
        <p>Fournisseur <strong>{{ l.provider }}</strong> · modèle <strong>{{ l.model }}</strong></p>
        <p class="small">Prompts versionnés :
          @for (p of l.prompts | keyvalue; track p.key) {
            <span class="tag">{{ p.key }} {{ p.value }}</span>
          }
        </p>
      </section>
    }
    <section class="card">
      <h3>Utilisateurs</h3>
      <table>
        <thead><tr><th>Nom</th><th>E-mail</th><th>Rôle</th><th>Actif</th><th>Créé</th><th></th></tr></thead>
        <tbody>
          @for (u of users; track u.id) {
            <tr>
              <td>{{ u.firstName }} {{ u.lastName }}</td>
              <td>{{ u.email }}</td>
              <td>{{ u.role }}</td>
              <td>{{ u.enabled ? 'oui' : 'non' }}</td>
              <td class="small">{{ u.createdAt | date: 'short' }}</td>
              <td class="actions">
                @if (u.id !== auth.user()?.id) {
                  <button class="btn ghost small" type="button" (click)="toggle(u)">{{ u.enabled ? 'Désactiver' : 'Activer' }}</button>
                  <button class="btn ghost small" type="button" (click)="role(u)">{{ u.role === 'ADMIN' ? 'Passer USER' : 'Passer ADMIN' }}</button>
                }
              </td>
            </tr>
          }
        </tbody>
      </table>
    </section>
  `
})
export class AdminComponent implements OnInit {
  private readonly admin = inject(AdminService);
  readonly auth = inject(AuthService);
  users: User[] = [];
  stats: AdminStats | null = null;
  llm: { provider: string; model: string; prompts: Record<string, string> } | null = null;
  error: string | null = null;

  ngOnInit(): void {
    this.load();
    this.admin.stats().subscribe({ next: (s) => (this.stats = s), error: (e: unknown) => (this.error = apiError(e)) });
    this.admin.llm().subscribe({ next: (l) => (this.llm = l) });
  }

  load(): void {
    this.admin.users().subscribe({ next: (u) => (this.users = u), error: (e: unknown) => (this.error = apiError(e)) });
  }

  toggle(u: User): void {
    this.admin.updateUser(u.id, { enabled: !u.enabled }).subscribe({ next: () => this.load(), error: (e: unknown) => (this.error = apiError(e)) });
  }

  role(u: User): void {
    this.admin.updateUser(u.id, { role: u.role === 'ADMIN' ? 'USER' : 'ADMIN' }).subscribe({
      next: () => this.load(),
      error: (e: unknown) => (this.error = apiError(e))
    });
  }
}
