import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { apiError } from '../../core/services/api-error';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="auth-page">
      <form class="card auth-card" [formGroup]="form" (ngSubmit)="submit()">
        <h1>Créer un compte</h1>
        <div class="row">
          <div class="field"><label for="fn">Prénom</label><input id="fn" formControlName="firstName"></div>
          <div class="field"><label for="ln">Nom</label><input id="ln" formControlName="lastName"></div>
        </div>
        <div class="field"><label for="em">E-mail</label><input id="em" type="email" formControlName="email"></div>
        <div class="field">
          <label for="pw">Mot de passe</label>
          <input id="pw" type="password" formControlName="password" autocomplete="new-password">
          <small class="muted">8 caractères minimum, avec au moins une lettre et un chiffre.</small>
        </div>
        @if (error) {
          <p class="error">{{ error }}</p>
        }
        <button class="btn block" type="submit" [disabled]="form.invalid || loading">Créer le compte</button>
        <p class="muted center">Déjà inscrit ? <a routerLink="/login">Se connecter</a></p>
      </form>
    </div>
  `
})
export class RegisterComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  loading = false;
  error: string | null = null;
  readonly form = new FormGroup({
    firstName: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(100)] }),
    lastName: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(100)] }),
    email: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.email] }),
    password: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^(?=.*[A-Za-z])(?=.*\d).{8,100}$/)]
    })
  });

  submit(): void {
    this.loading = true;
    this.error = null;
    this.auth.register(this.form.getRawValue()).subscribe({
      next: () => this.router.navigate(['/dashboard']),
      error: (e: unknown) => {
        this.error = apiError(e);
        this.loading = false;
      }
    });
  }
}
