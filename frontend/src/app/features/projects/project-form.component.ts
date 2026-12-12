import { Component, OnInit, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';
import { ProjectService } from '../../core/services/project.service';
import { AppType, Project } from '../../shared/models/api.models';

const DRAFT_KEY = 'aif.project-draft';
const EXAMPLE = `Je souhaite une application de gestion des ressources humaines permettant de gérer les employés, les départements, les demandes de congé et leur validation par les responsables. Un employé peut consulter son profil et créer une demande de congé. Un responsable peut accepter ou refuser les demandes de son équipe. Un administrateur peut gérer les employés et les départements.`;

@Component({
  selector: 'app-project-form',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="page-header">
      <h2>{{ id ? 'Modifier le projet' : 'Nouveau projet' }}</h2>
      <a routerLink="/projects">Retour</a>
    </div>
    <form class="card wide" [formGroup]="form" (ngSubmit)="save(false)">
      <div class="row">
        <div class="field grow"><label for="name">Nom *</label><input id="name" formControlName="name" maxlength="120"></div>
        <div class="field">
          <label for="type">Type d'application *</label>
          <select id="type" formControlName="appType">
            <option value="WEB_WITH_API">Application web avec API</option>
            <option value="WEB">Application web</option>
            <option value="API">API</option>
          </select>
        </div>
        <div class="field">
          <label for="lang">Langue des livrables</label>
          <select id="lang" formControlName="language"><option value="fr">Français</option><option value="en">English</option></select>
        </div>
      </div>
      <div class="field"><label for="desc">Description</label><input id="desc" formControlName="description" maxlength="2000"></div>
      <div class="field"><label>Stack cible</label><input [value]="stack" disabled></div>
      <div class="field">
        <label for="need">Besoin métier * <span class="muted small">(30 à 8000 caractères)</span></label>
        <textarea id="need" rows="10" formControlName="initialPrompt" maxlength="8000" (input)="saveDraft()"></textarea>
        <div class="between small muted">
          <span>{{ form.controls.initialPrompt.value.length }} / 8000 caractères @if (!id) { · brouillon enregistré localement }</span>
          <button class="btn ghost small" type="button" (click)="useExample()">Utiliser l'exemple RH</button>
        </div>
      </div>
      @if (error) {
        <p class="error">{{ error }}</p>
      }
      <div class="actions">
        <button class="btn secondary" type="submit" [disabled]="form.invalid || saving">Enregistrer</button>
        @if (!id) {
          <button class="btn" type="button" [disabled]="form.invalid || saving" (click)="save(true)">Enregistrer et lancer l'analyse</button>
        }
      </div>
    </form>
  `
})
export class ProjectFormComponent implements OnInit {
  private readonly projects = inject(ProjectService);
  private readonly factory = inject(FactoryService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly stack = 'Spring Boot + Angular + PostgreSQL';
  id: string | null = null;
  saving = false;
  error: string | null = null;

  readonly form = new FormGroup({
    name: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(120)] }),
    description: new FormControl('', { nonNullable: true }),
    initialPrompt: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.minLength(30), Validators.maxLength(8000)] }),
    appType: new FormControl<AppType>('WEB_WITH_API', { nonNullable: true }),
    language: new FormControl('fr', { nonNullable: true })
  });

  ngOnInit(): void {
    this.id = this.route.snapshot.paramMap.get('id');
    if (this.id) {
      this.projects.get(this.id).subscribe({
        next: (p: Project) => this.form.patchValue({ ...p, description: p.description ?? '' }),
        error: (e: unknown) => (this.error = apiError(e))
      });
    } else {
      try {
        const draft = localStorage.getItem(DRAFT_KEY);
        if (draft) this.form.patchValue(JSON.parse(draft));
      } catch {
        /* no draft */
      }
    }
  }

  saveDraft(): void {
    if (this.id) return;
    try {
      localStorage.setItem(DRAFT_KEY, JSON.stringify(this.form.getRawValue()));
    } catch {
      /* storage unavailable */
    }
  }

  useExample(): void {
    this.form.patchValue({ name: this.form.controls.name.value || 'Gestion RH', initialPrompt: EXAMPLE });
    this.saveDraft();
  }

  save(launch: boolean): void {
    if (this.form.invalid || this.saving) return;
    this.saving = true;
    this.error = null;
    const v = this.form.getRawValue();
    const payload = { ...v, description: v.description || null, targetStack: this.stack };
    const request = this.id ? this.projects.update(this.id, payload) : this.projects.create(payload);
    request.subscribe({
      next: (p) => {
        try {
          localStorage.removeItem(DRAFT_KEY);
        } catch {
          /* ignore */
        }
        if (launch) {
          this.factory.startWorkflow(p.id).subscribe({
            next: () => this.router.navigate(['/projects', p.id]),
            error: (e: unknown) => {
              this.error = apiError(e);
              this.saving = false;
            }
          });
        } else {
          this.router.navigate(['/projects', p.id]);
        }
      },
      error: (e: unknown) => {
        this.error = apiError(e);
        this.saving = false;
      }
    });
  }
}
