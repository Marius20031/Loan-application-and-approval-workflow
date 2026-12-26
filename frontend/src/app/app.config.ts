import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth/auth-service';
import { sessionInterceptor } from './auth/session-interceptor';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    // Route params such as :id are passed to page components as inputs
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withInterceptors([sessionInterceptor])),
    // After a reload the session cookie is still valid: find out who it belongs to before the first page
    provideAppInitializer(() => firstValueFrom(inject(AuthService).restore())),
  ]
};
