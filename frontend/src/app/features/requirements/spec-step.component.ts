import { Component, EventEmitter, Input, OnChanges, Output, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Observable } from 'rxjs';
import { apiError } from '../../core/services/api-error';
import { FactoryService } from '../../core/services/factory.service';
import { SpecCollection, SpecDocument, SpecItems, UmlDiagrams } from '../../shared/models/api.models';
import { MarkdownViewComponent } from '../../shared/components/markdown-view.component';
import { MermaidViewComponent } from '../../shared/components/mermaid-view.component';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';

const TITLES: Record<SpecCollection, string> = {
  requirements: 'Spécifications fonctionnelles',
  architecture: 'Architecture',
  'database-design': 'Modèle de données'
};

/**
 * Shared screen for the three validated deliverables: versions, rendering (Markdown, Mermaid, SQL),
 * editing (text or JSON), approval / rejection and regeneration with instructions.
 */
@Component({
  selector: 'app-spec-step',
  standalone: true,
  imports: [FormsModule, DatePipe, MarkdownViewComponent, MermaidViewComponent, StatusBadgeComponent],
  template: `
    <div class="spec-layout">
      <aside class="card versions">
        <h4>Versions</h4>
        @if (versions.length === 0) {
          <p class="muted small">Aucune version.</p>
        }
        @for (v of versions; track v.id) {
          <button type="button" class="version" [class.active]="selected?.id === v.id" (click)="select(v)">
            <strong>v{{ v.version }}</strong> <app-status [value]="v.status" />
            <span class="muted small">{{ v.source === 'USER' ? 'modifiée' : 'agent' }} · {{ v.createdAt | date: 'short' }}</span>
          </button>
        }
        <hr>
        <label class="small" for="instr">Instructions pour (re)générer</label>
        <textarea id="instr" rows="5" [(ngModel)]="instructions" maxlength="8000"
                  placeholder="Réponses aux questions ouvertes, corrections attendues…"></textarea>
        <button class="btn block" type="button" [disabled]="busy" (click)="generate()">
          {{ versions.length ? 'Régénérer' : 'Générer' }}
        </button>
      </aside>
      <section class="card grow">
        <div class="between">
          <h3>{{ title }} @if (selected) { <span class="muted">v{{ selected.version }}</span> }</h3>
          @if (selected) {
            <div class="actions">
              @if (canDecide()) {
                <input class="comment" placeholder="Commentaire (optionnel)" [(ngModel)]="comment">
                <button class="btn" type="button" [disabled]="busy" (click)="approve()">Valider</button>
                <button class="btn danger" type="button" [disabled]="busy" (click)="reject()">Refuser</button>
              }
              <button class="btn ghost" type="button" (click)="toggleEdit()">{{ editing ? 'Annuler' : 'Modifier' }}</button>
              @if (selected.hasRawOutput) {
                <button class="btn ghost" type="button" (click)="showRaw()">Sortie brute</button>
              }
            </div>
          }
        </div>
        @if (error) {
          <p class="error">{{ error }}</p>
        }
        @if (info) {
          <p class="banner">{{ info }}</p>
        }
        @if (selected; as s) {
          @if (s.status === 'NEEDS_INPUT') {
            <p class="banner warn">Le besoin n'est pas assez précis : répondez aux questions ouvertes dans les instructions puis régénérez (ou validez tel quel).</p>
          }
          @if (s.status === 'OBSOLETE') {
            <p class="banner warn">Cette version est obsolète (une étape amont a été modifiée).</p>
          }
          @if (editing) {
            <div class="tabs small">
              <button type="button" [class.active]="editMode === 'md'" (click)="editMode = 'md'">Texte (Markdown)</button>
              <button type="button" [class.active]="editMode === 'json'" (click)="editMode = 'json'">Contenu structuré (JSON)</button>
            </div>
            @if (editMode === 'md') {
              <textarea class="editor" rows="24" [(ngModel)]="draftMd"></textarea>
            } @else {
              <textarea class="editor mono" rows="24" [(ngModel)]="draftJson"></textarea>
              <p class="small muted">Le JSON est revalidé avec le même schéma que la sortie de l'agent ; le texte est régénéré.</p>
            }
            <button class="btn" type="button" [disabled]="busy" (click)="saveEdit()">Enregistrer une nouvelle version</button>
          } @else if (raw !== null) {
            <pre class="code">{{ raw }}</pre>
          } @else {
            @if (collection === 'database-design' && s.diagramSource) {
              <h4>Diagramme ERD</h4>
              <app-mermaid [source]="s.diagramSource" />
            }
            <app-markdown [text]="s.content" />
            @if (collection === 'architecture' && uml) {
              <h3>Diagrammes UML</h3>
              <h4>Diagramme de cas d'utilisation <span class="muted small">(exigences v{{ uml.requirementsVersion }})</span></h4>
              @if (uml.useCase) {
                <app-mermaid [source]="uml.useCase" />
              } @else {
                <p class="muted small">Disponible après la génération des exigences.</p>
              }
              <h4>Diagramme de classes @if (uml.dataModelVersion) { <span class="muted small">(modèle de données v{{ uml.dataModelVersion }})</span> }</h4>
              @if (uml.classDiagram) {
                <app-mermaid [source]="uml.classDiagram" />
              } @else {
                <p class="muted small">Disponible après la génération du modèle de données (étape suivante).</p>
              }
              <h4>Diagramme de séquence — création d'un enregistrement</h4>
              @if (uml.sequence) {
                <app-mermaid [source]="uml.sequence" />
              } @else {
                <p class="muted small">Disponible après la génération du modèle de données (étape suivante).</p>
              }
            }
          }
        } @else {
          <p class="muted">Lancez le workflow ou cliquez sur « Générer ».</p>
        }
      </section>
    </div>
  `
})
export class SpecStepComponent implements OnChanges {
  private readonly factory = inject(FactoryService);
  @Input({ required: true }) projectId!: string;
  @Input({ required: true }) collection!: SpecCollection;
  @Input({ required: true }) items!: SpecItems;
  @Input() revision = 0;
  @Output() changed = new EventEmitter<void>();

