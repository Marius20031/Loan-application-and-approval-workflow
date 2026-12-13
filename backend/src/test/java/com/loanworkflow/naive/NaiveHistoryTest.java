package com.loanworkflow.naive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.loanworkflow.loan.InMemoryLoanRepository;
import com.loanworkflow.loan.LoanEngine;
import com.loanworkflow.loan.LoanResponse;
import com.loanworkflow.loan.PatternsLoanEngine;

/** Both variants must record the same status changes, in the same order, and count the same notifications. */
class NaiveHistoryTest {

    private static final BigDecimal INCOME = new BigDecimal("5000");
    private static final BigDecimal DEBT = new BigDecimal("500");

    @BeforeEach
    void clean() {
        NaiveLoanEngine.resetForMeasurement();
    }

    private static void runFlow(LoanEngine engine, String id) {
        engine.checkDocuments(id);
        engine.score(id, INCOME, DEBT, 5, 0);
        engine.approve(id, "officer");
        engine.disburse(id);
    }

    @Test
    void naiveRecordsEveryStatusChangeInOrder() {
        NaiveLoanEngine naive = new NaiveLoanEngine();
        String id = naive.create("alice", new BigDecimal("5000")).id();
        runFlow(naive, id);

        List<String[]> history = naive.history(id);
        assertEquals(5, history.size());
        assertEquals("SUBMITTED", history.get(0)[0]);
        assertEquals("DOCUMENTS_CHECKED", history.get(0)[1]);
        assertEquals("DISBURSED", history.get(3)[1]);
        assertEquals("REPAYING", history.get(4)[1]);
        for (String[] change : history) {
            assertEquals(3, change.length);
            assertEquals(false, change[2].isBlank());
        }
    }

    @Test
    void aRejectedLoanAndAHeldLoanAreRecordedToo() {
        NaiveLoanEngine naive = new NaiveLoanEngine();
        String bad = naive.create("bob", new BigDecimal("5000")).id();
        naive.checkDocuments(bad);
        naive.score(bad, new BigDecimal("5000"), new BigDecimal("3000"), 1, 2);   // high risk: rejected
        assertEquals("REJECTED", naive.history(bad).get(1)[1]);

        String held = naive.create("carol", new BigDecimal("5000")).id();
        naive.checkDocuments(held);
        naive.score(held, INCOME, DEBT, 5, 0);
        naive.hold(held);
        assertEquals("ON_HOLD", naive.history(held).get(2)[1]);
    }

    @Test
    void historyOfAnUnknownLoanIsNotFound() {
        assertThrows(ResponseStatusException.class, () -> new NaiveLoanEngine().history("nope"));
    }

    @Test
    void bothVariantsRecordTheSameChangesAndCountTheSameNotifications() {
        PatternsLoanEngine patterns = new PatternsLoanEngine(new InMemoryLoanRepository());
        NaiveLoanEngine naive = new NaiveLoanEngine();

        LoanResponse a = patterns.create("dan", new BigDecimal("5000"));
        LoanResponse b = naive.create("dan", new BigDecimal("5000"));
        runFlow(patterns, a.id());
        runFlow(naive, b.id());

        // 5 status changes (documents, scored, approved, disbursed, repaying) = 5 notifications each
        assertEquals(5, patterns.notificationsSent());
        assertEquals(5, NaiveLoanEngine.notificationsCounted());
        assertEquals(patterns.get(a.id()).status(), naive.get(b.id()).status());
    }

    @Test
    void patternsCountsEveryNotificationUnderConcurrency() throws Exception {
        PatternsLoanEngine patterns = new PatternsLoanEngine(new InMemoryLoanRepository());
        int loans = 2000;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        java.util.List<java.util.concurrent.Future<?>> done = new java.util.ArrayList<>();
        for (int i = 0; i < loans; i++) {
            final int n = i;
            done.add(pool.submit(() -> runFlow(patterns, patterns.create("p" + n, new BigDecimal("5000")).id())));
        }
        for (java.util.concurrent.Future<?> f : done) {
            f.get();
        }
        pool.shutdown();
        assertEquals(loans * 5, patterns.notificationsSent());
    }
}
