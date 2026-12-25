import { HttpClient } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';

export type Role = 'APPLICANT' | 'OFFICER' | 'APPROVER';

export interface LoginResponse {
  message: string;
  username: string;
  role: Role;
}

/**
 * Calls the backend auth endpoint. `/api` is forwarded to the backend by the dev proxy.
 * Remembers who signed in until the page is reloaded (the backend has no sessions yet).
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

  logout(): void {
    this.session.set(null);
  }
}
