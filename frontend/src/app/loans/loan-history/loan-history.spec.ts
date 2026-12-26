import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { HistoryEntry, Loan, LoanService } from '../loan-service';
import { LoanHistory } from './loan-history';

const loan: Loan = {
  id: 'abc',
  amount: 5000,
  status: 'DOCUMENTS_CHECKED',
  createdAt: '2026-12-25T12:00:00Z',
};
const checked: HistoryEntry = {
  from: 'SUBMITTED',
  to: 'DOCUMENTS_CHECKED',
  at: '2026-12-26T12:00:00Z',
};

describe('LoanHistory', () => {
  let fixture: ComponentFixture<LoanHistory>;
  const history = vi.fn();

  beforeEach(() => {
    history.mockReset();
    TestBed.configureTestingModule({
      imports: [LoanHistory],
      providers: [{ provide: LoanService, useValue: { history } }],
    });
    fixture = TestBed.createComponent(LoanHistory);
  });

  async function show(value: Loan) {
    fixture.componentRef.setInput('loan', value);
    await fixture.whenStable();
  }

  const page = () => fixture.nativeElement as HTMLElement;
  const steps = () => Array.from(page().querySelectorAll('li span')).map((s) => s.textContent);

  it('starts with the application and lists the steps with their time', async () => {
    history.mockReturnValue(of([checked]));

    await show(loan);

    expect(history).toHaveBeenCalledWith('abc');
    expect(steps()).toEqual(['Submitted', 'Documents checked']);
    const times = page().querySelectorAll('time');
    expect(times[0].textContent).toContain('25 Dec 2026');
    expect(times[1].textContent).toContain('26 Dec 2026');
  });

  it('shows the application once when the history already has it', async () => {
    history.mockReturnValue(of([{ ...checked, to: 'SUBMITTED' }, checked]));

    await show(loan);

    expect(steps()).toEqual(['Submitted', 'Documents checked']);
  });

  it('loads the history again when the status changes', async () => {
    history.mockReturnValueOnce(of([checked]));
    history.mockReturnValueOnce(of([checked, { ...checked, to: 'REJECTED' }]));
    await show(loan);

    await show({ ...loan, status: 'REJECTED' });

    expect(steps()).toEqual(['Submitted', 'Documents checked', 'Rejected']);
  });

  it('says so when the history cannot be loaded', async () => {
    history.mockReturnValue(throwError(() => new Error('offline')));

    await show(loan);

    expect(page().querySelector('[role="alert"]')?.textContent).toContain('Could not load');
  });
});
