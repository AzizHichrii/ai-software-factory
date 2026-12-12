import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { apiError } from '../../core/services/api-error';
import { AuthService } from '../../core/services/auth.service';
import { ProfileService } from '../../core/services/profile.service';

@Component({
  selector: 'app-settings',
  standalone: true,
  imports: [FormsModule, DatePipe],
  template: `
    <h2>Paramètres</h2>
    <div class="grid2">
      <section class="card">
        <h3>Profil</h3>
        <p class="small muted">{{ auth.user()?.email }} · compte créé le {{ auth.user()?.createdAt | date: 'longDate' }}</p>
        <div class="field"><label for="fn">Prénom</label><input id="fn" [(ngModel)]="firstName"></div>
        <div class="field"><label for="ln">Nom</label><input id="ln" [(ngModel)]="lastName"></div>
        <button class="btn" type="button" (click)="saveProfile()">Enregistrer</button>
        @if (profileMsg) {
          <p class="small">{{ profileMsg }}</p>
        }
      </section>
      <section class="card">
        <h3>Mot de passe</h3>
        <div class="field"><label for="cur">Mot de passe actuel</label><input id="cur" type="password" [(ngModel)]="current"></div>
        <div class="field"><label for="new">Nouveau mot de passe</label><input id="new" type="password" [(ngModel)]="next"></div>
        <button class="btn" type="button" [disabled]="!current || !next" (click)="changePassword()">Modifier</button>
        @if (passwordMsg) {
          <p class="small">{{ passwordMsg }}</p>
        }
      </section>
    </div>
  `
})
export class SettingsComponent {
  readonly auth = inject(AuthService);
  private readonly profile = inject(ProfileService);
  firstName = this.auth.user()?.firstName ?? '';
  lastName = this.auth.user()?.lastName ?? '';
  current = '';
  next = '';
  profileMsg: string | null = null;
  passwordMsg: string | null = null;

  saveProfile(): void {
    this.profile.update(this.firstName, this.lastName).subscribe({
      next: (u) => {
        this.auth.setUser(u);
        this.profileMsg = 'Profil mis à jour.';
      },
      error: (e: unknown) => (this.profileMsg = apiError(e))
    });
  }

  changePassword(): void {
    this.profile.changePassword(this.current, this.next).subscribe({
      next: () => {
        this.passwordMsg = 'Mot de passe modifié.';
        this.current = this.next = '';
      },
      error: (e: unknown) => (this.passwordMsg = apiError(e))
    });
  }
}
