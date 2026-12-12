import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { KnowledgeDocument, SearchHit } from '../../shared/models/api.models';

@Injectable({ providedIn: 'root' })
export class KnowledgeService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/knowledge`;

  list(): Observable<KnowledgeDocument[]> {
    return this.http.get<KnowledgeDocument[]>(`${this.base}/documents`);
  }

  upload(file: File, shared: boolean): Observable<KnowledgeDocument> {
    const form = new FormData();
    form.append('file', file);
    form.append('shared', String(shared));
    return this.http.post<KnowledgeDocument>(`${this.base}/documents`, form);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/documents/${id}`);
  }

  reindex(id: string): Observable<KnowledgeDocument> {
    return this.http.post<KnowledgeDocument>(`${this.base}/documents/${id}/reindex`, {});
  }

  search(query: string, k = 5): Observable<SearchHit[]> {
    return this.http.post<SearchHit[]>(`${this.base}/search`, { query, k });
  }

  seed(): Observable<KnowledgeDocument[]> {
    return this.http.post<KnowledgeDocument[]>(`${this.base}/seed`, {});
  }

  evaluate(queries: { question: string; expectedDocumentIds: string[] }[], k: number): Observable<Record<string, unknown>> {
    return this.http.post<Record<string, unknown>>(`${this.base}/evaluate`, { queries, k });
  }
}
