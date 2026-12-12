import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AdminStats, User } from '../../shared/models/api.models';

@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin`;

  users(): Observable<User[]> {
    return this.http.get<User[]>(`${this.base}/users`);
  }

  updateUser(id: string, body: { enabled?: boolean; role?: string }): Observable<User> {
    return this.http.patch<User>(`${this.base}/users/${id}`, body);
  }

  stats(): Observable<AdminStats> {
    return this.http.get<AdminStats>(`${this.base}/stats`);
  }

  llm(): Observable<{ provider: string; model: string; prompts: Record<string, string> }> {
    return this.http.get<{ provider: string; model: string; prompts: Record<string, string> }>(`${this.base}/llm`);
  }
}
