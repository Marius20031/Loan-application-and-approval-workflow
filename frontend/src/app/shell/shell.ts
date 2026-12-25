import { Component, inject, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatToolbarModule } from '@angular/material/toolbar';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../auth/auth-service';

/** Frame for every page after sign-in. The admin area has its own menu and a light top bar. */
@Component({
  imports: [
    RouterLink,
    RouterLinkActive,
    RouterOutlet,
    MatButtonModule,
    MatIconModule,
    MatToolbarModule,
  ],
  selector: 'app-shell',
  styleUrl: './shell.css',
  templateUrl: './shell.html',
})
export class Shell {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  /** Set by the route, see app.routes.ts. */
  readonly admin = input(false);

  protected readonly user = this.auth.currentUser;

  protected signOut(): void {
    this.auth.logout();
    this.router.navigateByUrl('/login');
  }
}
