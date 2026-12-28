import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../auth/auth-service';
import { Loan, LoanService } from '../../loans/loan-service';
import { AdminHome } from './admin-home';

const scored: Loan = {
  id: 'abc-1',
  applicant: 'mihai',
  amount: 20000,
  status: 'SCORED',
  createdAt: '2026-12-25T12:00:00Z',
  score: 730,
  risk: 'LOW',
  approvedBy: ['marius'],
  requiredApprovals: 2,
};

describe('AdminHome', () => {
  beforeEach(() => list.mockReset().mockReturnValue(of([])));

  const list = vi.fn();

  async function show(name: string, role: string) {
    await TestBed.configureTestingModule({
      imports: [AdminHome],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentUser: signal(name), role: signal(role) } },
        { provide: LoanService, useValue: { list } },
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

  it('shows the applications of the loans an approver works on first', async () => {
    list.mockReturnValue(of([scored]));
    const { page } = await show('carol', 'APPROVER');

    expect(list).toHaveBeenCalledWith({ status: 'SCORED' });
    const row = page.querySelector('tbody tr')!;
    expect(row.textContent).toContain('mihai');
    expect(row.textContent).toContain('20,000');
    expect(row.textContent).toContain('25 Dec 2026');
    expect(row.querySelector('.status')?.textContent).toBe('Scored');
    expect(row.textContent).toContain('730');
    expect(row.textContent).toContain('Low risk');
    expect(row.textContent).toContain('1 of 2');
    expect(row.querySelector('a')?.getAttribute('href')).toBe('/admin/loans/abc-1');
  });

  it('starts an officer with the applications that are only submitted', async () => {
    await show('bob', 'OFFICER');

    expect(list).toHaveBeenCalledWith({ status: 'SUBMITTED' });
  });

  it('says so when there is nothing to do', async () => {
    const { page } = await show('bob', 'OFFICER');

    expect(page.textContent).toContain('No applications here');
    expect(page.querySelector('table')).toBeNull();
  });

  it('loads the list again when another filter is chosen', async () => {
    const { fixture, page } = await show('carol', 'APPROVER');
    const buttons = Array.from(page.querySelectorAll<HTMLButtonElement>('.filters button'));

    buttons.find((b) => b.textContent?.includes('All'))!.click();
    await fixture.whenStable();

    expect(list).toHaveBeenLastCalledWith({ status: undefined });
  });

  it('shows only the loans with a late payment under Overdue', async () => {
    const { fixture, page } = await show('carol', 'APPROVER');
    list.mockReturnValue(
      of([
        { ...scored, id: 'late', status: 'REPAYING', overduePayments: 2 },
        { ...scored, id: 'on-time', status: 'REPAYING', overduePayments: 0 },
      ]),
    );
    const buttons = Array.from(page.querySelectorAll<HTMLButtonElement>('.filters button'));

    buttons.find((b) => b.textContent?.includes('Overdue'))!.click();
    await fixture.whenStable();

    expect(list).toHaveBeenLastCalledWith({ status: 'REPAYING' });
    expect(page.querySelectorAll('tbody tr').length).toBe(1);
    expect(page.querySelector('.late')?.textContent).toBe('2 late');
  });

  it('shows the error text when the list cannot be loaded', async () => {
    list.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    const { page } = await show('carol', 'APPROVER');

    expect(page.querySelector('[role="alert"]')?.textContent).toContain(
      'Could not reach the server',
    );
  });
});
