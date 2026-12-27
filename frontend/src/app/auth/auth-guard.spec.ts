import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  CanActivateFn,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';
import { customerGuard, signedOutGuard, staffGuard } from './auth-guard';
import { AuthService } from './auth-service';

describe('auth guards', () => {
  function run(guard: CanActivateFn, user: string | null, isStaff = false): true | string {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            currentUser: signal(user),
            isStaff: signal(isStaff),
            homeUrl: signal(isStaff ? '/admin' : '/'),
          },
        },
      ],
    });
    const result = TestBed.runInInjectionContext(() =>
      guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );
    return result === true || TestBed.inject(Router).serializeUrl(result as UrlTree);
  }

  it('let each side open its own pages', () => {
    expect(run(customerGuard, 'alice')).toBe(true);
    TestBed.resetTestingModule();
    expect(run(staffGuard, 'carol', true)).toBe(true);
  });

  it('send a customer who opens the admin area back to the home page', () => {
    expect(run(staffGuard, 'alice')).toBe('/');
  });

  it('send staff who open a customer page to the admin area', () => {
    expect(run(customerGuard, 'carol', true)).toBe('/admin');
  });

  it('open the login page only for people who are not signed in', () => {
    expect(run(signedOutGuard, null)).toBe(true);
    TestBed.resetTestingModule();
    expect(run(signedOutGuard, 'alice')).toBe('/');
    TestBed.resetTestingModule();
    expect(run(signedOutGuard, 'carol', true)).toBe('/admin');
  });

  it('send everyone else to the login page', () => {
    expect(run(customerGuard, null)).toBe('/login');
    TestBed.resetTestingModule();
    expect(run(staffGuard, null)).toBe('/login');
  });
});
