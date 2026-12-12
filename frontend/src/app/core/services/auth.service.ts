import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { TokenResponse, User } from '../../shared/models/api.models';

const ACCESS = 'aif.access';
const REFRESH = 'aif.refresh';
const USER = 'aif.user';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly base = `${environment.apiUrl}/auth`;

  readonly user = signal<User | null>(this.read<User>(USER));
  readonly isAdmin = computed(() => this.user()?.role === 'ADMIN');

  get accessToken(): string | null {
    return this.storage(ACCESS);
  }

  get refreshToken(): string | null {
    return this.storage(REFRESH);
  }

  isLoggedIn(): boolean {
    return !!this.accessToken;
  }

  login(email: string, password: string): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${this.base}/login`, { email, password }).pipe(tap((t) => this.store(t)));
  }

  register(payload: { email: string; password: string; firstName: string; lastName: string }): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${this.base}/register`, payload).pipe(tap((t) => this.store(t)));
  }

  refresh(): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${this.base}/refresh`, { refreshToken: this.refreshToken }).pipe(tap((t) => this.store(t)));
  }

  me(): Observable<User> {
    return this.http.get<User>(`${this.base}/me`).pipe(tap((u) => this.setUser(u)));
  }

  setUser(user: User): void {
    this.user.set(user);
    this.write(USER, JSON.stringify(user));
  }

  logout(): void {
    for (const key of [ACCESS, REFRESH, USER]) {
      try {
        localStorage.removeItem(key);
      } catch {
        /* storage unavailable */
      }
    }
    this.user.set(null);
    this.router.navigate(['/login']);
  }

  private store(t: TokenResponse): void {
    this.write(ACCESS, t.accessToken);
    this.write(REFRESH, t.refreshToken);
    this.setUser(t.user);
  }

  private storage(key: string): string | null {
    try {
      return localStorage.getItem(key);
    } catch {
      return null;
    }
  }

  private write(key: string, value: string): void {
    try {
      localStorage.setItem(key, value);
    } catch {
      /* storage unavailable */
    }
  }

  private read<T>(key: string): T | null {
    const raw = this.storage(key);
    try {
      return raw ? (JSON.parse(raw) as T) : null;
    } catch {
      return null;
    }
  }
}
