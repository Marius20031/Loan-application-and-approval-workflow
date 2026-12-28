import { HttpClient } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, of, tap } from 'rxjs';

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
  /** All tabs of a browser share the session cookie, so they tell each other when it changes. */
  private readonly otherTabs = new BroadcastChannel('loan-workflow-session');

  /** Username of the signed-in user, or null. */
  readonly currentUser = computed(() => this.session()?.username ?? null);
  readonly role = computed(() => this.session()?.role ?? null);
  /** Officers and approvers work in the admin area, applicants on the customer side. */
  readonly isStaff = computed(() => this.role() === 'OFFICER' || this.role() === 'APPROVER');
  /** First page of the side this user belongs to. */
  readonly homeUrl = computed(() => (this.isStaff() ? '/admin' : '/'));

  constructor() {
    // Somebody signed in or out in another tab. Start again from the home page, so this tab
    // never shows one user while the backend already sees another one.
    this.otherTabs.onmessage = () => location.assign('/');
  }

  login(username: string, password: string): Observable<LoginResponse> {
    return this.http
      .post<LoginResponse>('/api/login', { username, password })
      .pipe(tap((response) => this.start(response)));
  }

  /** Creates a customer account and signs in with it. Accounts for staff are not made here. */
  register(username: string, password: string): Observable<LoginResponse> {
    return this.http
      .post<LoginResponse>('/api/register', { username, password })
      .pipe(tap((response) => this.start(response)));
  }

  /** Asks the backend who the session cookie belongs to; stays signed out when there is none. */
  restore(): Observable<LoginResponse | null> {
    return this.http.get<LoginResponse>('/api/me').pipe(
      tap((response) => this.session.set(response)),
      catchError(() => of(null)),
    );
  }

  logout(): void {
    this.http
      .post('/api/logout', {})
      // Only after the answer: before it, the other tabs would still find the old session
      .pipe(finalize(() => this.otherTabs.postMessage('signed out')))
      .subscribe({ error: () => undefined });
    this.clear();
  }

  /** Forgets the user here only, for example when the backend says the session has ended. */
  clear(): void {
    this.session.set(null);
  }

  private start(response: LoginResponse): void {
    this.session.set(response);
    this.otherTabs.postMessage('signed in');
  }
}
