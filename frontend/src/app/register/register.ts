import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthPage } from '../auth/auth-page/auth-page';
import { AuthService } from '../auth/auth-service';
import { errorMessage } from '../loans/loan-service';

/** The backend stores passwords with BCrypt, which only reads the first 72 bytes. */
const notTooLong = ({ value }: AbstractControl<string>) =>
  new TextEncoder().encode(value).length > 72 ? { tooLong: true } : null;

const sameAsPassword = (repeat: AbstractControl<string>) =>
  repeat.value === repeat.parent?.get('password')?.value ? null : { different: true };

/** A new customer creates an account and is signed in with it. */
@Component({
  imports: [
    AuthPage,
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
  ],
  selector: 'app-register',
  styleUrl: '../login/login.css',
  templateUrl: './register.html',
})
export class Register {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly form = inject(NonNullableFormBuilder).group({
    username: ['', [Validators.required, Validators.pattern(/^[a-z0-9._-]{3,30}$/)]],
    password: ['', [Validators.required, Validators.minLength(8), notTooLong]],
    repeat: ['', [Validators.required, sameAsPassword]],
  });
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly hidePassword = signal(true);

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { username, password } = this.form.getRawValue();
    this.saving.set(true);
    this.error.set(null);
    this.auth
      .register(username, password)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: () => this.router.navigateByUrl(this.auth.homeUrl()),
        error: (e: HttpErrorResponse) => this.error.set(errorMessage(e)),
      });
  }
}
