import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthService } from '../auth/auth-service';
import { Shell } from './shell';

describe('Shell', () => {
  let fixture: ComponentFixture<Shell>;
  const logout = vi.fn();

  beforeEach(async () => {
    logout.mockReset();
    await TestBed.configureTestingModule({
      imports: [Shell],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentUser: signal('alice'), logout } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Shell);
    await fixture.whenStable();
  });

  const page = () => fixture.nativeElement as HTMLElement;

  it('shows who is signed in', () => {
    expect(page().querySelector('.user')?.textContent).toContain('alice');
  });

  it('has a separate menu for the admin area', async () => {
    expect(page().querySelector('.nav')?.textContent).toContain('New application');
    expect(page().querySelector('.badge')).toBeNull();

    fixture.componentRef.setInput('admin', true);
    await fixture.whenStable();

    expect(page().querySelector('.nav')?.textContent).not.toContain('New application');
    expect(page().querySelector('.badge')?.textContent).toContain('Admin');
    expect(page().querySelector('.logo')?.getAttribute('href')).toBe('/admin');
  });

  it('signs out and goes back to the login page', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);

    page().querySelector<HTMLButtonElement>('.sign-out')!.click();

    expect(logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/login');
  });
});
