package com.loanworkflow.repayment;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Only interest every month; the whole principal is paid with the last installment. */
public class BulletStrategy implements RepaymentStrategy {

    @Override
    public List<Installment> schedule(BigDecimal principal, BigDecimal annualRatePercent, int months) {
        BigDecimal monthlyRate = annualRatePercent.divide(BigDecimal.valueOf(1200), MathContext.DECIMAL64);
        BigDecimal interest = principal.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);

        List<Installment> result = new ArrayList<>();
        for (int i = 1; i <= months; i++) {
            boolean last = i == months;
            BigDecimal part = last ? principal : BigDecimal.ZERO;
            BigDecimal balance = last ? BigDecimal.ZERO : principal;
            result.add(new Installment(i, part.add(interest), part, interest, balance));
        }
        return result;
    }
}
