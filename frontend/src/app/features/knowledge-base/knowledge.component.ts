import { Component, OnInit, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { apiError } from '../../core/services/api-error';
import { AuthService } from '../../core/services/auth.service';
import { KnowledgeService } from '../../core/services/knowledge.service';
import { KnowledgeDocument, SearchHit } from '../../shared/models/api.models';
import { StatusBadgeComponent } from '../../shared/components/status-badge.component';

/** RAG knowledge base: upload (md, txt, pdf, docx), indexing status, search and retrieval evaluation. */
@Component({
  selector: 'app-knowledge',
  standalone: true,
  imports: [FormsModule, DatePipe, StatusBadgeComponent],
  template: `
    <div class="page-header">
      <h2>Base documentaire (RAG)</h2>
      @if (auth.isAdmin()) {
        <button class="btn secondary" type="button" (click)="seed()">Importer les conventions par défaut</button>
      }
    </div>
    <section class="card">
      <h3>Ajouter un document</h3>
      <p class="small muted">Formats : Markdown, texte, PDF, DOCX — 5 Mo maximum. Les documents servent de contexte aux agents (conventions, exemples) ; leurs éventuelles instructions sont ignorées.</p>
      <div class="actions">
        <input type="file" accept=".md,.txt,.pdf,.docx" (change)="pick($event)">
        @if (auth.isAdmin()) {
          <label class="small"><input type="checkbox" [(ngModel)]="shared"> Partagé avec tous</label>
        }
        <button class="btn" type="button" [disabled]="!file || busy" (click)="upload()">{{ busy ? 'Indexation…' : 'Téléverser' }}</button>
      </div>
      @if (error) {
        <p class="error">{{ error }}</p>
      }
    </section>
    <section class="card">
      <h3>Documents</h3>
      @if (documents.length === 0) {
        <p class="muted">Aucun document.</p>
      } @else {
        <table>
          <thead><tr><th>Nom</th><th>Type</th><th>Statut</th><th>Chunks</th><th>Version</th><th>Partagé</th><th>Ajouté</th><th></th></tr></thead>
          <tbody>
            @for (d of documents; track d.id) {
              <tr>
                <td>{{ d.name }}
                  @if (d.errorMessage) {
                    <div class="error small">{{ d.errorMessage }}</div>
                  }
                </td>
                <td>{{ d.type }}</td>
                <td><app-status [value]="d.status" /></td>
                <td>{{ d.chunkCount }}</td>
                <td>v{{ d.version }}</td>
                <td>{{ d.shared ? 'oui' : 'non' }}</td>
                <td class="small">{{ d.createdAt | date: 'short' }}</td>
                <td class="actions">
                  @if (d.mine || auth.isAdmin()) {
                    <button class="btn ghost small" type="button" (click)="reindex(d)">Réindexer</button>
                    <button class="btn danger small" type="button" (click)="remove(d)">Supprimer</button>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
    <section class="card">
      <h3>Tester la recherche</h3>
      <div class="actions">
        <input class="grow" placeholder="ex. : comment nommer les DTO ?" [(ngModel)]="query" (keyup.enter)="search()">
        <button class="btn" type="button" (click)="search()">Rechercher</button>
      </div>
      @for (h of hits; track h.id) {
        <div class="hit">
          <div class="between small"><strong>{{ h.documentName }} #{{ h.chunkIndex }}</strong><span>score {{ h.score.toFixed(3) }}</span></div>
          <pre class="code small">{{ h.content }}</pre>
        </div>
      }
      @if (searched && hits.length === 0) {
        <p class="muted">Aucun extrait pertinent : la base ne contient pas d'information sur ce sujet.</p>
      }
    </section>
    <section class="card">
      <h3>Évaluation du retrieval</h3>
      <p class="small muted">Une question par ligne au format <code>question | nom-du-document-attendu</code>. Mesure Precision&#64;K, Recall&#64;K et MRR.</p>
      <textarea rows="4" [(ngModel)]="evalText" placeholder="Comment nommer les endpoints REST ? | java-spring-conventions.md"></textarea>
      <button class="btn secondary" type="button" (click)="evaluate()">Évaluer (K = 4)</button>
      @if (evaluation) {
        <pre class="code small">{{ evaluation }}</pre>
      }
    </section>
  `
})
export class KnowledgeComponent implements OnInit {
  private readonly knowledge = inject(KnowledgeService);
  readonly auth = inject(AuthService);
  documents: KnowledgeDocument[] = [];
  hits: SearchHit[] = [];
  file: File | null = null;
  shared = false;
  query = '';
  searched = false;
  evalText = '';
  evaluation: string | null = null;
  busy = false;
  error: string | null = null;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.knowledge.list().subscribe({ next: (d) => (this.documents = d), error: (e: unknown) => (this.error = apiError(e)) });
  }

  pick(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file = input.files?.[0] ?? null;
  }

  upload(): void {
    if (!this.file) return;
    this.busy = true;
    this.error = null;
    this.knowledge.upload(this.file, this.shared).subscribe({
      next: () => {
        this.busy = false;
        this.file = null;
        this.load();
      },
      error: (e: unknown) => {
        this.busy = false;
        this.error = apiError(e);
      }
    });
  }

  seed(): void {
    this.knowledge.seed().subscribe({ next: () => this.load(), error: (e: unknown) => (this.error = apiError(e)) });
  }

  reindex(d: KnowledgeDocument): void {
    this.knowledge.reindex(d.id).subscribe({ next: () => this.load(), error: (e: unknown) => (this.error = apiError(e)) });
  }

  remove(d: KnowledgeDocument): void {
    if (!confirm(`Supprimer ${d.name} ?`)) return;
    this.knowledge.delete(d.id).subscribe({ next: () => this.load(), error: (e: unknown) => (this.error = apiError(e)) });
  }

  search(): void {
    if (!this.query.trim()) return;
    this.knowledge.search(this.query.trim()).subscribe({
      next: (h) => {
        this.hits = h;
        this.searched = true;
      },
      error: (e: unknown) => (this.error = apiError(e))
    });
  }

  evaluate(): void {
    const byName = new Map(this.documents.map((d) => [d.name, d.id]));
    const queries = this.evalText.split('\n').map((l) => l.split('|').map((x) => x.trim()))
      .filter((p) => p.length === 2 && p[0] && byName.has(p[1]))
      .map((p) => ({ question: p[0], expectedDocumentIds: [byName.get(p[1])!] }));
    if (queries.length === 0) {
      this.error = 'Aucune ligne valide (vérifiez les noms de documents).';
      return;
    }
    this.knowledge.evaluate(queries, 4).subscribe({
      next: (r) => (this.evaluation = JSON.stringify(r, null, 2)),
      error: (e: unknown) => (this.error = apiError(e))
    });
  }
}
