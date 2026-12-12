import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Dashboard, Page, Project, ProjectPayload, ProjectStatus } from '../../shared/models/api.models';

@Injectable({ providedIn: 'root' })
export class ProjectService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/projects`;

  dashboard(): Observable<Dashboard> {
    return this.http.get<Dashboard>(`${environment.apiUrl}/dashboard`);
  }

  list(q: string, status: ProjectStatus | '', page = 0, size = 20): Observable<Page<Project>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (q) params = params.set('q', q);
    if (status) params = params.set('status', status);
    return this.http.get<Page<Project>>(this.base, { params });
  }

  get(id: string): Observable<Project> {
    return this.http.get<Project>(`${this.base}/${id}`);
  }

  create(payload: ProjectPayload): Observable<Project> {
    return this.http.post<Project>(this.base, payload);
  }

  update(id: string, payload: ProjectPayload): Observable<Project> {
    return this.http.put<Project>(`${this.base}/${id}`, payload);
  }

  archive(id: string): Observable<Project> {
    return this.http.post<Project>(`${this.base}/${id}/archive`, {});
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
}