  versions: SpecDocument[] = [];
  selected: SpecDocument | null = null;
  instructions = '';
  comment = '';
  editing = false;
  editMode: 'md' | 'json' = 'md';
  draftMd = '';
  draftJson = '';
  raw: string | null = null;
  uml: UmlDiagrams | null = null;
  busy = false;
  error: string | null = null;
  info: string | null = null;

  get title(): string {
    return TITLES[this.collection];
  }

  ngOnChanges(): void {
    this.load();
  }

  load(): void {
    this.factory.versions(this.projectId, this.collection).subscribe({
      next: (v) => {
        this.versions = v;
        const keep = this.selected ? v.find((x) => x.id === this.selected!.id) : undefined;
        this.selected = keep ?? v[0] ?? null;
      },
      error: (e: unknown) => (this.error = apiError(e))
    });
    if (this.collection === 'architecture') {
      this.factory.uml(this.projectId).subscribe({ next: (u) => (this.uml = u), error: () => (this.uml = null) });
    }
  }

  select(v: SpecDocument): void {
    this.selected = v;
    this.editing = false;
    this.raw = null;
  }

  canDecide(): boolean {
    return !!this.selected && this.selected.id === this.versions[0]?.id
      && (this.selected.status === 'PENDING_APPROVAL' || this.selected.status === 'NEEDS_INPUT');
  }

  toggleEdit(): void {
    this.editing = !this.editing;
    this.raw = null;
    if (this.editing && this.selected) {
      this.draftMd = this.selected.content ?? '';
      this.draftJson = this.selected.structuredContent ?? '';
    }
  }

  showRaw(): void {
    if (!this.selected) return;
    if (this.raw !== null) {
      this.raw = null;
      return;
    }
    this.factory.raw(this.items, this.selected.id).subscribe({ next: (r) => (this.raw = r.rawOutput), error: (e: unknown) => (this.error = apiError(e)) });
  }

  saveEdit(): void {
    if (!this.selected) return;
    const body = this.editMode === 'md' ? { content: this.draftMd } : { structuredContent: this.draftJson };
    this.act(this.factory.edit(this.items, this.selected.id, body), 'Nouvelle version enregistrée.', () => (this.editing = false));
  }

  approve(): void {
    if (!this.selected) return;
    this.act(this.factory.approve(this.items, this.selected.id, this.comment), 'Version validée : l\'étape suivante démarre.');
  }

  reject(): void {
    if (!this.selected) return;
    this.act(this.factory.reject(this.items, this.selected.id, this.comment), 'Version refusée : ajoutez des instructions et régénérez.');
  }

  generate(): void {
    this.act(this.factory.generate(this.projectId, this.collection, this.instructions || null), 'Génération lancée…');
  }

  private act(obs: Observable<unknown>, message: string, then?: () => void): void {
    this.busy = true;
    this.error = null;
    this.info = null;
    obs.subscribe({
      next: () => {
        this.busy = false;
        this.info = message;
        this.comment = '';
        then?.();
        this.load();
        this.changed.emit();
      },
      error: (e: unknown) => {
        this.busy = false;
        this.error = apiError(e);
      }
    });
  }
}
