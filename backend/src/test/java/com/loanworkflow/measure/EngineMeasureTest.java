package com.loanworkflow.measure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.loanworkflow.loan.LoanEngine;
import com.loanworkflow.loan.LoanStatus;

/**
 * Checks that the measuring code itself works, with very small numbers so it is fast.
 * The real measurement is EngineMeasure, run on request (see its comment).
 */
class EngineMeasureTest {

    @Test
    void everyVariantFinishesTheFullFlow() {
        for (EngineMeasure.Variant v : EngineMeasure.VARIANTS) {
            LoanEngine engine = v.fresh();
            String id = EngineMeasure.fullFlow(engine, 1);
            assertEquals(LoanStatus.REPAYING, engine.get(id).status(), v.name());
        }
    }

    @Test
    void theReportHasAllFourMeasurementsAndBothVariants() throws Exception {
        String report = EngineMeasure.run(1, 200, 400, 4);

        for (String section : List.of("## 5. Concurrency", "## 6. Response time",
                "## 7. Memory", "## 8. Scalability")) {
            assertTrue(report.contains(section), "missing " + section);
        }
        for (String variant : List.of("patterns", "naive")) {
            assertTrue(report.contains("| " + variant + " |"), "missing " + variant);
        }
    }

    @Test
    void noLoanEndsInTheWrongStatusOrFailsUnderConcurrency() throws Exception {
        String report = EngineMeasure.run(1, 300, 600, 8);

        // Rows of the concurrency table only: | variant | done | wrong | errors | ...
        String concurrency = report.substring(report.indexOf("## 5. Concurrency"), report.indexOf("## 6. Response time"));
        long checked = Arrays.stream(concurrency.split("\n"))
                .filter(l -> l.startsWith("| patterns | 300 |") || l.startsWith("| naive | 300 |"))
                .peek(l -> {
                    String[] cells = l.split("\\|");
                    assertEquals("300", cells[2].trim(), "loans done: " + l);
                    assertEquals("0", cells[3].trim(), "wrong status: " + l);
                    assertEquals("0", cells[4].trim(), "errors: " + l);
                })
                .count();
        assertEquals(2, checked);
    }
}
