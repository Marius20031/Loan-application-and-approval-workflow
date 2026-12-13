package com.loanworkflow.measure;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.loanworkflow.loan.InMemoryLoanRepository;
import com.loanworkflow.loan.LoanEngine;
import com.loanworkflow.loan.LoanResponse;
import com.loanworkflow.loan.PatternsLoanEngine;
import com.loanworkflow.naive.NaiveLoanEngine;

/**
 * Measures the two engines directly, without Spring and without HTTP, so the
 * framework cannot hide a difference. Covers metrics 5 to 8 of COMPARISON.md.
 *
 * Run it with: cd backend && mvn -q -Dmeasure=true -Dtest=EngineMeasure test
 * It is skipped in a normal "mvn test", because it takes a while and its numbers
 * depend on the machine.
 *
 * The program prints a markdown report. The results are for this machine, so note
 * where they were taken when you use them.
 */
public class EngineMeasure {

    /** Entry point for Maven: runs only when -Dmeasure=true is given. */
    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "measure", matches = "true")
    void measure() throws Exception {
        main(new String[0]);
    }


    private static final BigDecimal SMALL = new BigDecimal("5000");
    private static final BigDecimal INCOME = new BigDecimal("5000");
    private static final BigDecimal DEBT = new BigDecimal("500");

    /** What one engine variant needs: a fresh engine, so no state leaks between runs. */
    interface Variant {
        String name();

        LoanEngine fresh();

        /** Notifications the engine counted so far. */
        int notifications(LoanEngine engine);
    }

    static final List<Variant> VARIANTS = List.of(
            new Variant() {
                public String name() {
                    return "patterns";
                }

                public LoanEngine fresh() {
                    return new PatternsLoanEngine(new InMemoryLoanRepository());
                }

                public int notifications(LoanEngine engine) {
                    return ((PatternsLoanEngine) engine).notificationsSent();
                }
            },
            new Variant() {
                public String name() {
                    return "naive";
                }

                public LoanEngine fresh() {
                    NaiveLoanEngine.resetForMeasurement();
                    return new NaiveLoanEngine();
                }

                public int notifications(LoanEngine engine) {
                    return NaiveLoanEngine.notificationsCounted();
                }
            });

    public static void main(String[] args) throws Exception {
        System.out.println(run(
                Integer.getInteger("measure.runs", 5),
                Integer.getInteger("measure.loans", 10_000),
                Integer.getInteger("measure.large", 100_000),
                Integer.getInteger("measure.threads", 16)));
    }

    /** Runs every measurement and returns the markdown report. */
    static String run(int runs, int loans, int large, int threads) throws Exception {
        StringBuilder out = new StringBuilder();
        out.append("# Engine measurements\n\n");
        out.append("Machine: ").append(System.getProperty("os.name")).append(' ')
                .append(System.getProperty("os.arch")).append(", ")
                .append(Runtime.getRuntime().availableProcessors()).append(" cores, Java ")
                .append(System.getProperty("java.version")).append(", max heap ")
                .append(Runtime.getRuntime().maxMemory() / (1024 * 1024)).append(" MB\n\n");
        out.append("Settings: ").append(runs).append(" runs per number, ").append(loans)
                .append(" loans, ").append(large).append(" for the large run, ")
                .append(threads).append(" threads for concurrency.\n\n");

        concurrency(out, loans, threads);
        responseTime(out, runs, loans);
        memory(out, runs, loans);
        scalability(out, runs, loans, large);

        return out.toString();
    }

    // ---- the flow every measurement uses --------------------------------

    /** One loan through the whole flow. Returns its id. */
    static String fullFlow(LoanEngine engine, int n) {
        LoanResponse created = engine.create("applicant" + n, SMALL);
        String id = created.id();
        engine.checkDocuments(id);
        engine.score(id, INCOME, DEBT, 5, 0);
        engine.approve(id, "officer" + (n % 7));
        engine.disburse(id);
        return id;
    }

    // ---- metric 5: concurrency ------------------------------------------

    static void concurrency(StringBuilder out, int loans, int threads) throws Exception {
        out.append("## 5. Concurrency\n\n");
        out.append(loans).append(" loans go through the full flow at the same time on ")
                .append(threads).append(" threads. Afterwards every loan must be in the last status, ")
                .append("and the notification counters must add up: 5 per loan in both variants.\n\n");
        out.append("| Variant | Loans done | Wrong status | Errors | Time (ms) | Notifications counted | Expected |\n|---|---|---|---|---|---|---|\n");
        StringBuilder firstErrors = new StringBuilder();

        for (Variant v : VARIANTS) {
            LoanEngine engine = v.fresh();
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            AtomicInteger errors = new AtomicInteger();
            AtomicReference<RuntimeException> firstError = new AtomicReference<>();
            List<Future<String>> ids = new ArrayList<>();
            long start = System.nanoTime();
            for (int i = 0; i < loans; i++) {
                final int n = i;
                ids.add(pool.submit((Callable<String>) () -> {
                    try {
                        return fullFlow(engine, n);
                    } catch (RuntimeException e) {
                        errors.incrementAndGet();
                        firstError.compareAndSet(null, e);
                        return null;
                    }
                }));
            }
            int done = 0;
            int wrong = 0;
            for (Future<String> f : ids) {
                String id = f.get();
                if (id == null) {
                    continue;
                }
                done++;
                if (!"REPAYING".equals(engine.get(id).status().name())) {
                    wrong++;
                }
            }
            long ms = (System.nanoTime() - start) / 1_000_000;
            pool.shutdown();
            // Each loan changes status 5 times (documents, scored, approved, disbursed, repaying),
            // so a correct count is 5 per loan done. Both variants keep a counter now.
            String counted = String.valueOf(v.notifications(engine));
            String expected = String.valueOf(done * 5L);
            out.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %d | %s | %s |%n",
                    v.name(), done, wrong, errors.get(), ms, counted, expected));
            if (firstError.get() != null) {
                firstErrors.append("- ").append(v.name()).append(": ")
                        .append(firstError.get()).append('\n');
            }
        }
        out.append('\n');
        if (firstErrors.length() > 0) {
            out.append("First error seen:\n\n").append(firstErrors).append('\n');
        }
    }

    // ---- metric 6: response time ----------------------------------------

    static void responseTime(StringBuilder out, int runs, int loans) {
        out.append("## 6. Response time\n\n");
        out.append("One thread, ").append(loans).append(" loans through the full flow, after a warm-up. ")
                .append("Each run is timed on its own. Time per loan, in microseconds.\n\n");
        out.append("| Variant | Mean | Median | Slowest run | Fastest run |\n|---|---|---|---|---|\n");

        for (Variant v : VARIANTS) {
            for (int w = 0; w < 3; w++) {            // warm-up: let the JIT compile
                runFlow(v, 2_000);
            }
            double[] perLoan = new double[runs];
            for (int r = 0; r < runs; r++) {
                long ns = runFlow(v, loans);
                perLoan[r] = ns / 1000.0 / loans;
            }
            Arrays.sort(perLoan);
            double mean = Arrays.stream(perLoan).average().orElse(0);
            out.append(String.format(Locale.ROOT, "| %s | %.1f | %.1f | %.1f | %.1f |%n",
                    v.name(), mean, perLoan[runs / 2], perLoan[runs - 1], perLoan[0]));
        }
        out.append('\n');
    }

    static long runFlow(Variant v, int loans) {
        LoanEngine engine = v.fresh();
        long start = System.nanoTime();
        for (int i = 0; i < loans; i++) {
            fullFlow(engine, i);
        }
        return System.nanoTime() - start;
    }

    // ---- metric 7: memory -----------------------------------------------

    static void memory(StringBuilder out, int runs, int loans) {
        out.append("## 7. Memory\n\n");
        out.append("Heap in use before and after ").append(loans)
                .append(" loans are created (create only), after a garbage collection each time. ")
                .append("The median of ").append(runs).append(" runs, in KB per loan.\n\n");
        out.append("| Variant | Heap before (MB) | Heap after (MB) | KB per loan |\n|---|---|---|---|\n");

        for (Variant v : VARIANTS) {
            double[] before = new double[runs];
            double[] after = new double[runs];
            for (int r = 0; r < runs; r++) {
                LoanEngine engine = v.fresh();
                before[r] = usedHeapMb();
                for (int i = 0; i < loans; i++) {
                    engine.create("applicant" + i, SMALL);
                }
                after[r] = usedHeapMb();
                keepAlive(engine);
            }
            Arrays.sort(before);
            Arrays.sort(after);
            double b = before[runs / 2];
            double a = after[runs / 2];
            out.append(String.format(Locale.ROOT, "| %s | %.1f | %.1f | %.2f |%n",
                    v.name(), b, a, (a - b) * 1024.0 / loans));
        }
        out.append('\n');
    }

    static volatile Object sink;

    static void keepAlive(Object o) {
        sink = o;
    }

    static double usedHeapMb() {
        for (int i = 0; i < 3; i++) {
            System.gc();
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);
    }

    // ---- metric 8: scalability ------------------------------------------

    static void scalability(StringBuilder out, int runs, int small, int large) {
        out.append("## 8. Scalability\n\n");
        out.append("The same flow with ").append(small).append(" and ").append(large)
                .append(" loans. If time per loan stays the same, the cost grows in step with the data.\n\n");
        out.append("| Variant | Loans | Total (ms) | Per loan (us) |\n|---|---|---|---|\n");

        for (Variant v : VARIANTS) {
            runFlow(v, 2_000);
            for (int size : new int[] {small, large}) {
                long[] times = new long[runs];
                for (int r = 0; r < runs; r++) {
                    times[r] = runFlow(v, size);
                }
                Arrays.sort(times);
                long median = times[runs / 2];
                out.append(String.format(Locale.ROOT, "| %s | %d | %d | %.1f |%n",
                        v.name(), size, median / 1_000_000, median / 1000.0 / size));
            }
        }
        out.append('\n');
    }
}
