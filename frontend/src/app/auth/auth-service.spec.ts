import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService, LoginResponse } from './auth-service';

const ALICE: LoginResponse = { message: 'user connected', username: 'alice', role: 'APPLICANT' };
const CAROL: LoginResponse = { message: 'user connected', username: 'carol', role: 'APPROVER' };

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;
  const channel = { postMessage: vi.fn(), onmessage: () => undefined };

  beforeEach(() => {
    channel.postMessage.mockReset();
    vi.stubGlobal(
      'BroadcastChannel',
      vi.fn(function () {
        return channel;
      }),
    );
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.unstubAllGlobals();
  });

  it('posts the credentials to /api/login', () => {
    let response: LoginResponse | undefined;
    service.login('alice', 'password123').subscribe((r) => (response = r));

    const req = http.expectOne('/api/login');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ username: 'alice', password: 'password123' });
    req.flush(ALICE);

    expect(response).toEqual(ALICE);
  });

  it('reports wrong credentials as a 401 error', () => {
    let status: number | undefined;
    service.login('alice', 'wrong').subscribe({
      error: (e: HttpErrorResponse) => (status = e.status),
    });

    http
      .expectOne('/api/login')
      .flush({ error: 'invalid credentials' }, { status: 401, statusText: 'Unauthorized' });

    expect(status).toBe(401);
  });

  it('remembers the user only after a successful login', () => {
    service.login('alice', 'wrong').subscribe({ error: () => undefined });
    http.expectOne('/api/login').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(service.currentUser()).toBeNull();

    service.login('alice', 'password123').subscribe();
    http.expectOne('/api/login').flush(ALICE);
    expect(service.currentUser()).toBe('alice');
  });

  it('signs in with a new account and tells the other tabs', () => {
    service.register('alice', 'password123').subscribe();

    const req = http.expectOne('/api/register');
    expect(req.request.body).toEqual({ username: 'alice', password: 'password123' });
    req.flush(ALICE);

    expect(service.currentUser()).toBe('alice');
    expect(channel.postMessage).toHaveBeenCalledTimes(1);
  });

  it('sends customers to the home page and staff to the admin area', () => {
    service.login('alice', 'password123').subscribe();
    http.expectOne('/api/login').flush(ALICE);
    expect(service.isStaff()).toBe(false);
    expect(service.homeUrl()).toBe('/');

    service.login('carol', 'password123').subscribe();
    http.expectOne('/api/login').flush(CAROL);
    expect(service.isStaff()).toBe(true);
    expect(service.homeUrl()).toBe('/admin');
  });

  it('finds the signed-in user again after a reload', () => {
    service.restore().subscribe();
    http.expectOne('/api/me').flush(ALICE);
    expect(service.currentUser()).toBe('alice');
  });

  it('stays signed out when there is no session', () => {
    service.restore().subscribe();
    http.expectOne('/api/me').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(service.currentUser()).toBeNull();
  });

  it('forgets the user on logout and ends the session on the backend', () => {
    service.login('alice', 'password123').subscribe();
    http.expectOne('/api/login').flush(ALICE);

    service.logout();

    expect(http.expectOne('/api/logout').request.method).toBe('POST');
    expect(service.currentUser()).toBeNull();
    expect(service.role()).toBeNull();
  });

  it('tells the other tabs about a sign-in, and about a sign-out once the session has ended', () => {
    service.login('alice', 'password123').subscribe();
    expect(channel.postMessage).not.toHaveBeenCalled();
    http.expectOne('/api/login').flush(ALICE);
    expect(channel.postMessage).toHaveBeenCalledTimes(1);

    service.logout();
    expect(channel.postMessage).toHaveBeenCalledTimes(1);
    http.expectOne('/api/logout').flush(null);
    expect(channel.postMessage).toHaveBeenCalledTimes(2);
  });

  it('starts again from the home page when another tab changes the user', () => {
    const assign = vi.fn();
    vi.stubGlobal('location', { assign });

    channel.onmessage();

    expect(assign).toHaveBeenCalledWith('/');
  });
});
