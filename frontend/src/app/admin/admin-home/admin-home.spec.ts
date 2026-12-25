import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { AuthService } from '../../auth/auth-service';
import { AdminHome } from './admin-home';

describe('AdminHome', () => {
  it.each([
    ['bob', 'OFFICER', 'Officer'],
    ['carol', 'APPROVER', 'Approver'],
  ])('greets %s with the role', async (name, role, label) => {
    await TestBed.configureTestingModule({
      imports: [AdminHome],
      providers: [
        { provide: AuthService, useValue: { currentUser: signal(name), role: signal(role) } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AdminHome);
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('h1')?.textContent).toContain(`Hello, ${name}`);
    expect(page.querySelector('.role')?.textContent).toBe(label);
  });
});
