import { TestBed } from '@angular/core/testing';
import { Loan } from '../loan-service';
import { LoanReview } from './loan-review';

describe('LoanReview', () => {
  async function show(more: Partial<Loan>) {
    const fixture = TestBed.createComponent(LoanReview);
    fixture.componentRef.setInput('loan', {
      id: 'abc',
      applicant: 'alice',
      amount: 25000,
      status: 'SCORED',
      createdAt: '2026-12-25T12:00:00Z',
      score: null,
      risk: null,
      approvedBy: [],
      requiredApprovals: 2,
      ...more,
    } satisfies Loan);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the customer, the score with its risk and who already approved', async () => {
    const page = await show({ score: 690, risk: 'MEDIUM', approvedBy: ['carol'] });

    expect(page.textContent).toContain('alice');
    expect(page.textContent).toContain('Applied 25 Dec 2026');
    expect(page.querySelector('.score')?.textContent).toContain('690');
    expect(page.querySelector('.risk')?.textContent).toBe('Medium risk');
    expect(page.querySelector('.approvals')?.textContent).toContain('1 of 2');
    expect(page.querySelector('.approvals')?.textContent).toContain('Approved by carol');
  });

  it('shows no score and no approvals for a new loan', async () => {
    const page = await show({ status: 'SUBMITTED' });

    expect(page.querySelector('.score')?.textContent).toContain('No score');
    expect(page.querySelector('.risk')).toBeNull();
    expect(page.querySelector('.approvals')?.textContent).toContain('0 of 2');
    expect(page.querySelector('.approvals')?.textContent).toContain('Nobody yet');
  });
});
