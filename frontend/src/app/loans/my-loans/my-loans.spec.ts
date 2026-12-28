import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../auth/auth-service';
import { Loan, LoanService } from '../loan-service';
import { MyLoans } from './my-loans';

const loan = (id: string, more: Partial<Loan> = {}): Loan => ({
  id,
  amount: 25000,
  status: 'SUBMITTED',
  createdAt: '2026-12-25T12:00:00Z',
  ...more,
});

describe('MyLoans', () => {
  const list = vi.fn();

  beforeEach(() => list.mockReset());

  async function show(user: string | null = 'alice') {
    await TestBed.configureTestingModule({
      imports: [MyLoans],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentUser: signal(user) } },
        { provide: LoanService, useValue: { list } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(MyLoans);
    await fixture.whenStable();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  it('lists the loans of the signed-in customer with a link to each', async () => {
    list.mockReturnValue(of([loan('b', { status: 'REJECTED' }), loan('a')]));
    const { page } = await show();

    expect(list).toHaveBeenCalledWith({ applicant: 'alice' });
    const rows = page.querySelectorAll('li a');
    expect(rows.length).toBe(2);
    expect(rows[0].getAttribute('href')).toBe('/loans/b');
    expect(rows[0].textContent).toContain('25,000');
    expect(rows[0].textContent).toContain('25 Dec 2026');
    expect(rows[0].querySelector('.status')?.textContent).toBe('Rejected');
    expect(page.querySelector('.more')).toBeNull();
  });

  it('points out a loan with a late payment', async () => {
    list.mockReturnValue(
      of([loan('b', { overduePayments: 1 }), loan('a', { overduePayments: 0 })]),
    );
    const { page } = await show();

    const rows = page.querySelectorAll('li a');
    expect(rows[0].querySelector('.late')?.textContent).toBe('Payment overdue');
    expect(rows[1].querySelector('.late')).toBeNull();
  });

  it('shows the five newest loans until the customer asks for all', async () => {
    list.mockReturnValue(of(['1', '2', '3', '4', '5', '6', '7'].map((id) => loan(id))));
    const { fixture, page } = await show();
    expect(page.querySelectorAll('li').length).toBe(5);

    const more = page.querySelector<HTMLButtonElement>('.more')!;
    expect(more.textContent).toContain('Show all 7 loans');
    more.click();
    await fixture.whenStable();

    expect(page.querySelectorAll('li').length).toBe(7);
    expect(page.querySelector('.more')).toBeNull();
  });

  it('says so when the customer has no loans', async () => {
    list.mockReturnValue(of([]));
    const { page } = await show();

    expect(page.textContent).toContain('You have no loans yet');
  });

  it('can try again when the loans cannot be loaded', async () => {
    list.mockReturnValueOnce(throwError(() => new Error('offline')));
    list.mockReturnValueOnce(of([loan('a')]));
    const { fixture, page } = await show();
    expect(page.querySelector('[role="alert"]')?.textContent).toContain(
      'Could not load your loans',
    );

    page.querySelector<HTMLButtonElement>('[role="alert"] button')!.click();
    await fixture.whenStable();

    expect(page.querySelector('[role="alert"]')).toBeNull();
    expect(page.querySelectorAll('li').length).toBe(1);
  });

  it('never asks for the loans of everybody when nobody is signed in', async () => {
    await show(null);

    expect(list).not.toHaveBeenCalled();
  });
});
