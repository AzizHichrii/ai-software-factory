import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { apiError } from '../../core/services/api-error';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="auth-page">
      <form class="card auth-card" [formGroup]="form" (ngSubmit)="submit()">
        <h1>AI Software Factory</h1>
        <p class="muted">Connectez-vous pour gérer vos projets.</p>
        <div class="field">
          <label for="email">E-mail</label>
          <input id="email" type="email" formControlName="email" autocomplete="username">
        </div>
        <div class="field">
          <label for="password">Mot de passe</label>
          <input id="password" type="password" formControlName="password" autocomplete="current-password">
        </div>
        @if (error) {
          <p class="error">{{ error }}</p>
        }
        <button class="btn block" type="submit" [disabled]="form.invalid || loading">
          {{ loading ? 'Connexion…' : 'Se connecter' }}
        </button>
        <p class="muted center">Pas de compte ? <a routerLink="/register">Créer un compte</a></p>
      </form>
    </div>
  `
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  loading = false;
  error: string | null = null;
  readonly form = new FormGroup({
    email: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.email] }),
    password: new FormControl('', { nonNullable: true, validators: [Validators.required] })
  });

  submit(): void {
    this.loading = true;
    this.error = null;
    const { email, password } = this.form.getRawValue();
    this.auth.login(email, password).subscribe({
      next: () => this.router.navigate(['/dashboard']),
      error: (e: unknown) => {
        this.error = apiError(e);
        this.loading = false;
      }
    });
  }
}
