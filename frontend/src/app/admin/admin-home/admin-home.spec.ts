import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthService } from '../../auth/auth-service';
import { AdminHome } from './admin-home';

describe('AdminHome', () => {
  async function show(name: string, role: string) {
    await TestBed.configureTestingModule({
      imports: [AdminHome],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentUser: signal(name), role: signal(role) } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AdminHome);
    await fixture.whenStable();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  it.each([
    ['bob', 'OFFICER', 'Officer'],
    ['carol', 'APPROVER', 'Approver'],
  ])('greets %s with the role', async (name, role, label) => {
    const { page } = await show(name, role);

    expect(page.querySelector('h1')?.textContent).toContain(`Hello, ${name}`);
    expect(page.querySelector('.role')?.textContent).toBe(label);
  });

  it('opens a loan by its reference', async () => {
    const { fixture, page } = await show('carol', 'APPROVER');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const input = page.querySelector('input')!;
    const submit = async (reference: string) => {
      input.value = reference;
      input.dispatchEvent(new Event('input'));
      page.querySelector('form')!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };

    await submit('  ');
    expect(navigate).not.toHaveBeenCalled();
    expect(page.querySelector('mat-error')?.textContent).toContain('Enter the loan reference');

    await submit(' abc-123 ');
    expect(navigate).toHaveBeenCalledWith(['/admin/loans', 'abc-123']);
  });
});
