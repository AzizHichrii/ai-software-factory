import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AgentExecution, ArtifactList, ReviewReport, SpecCollection, SpecDocument, SpecItems, TestResult, UmlDiagrams, Workflow
} from '../../shared/models/api.models';

/** Workflow, agents, versioned deliverables, generated code, tests, reviews and export. */
@Injectable({ providedIn: 'root' })
export class FactoryService {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  startWorkflow(projectId: string): Observable<Workflow> {
    return this.http.post<Workflow>(`${this.api}/projects/${projectId}/workflows`, {});
  }

  workflow(id: string): Observable<Workflow> {
    return this.http.get<Workflow>(`${this.api}/workflows/${id}`);
  }

  executions(workflowId: string): Observable<AgentExecution[]> {
    return this.http.get<AgentExecution[]>(`${this.api}/workflows/${workflowId}/executions`);
  }

  cancel(workflowId: string): Observable<Workflow> {
    return this.http.post<Workflow>(`${this.api}/workflows/${workflowId}/cancel`, {});
  }

  retry(executionId: string): Observable<Workflow> {
    return this.http.post<Workflow>(`${this.api}/executions/${executionId}/retry`, {});
  }

  generate(projectId: string, collection: SpecCollection, instructions: string | null): Observable<Workflow> {
    return this.http.post<Workflow>(`${this.api}/projects/${projectId}/${collection}/generate`, { instructions });
  }

  versions(projectId: string, collection: SpecCollection): Observable<SpecDocument[]> {
    return this.http.get<SpecDocument[]>(`${this.api}/projects/${projectId}/${collection}`);
  }

  edit(items: SpecItems, id: string, body: { content?: string; structuredContent?: string }): Observable<SpecDocument> {
    return this.http.put<SpecDocument>(`${this.api}/${items}/${id}`, body);
  }

  approve(items: SpecItems, id: string, comment: string): Observable<SpecDocument> {
    return this.http.post<SpecDocument>(`${this.api}/${items}/${id}/approve`, { comment });
  }

  reject(items: SpecItems, id: string, comment: string): Observable<SpecDocument> {
    return this.http.post<SpecDocument>(`${this.api}/${items}/${id}/reject`, { comment });
  }

  raw(items: SpecItems, id: string): Observable<{ rawOutput: string }> {
    return this.http.get<{ rawOutput: string }>(`${this.api}/${items}/${id}/raw`);
  }

  uml(projectId: string): Observable<UmlDiagrams> {
    return this.http.get<UmlDiagrams>(`${this.api}/projects/${projectId}/uml`);
  }

  generateCode(projectId: string): Observable<Workflow> {
    return this.http.post<Workflow>(`${this.api}/projects/${projectId}/code/generate`, {});
  }

  runTests(projectId: string): Observable<Workflow> {
    return this.http.post<Workflow>(`${this.api}/projects/${projectId}/tests/run`, {});
  }

  review(projectId: string): Observable<Workflow> {
    return this.http.post<Workflow>(`${this.api}/projects/${projectId}/review`, {});
  }

  artifacts(projectId: string, version?: number): Observable<ArtifactList> {
    let params = new HttpParams();
    if (version) params = params.set('version', version);
    return this.http.get<ArtifactList>(`${this.api}/projects/${projectId}/artifacts`, { params });
  }

  artifactContent(id: string): Observable<{ path: string; contentType: string; content: string }> {
    return this.http.get<{ path: string; contentType: string; content: string }>(`${this.api}/artifacts/${id}/content`);
  }

  testResults(projectId: string): Observable<TestResult[]> {
    return this.http.get<TestResult[]>(`${this.api}/projects/${projectId}/test-results`);
  }

  testResult(id: string): Observable<TestResult> {
    return this.http.get<TestResult>(`${this.api}/test-results/${id}`);
  }

  reviews(projectId: string): Observable<ReviewReport[]> {
    return this.http.get<ReviewReport[]>(`${this.api}/projects/${projectId}/review-reports`);
  }

  exportZip(projectId: string, version?: number): Observable<Blob> {
    let params = new HttpParams();
    if (version) params = params.set('version', version);
    return this.http.get(`${this.api}/projects/${projectId}/export`, { params, responseType: 'blob' });
  }
}
