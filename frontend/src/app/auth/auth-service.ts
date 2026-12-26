import { HttpClient } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';
import { Observable, catchError, of, tap } from 'rxjs';

export type Role = 'APPLICANT' | 'OFFICER' | 'APPROVER';

export interface LoginResponse {
  message: string;
  username: string;
  role: Role;
}

/**
 * Calls the backend auth endpoint. `/api` is forwarded to the backend by the dev proxy.
 * The backend keeps the session in a cookie; `restore()` asks who it belongs to after a page reload.
 */
@Service()
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly session = signal<LoginResponse | null>(null);

  /** Username of the signed-in user, or null. */
  readonly currentUser = computed(() => this.session()?.username ?? null);
  readonly role = computed(() => this.session()?.role ?? null);
  /** Officers and approvers work in the admin area, applicants on the customer side. */
  readonly isStaff = computed(() => this.role() === 'OFFICER' || this.role() === 'APPROVER');
  /** First page of the side this user belongs to. */
  readonly homeUrl = computed(() => (this.isStaff() ? '/admin' : '/'));

  login(username: string, password: string): Observable<LoginResponse> {
    return this.http
      .post<LoginResponse>('/api/login', { username, password })
      .pipe(tap((response) => this.session.set(response)));
  }

  /** Asks the backend who the session cookie belongs to; stays signed out when there is none. */
  restore(): Observable<LoginResponse | null> {
    return this.http.get<LoginResponse>('/api/me').pipe(
      tap((response) => this.session.set(response)),
      catchError(() => of(null)),
    );
  }

  logout(): void {
    this.http.post('/api/logout', {}).subscribe({ error: () => undefined });
    this.clear();
  }

  /** Forgets the user here only, for example when the backend says the session has ended. */
  clear(): void {
    this.session.set(null);
  }
}
