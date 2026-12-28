import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '../auth/auth-service';
import { Register } from './register';

describe('Register', () => {
  let fixture: ComponentFixture<Register>;
  const register = vi.fn();

  beforeEach(async () => {
    register.mockReset();
    TestBed.configureTestingModule({
      imports: [Register],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { register, homeUrl: signal('/') } },
      ],
    });
    fixture = TestBed.createComponent(Register);
    await fixture.whenStable();
  });

  const page = () => fixture.nativeElement as HTMLElement;
  const errors = () =>
    Array.from(page().querySelectorAll('mat-error')).map((e) => e.textContent?.trim());

  async function submit(username: string, password: string, repeat = password) {
    page()
      .querySelectorAll('input')
      .forEach((input, i) => {
        input.value = [username, password, repeat][i];
        input.dispatchEvent(new Event('input'));
      });
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('creates the account and opens the home page', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    register.mockReturnValue(of({ username: 'ana.pop', role: 'APPLICANT' }));

    await submit('ana.pop', 'long enough');

    expect(register).toHaveBeenCalledWith('ana.pop', 'long enough');
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it.each([
    ['a short username', 'an', 'long enough', 'long enough', 'Use 3 to 30'],
    ['capital letters', 'Alice', 'long enough', 'long enough', 'Use 3 to 30'],
    ['a short password', 'ana', '1234567', '1234567', 'Use at least 8 characters.'],
    [
      'more than 72 bytes',
      'ana',
      '\u0103'.repeat(37),
      '\u0103'.repeat(37),
      'This password is too long.',
    ],
    [
      'two different passwords',
      'ana',
      'long enough',
      'long enougj',
      'Enter the same password again.',
    ],
  ])('refuses %s', async (_, username, password, repeat, message) => {
    await submit(username, password, repeat);

    expect(register).not.toHaveBeenCalled();
    expect(errors().length).toBe(1);
    expect(errors()[0]).toContain(message);
  });

  it('compares the passwords again when the first one changes', async () => {
    await submit('ana', 'long enough', 'long enough!');
    expect(errors()).toEqual(['Enter the same password again.']);

    const password = page().querySelectorAll('input')[1];
    password.value = 'long enough!';
    password.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    expect(errors()).toEqual([]);
  });

  it('says so when the username is taken', async () => {
    const error = { error: 'This username is already taken.' };
    register.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409, error })));

    await submit('alice', 'long enough');

    expect(page().querySelector('.error')?.textContent).toContain('already taken');
  });
});
