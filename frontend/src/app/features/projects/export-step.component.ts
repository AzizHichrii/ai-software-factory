import { Component, Input, inject } from '@angular/core';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';

@Component({
  selector: 'app-export-step',
  standalone: true,
  template: `
    <section class="card">
      <h3>Export du projet</h3>
      <p>L'archive ZIP contient le backend Spring Boot, le frontend Angular, les scripts SQL, la documentation
        (spécifications, architecture, modèle de données, diagrammes), les rapports de tests et de revue, un
        <code>docker-compose.yml</code> et un README de démarrage.</p>
      @if (error) {
        <p class="error">{{ error }}</p>
      }
      <button class="btn" type="button" [disabled]="loading" (click)="download()">
        {{ loading ? 'Préparation…' : 'Télécharger le ZIP' }}
      </button>
    </section>
  `
})
export class ExportStepComponent {
  private readonly factory = inject(FactoryService);
  @Input({ required: true }) projectId!: string;
  @Input() projectName = 'project';
  loading = false;
  error: string | null = null;

  download(): void {
    this.loading = true;
    this.error = null;
    this.factory.exportZip(this.projectId).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = this.projectName.replace(/[^A-Za-z0-9-]+/g, '-') + '.zip';
        a.click();
        URL.revokeObjectURL(url);
        this.loading = false;
      },
      error: (e: unknown) => {
        this.error = e instanceof Blob ? 'Export impossible' : apiError(e);
        this.loading = false;
      }
    });
  }
}
