import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { tap } from 'rxjs';
import { AuthService } from './auth-service';

/** When the backend answers 401 the session is over: forget the user and go to the login page. */
export const sessionInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(req).pipe(
    tap({
      error: (e: HttpErrorResponse) => {
        // A wrong password is also a 401, but the login page shows that error itself
        if (e.status === 401 && !req.url.endsWith('/login') && !req.url.endsWith('/me')) {
          auth.clear();
          router.navigateByUrl('/login');
        }
      },
    }),
  );
};
