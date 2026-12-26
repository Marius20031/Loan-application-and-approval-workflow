import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AuthService } from './auth-service';
import { sessionInterceptor } from './session-interceptor';

describe('sessionInterceptor', () => {
  const clear = vi.fn();
  const navigateByUrl = vi.fn();
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    clear.mockReset();
    navigateByUrl.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([sessionInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { clear } },
        { provide: Router, useValue: { navigateByUrl } },
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  it('forgets the user and opens the login page on a 401', () => {
    http.get('/api/loans').subscribe({ error: () => undefined });
    controller.expectOne('/api/loans').flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(clear).toHaveBeenCalled();
    expect(navigateByUrl).toHaveBeenCalledWith('/login');
  });

  it('leaves a wrong password to the login page', () => {
    http.post('/api/login', {}).subscribe({ error: () => undefined });
    controller.expectOne('/api/login').flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(clear).not.toHaveBeenCalled();
    expect(navigateByUrl).not.toHaveBeenCalled();
  });

  it('does not react to other errors', () => {
    http.get('/api/loans').subscribe({ error: () => undefined });
    controller.expectOne('/api/loans').flush({}, { status: 403, statusText: 'Forbidden' });

    expect(clear).not.toHaveBeenCalled();
  });
});
