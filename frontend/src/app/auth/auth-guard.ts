import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth-service';

/** Opens the page for one side only; the others go to their own home page or to /login. */
function sideGuard(side: 'customer' | 'staff'): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (auth.currentUser() === null) {
      return router.createUrlTree(['/login']);
    }
    return auth.isStaff() === (side === 'staff') || router.parseUrl(auth.homeUrl());
  };
}

/** The login and register pages are only for people who are not signed in yet. */
export const signedOutGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.currentUser() === null || inject(Router).parseUrl(auth.homeUrl());
};

export const customerGuard = sideGuard('customer');
export const staffGuard = sideGuard('staff');
