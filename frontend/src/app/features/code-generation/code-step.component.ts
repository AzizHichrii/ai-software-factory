import { Component, EventEmitter, Input, OnChanges, Output, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';
import { ArtifactFile, ArtifactList } from '../../shared/models/api.models';
import { MermaidViewComponent } from '../../shared/components/mermaid-view.component';

/** Explorer of the generated files, per code version. */
@Component({
  selector: 'app-code-step',
  standalone: true,
  imports: [FormsModule, MermaidViewComponent],
  template: `
    <div class="between">
      <div class="actions">
        <button class="btn" type="button" [disabled]="busy" (click)="generate()">Générer / régénérer le code</button>
        <button class="btn secondary" type="button" [disabled]="busy || !list?.latestVersion" (click)="runTests()">Lancer les tests</button>
      </div>
      @if (list && list.latestVersion > 0) {
        <label class="small">Version
          <select [(ngModel)]="version" (change)="load()">
            @for (v of versionsList(); track v) {
              <option [ngValue]="v">v{{ v }}{{ v === list.latestVersion ? ' (dernière)' : '' }}</option>
            }
          </select>
        </label>
      }
    </div>
    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (info) {
      <p class="banner">{{ info }}</p>
    }
    @if (list && list.files.length > 0) {
      <div class="explorer">
        <aside class="card tree">
          <input placeholder="Filtrer les fichiers…" [(ngModel)]="filter">
          @for (f of filtered(); track f.id) {
            <button type="button" class="file" [class.active]="current?.id === f.id" (click)="open(f)" [title]="f.path">
              <span class="tag">{{ f.type }}</span> {{ f.path }}
            </button>
          }
          <p class="small muted">{{ list.files.length }} fichiers</p>
        </aside>
        <section class="card grow">
          @if (current; as c) {
            <div class="between">
              <strong class="mono">{{ c.path }}</strong>
              <span class="small muted">{{ c.producer }} · {{ c.sizeBytes }} o · sha256 {{ c.checksum.substring(0, 12) }}…</span>
            </div>
            @if (c.path.endsWith('.mmd')) {
              <app-mermaid [source]="content" />
            }
            <pre class="code">{{ content }}</pre>
          } @else {
            <p class="muted">Sélectionnez un fichier.</p>
          }
        </section>
      </div>
    } @else if (list) {
      <p class="muted">Aucun code généré. Validez le modèle de données puis lancez la génération.</p>
    }
  `
})
export class CodeStepComponent implements OnChanges {
  private readonly factory = inject(FactoryService);
  @Input({ required: true }) projectId!: string;
  @Input() revision = 0;
  @Output() changed = new EventEmitter<void>();
  list: ArtifactList | null = null;
  version: number | null = null;
  current: ArtifactFile | null = null;
  content = '';
  filter = '';
  busy = false;
  error: string | null = null;
  info: string | null = null;

  ngOnChanges(): void {
    this.version = null;
    this.load();
  }

  versionsList(): number[] {
    return this.list ? Array.from({ length: this.list.latestVersion }, (_, i) => this.list!.latestVersion - i) : [];
  }

  filtered(): ArtifactFile[] {
    const f = this.filter.toLowerCase();
    return (this.list?.files ?? []).filter((x) => !f || x.path.toLowerCase().includes(f));
  }

  load(): void {
    this.factory.artifacts(this.projectId, this.version ?? undefined).subscribe({
      next: (l) => {
        this.list = l;
        this.version = l.version;
        this.current = null;
        const readme = l.files.find((f) => f.path === 'README.md');
        if (readme) this.open(readme);
      },
      error: (e: unknown) => (this.error = apiError(e))
    });
  }

  open(f: ArtifactFile): void {
    this.current = f;
    this.content = 'Chargement…';
    this.factory.artifactContent(f.id).subscribe({
      next: (c) => (this.content = c.content),
      error: (e: unknown) => (this.content = apiError(e))
    });
  }

  generate(): void {
    this.trigger(this.factory.generateCode(this.projectId), 'Génération du code lancée : suivez la progression dans la frise.');
  }

  runTests(): void {
    this.trigger(this.factory.runTests(this.projectId), 'Tests lancés dans l\'environnement isolé…');
  }

  private trigger(obs: ReturnType<FactoryService['generateCode']>, message: string): void {
    this.busy = true;
    this.error = null;
    obs.subscribe({
      next: () => {
        this.busy = false;
        this.info = message;
        this.changed.emit();
      },
      error: (e: unknown) => {
        this.busy = false;
        this.error = apiError(e);
      }
    });
  }
}
