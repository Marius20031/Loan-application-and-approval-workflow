package com.loanworkflow.loan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.loanworkflow.approval.ApprovalRequest;
import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;
import com.loanworkflow.scoring.CreditProfile;
import com.loanworkflow.scoring.RuleBasedScoringStrategy;

/** Payments of a loan, with a clock the test can move to any day. */
class LoanPaymentsDomainTest {

    private static final LoanTerms TERMS = new LoanTerms("annuity", new BigDecimal("10"), 12);

    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(String day) {
            this.now = Instant.parse(day + "T10:00:00Z");
        }

        void moveTo(String day, String time) {
            now = Instant.parse(day + "T" + time + "Z");
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private LoanService paidOut(MovableClock clock, LoanTerms terms) {
        User applicant = new User("amy", Role.APPLICANT);
        LoanService loan = new LoanService(applicant, new BigDecimal("12000"), new RuleBasedScoringStrategy(), clock);
        loan.checkDocuments();
        loan.score(new CreditProfile(new BigDecimal("5000"), new BigDecimal("500"), 5, 0));
        loan.approve(new User("carol", Role.APPROVER));
        loan.approve(new User("dan", Role.APPROVER));
        loan.disburse(terms);
        return loan;
    }

    @Test
    void noTermsMeansNoPayments() {
        LoanService loan = new LoanService(new User("amy", Role.APPLICANT), new BigDecimal("100"),
                new RuleBasedScoringStrategy(), Clock.systemUTC());

        assertEquals(List.of(), loan.payments());
        assertNull(loan.terms());
        assertEquals(0, loan.overduePayments());
    }

    @Test
    void thereIsOnePaymentForEachMonthWithTheAmountsOfTheSchedule() {
        LoanService loan = paidOut(new MovableClock("2027-01-15"), TERMS);

        List<Payment> payments = loan.payments();

        assertEquals(12, payments.size());
        assertEquals(new BigDecimal("1054.99"), payments.get(0).payment());
        assertEquals(0, payments.get(11).remainingBalance().signum());
    }

    @Test
    void dueDatesAreCountedFromThePayoutDate() {
        LoanService loan = paidOut(new MovableClock("2027-01-31"), TERMS);

        List<Payment> payments = loan.payments();

        assertEquals(LocalDate.parse("2027-02-28"), payments.get(0).dueDate());
        assertEquals(LocalDate.parse("2027-03-31"), payments.get(1).dueDate());
        assertEquals(LocalDate.parse("2027-04-30"), payments.get(2).dueDate());
    }

    @Test
    void aPaymentIsOpenOnItsDueDateAndOverdueTheDayAfter() {
        MovableClock clock = new MovableClock("2027-01-28");
        LoanService loan = paidOut(clock, TERMS);

        clock.moveTo("2027-02-28", "23:59:59");
        assertEquals(Payment.Status.OPEN, loan.payments().get(0).status());
        assertEquals(0, loan.overduePayments());

        clock.moveTo("2027-03-01", "00:00:00");
        assertEquals(Payment.Status.OVERDUE, loan.payments().get(0).status());
        assertEquals(1, loan.overduePayments());
    }

    @Test
    void payingInOrderMarksThePaymentsPaid() {
        MovableClock clock = new MovableClock("2027-01-28");
        LoanService loan = paidOut(clock, TERMS);

        loan.pay(1);
        loan.pay(2);

        assertEquals(Payment.Status.PAID, loan.payments().get(0).status());
        assertEquals(clock.instant(), loan.payments().get(1).paidAt());
        assertEquals(Payment.Status.OPEN, loan.payments().get(2).status());
    }

    @Test
    void aPaymentCanBeMadeBeforeItsDueDate() {
        LoanService loan = paidOut(new MovableClock("2027-01-28"), TERMS);

        loan.pay(1);

        assertEquals(Payment.Status.PAID, loan.payments().get(0).status());
    }

    @Test
    void aMonthCannotBeSkippedOrPaidTwice() {
        LoanService loan = paidOut(new MovableClock("2027-01-28"), TERMS);

        assertThrows(IllegalStateException.class, () -> loan.pay(2));
        loan.pay(1);
        assertThrows(IllegalStateException.class, () -> loan.pay(1));
        assertEquals(1, loan.paidAt().size());
    }

    @Test
    void aWrongNumberIsRefused() {
        LoanService loan = paidOut(new MovableClock("2027-01-28"), TERMS);

        assertThrows(IllegalArgumentException.class, () -> loan.pay(0));
        assertThrows(IllegalArgumentException.class, () -> loan.pay(13));
    }

    @Test
    void theLastPaymentClosesTheLoan() {
        LoanService loan = paidOut(new MovableClock("2027-01-28"), new LoanTerms("fixed-principal", BigDecimal.ONE, 2));

        loan.pay(1);
        assertEquals(LoanStatus.REPAYING, loan.loan().status());
        loan.pay(2);

        assertEquals(LoanStatus.CLOSED, loan.loan().status());
        assertEquals(LoanStatus.CLOSED, loan.loan().history().get(loan.loan().history().size() - 1).to());
        assertThrows(IllegalStateException.class, () -> loan.pay(2));
    }

    @Test
    void aLoanThatIsNotPaidOutCannotBePaid() {
        LoanService loan = new LoanService(new User("amy", Role.APPLICANT), new BigDecimal("100"),
                new RuleBasedScoringStrategy(), Clock.systemUTC());

        assertThrows(IllegalStateException.class, () -> loan.pay(1));
    }

    @Test
    void aLoanPaidOutWithoutTermsCannotBePaid() {
        LoanService loan = paidOut(new MovableClock("2027-01-28"), TERMS);
        loan.restoreTerms(null);

        assertThrows(IllegalStateException.class, () -> loan.pay(1));
    }

    @Test
    void wrongTermsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new LoanTerms("magic", BigDecimal.TEN, 12));
        assertThrows(IllegalArgumentException.class, () -> new LoanTerms("annuity", new BigDecimal("-1"), 12));
        assertThrows(IllegalArgumentException.class, () -> new LoanTerms("annuity", new BigDecimal("101"), 12));
        assertThrows(IllegalArgumentException.class, () -> new LoanTerms("annuity", BigDecimal.TEN, 0));
        assertThrows(IllegalArgumentException.class, () -> new LoanTerms("annuity", BigDecimal.TEN, 361));
        new LoanTerms("annuity", BigDecimal.ZERO, 1);
        new LoanTerms("fixed-principal", new BigDecimal("100"), 360);
    }
}
