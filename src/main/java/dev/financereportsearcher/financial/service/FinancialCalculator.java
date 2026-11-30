package dev.financereportsearcher.financial.service;

import dev.financereportsearcher.financial.model.Financials;
import dev.financereportsearcher.financial.model.Metrics;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class FinancialCalculator {
    private static final BigDecimal PERCENT_MULTIPLIER = BigDecimal.valueOf(100);
    private static final int DECIMAL_PLACES = 2;

    public Metrics calculate(Financials financials) {
        List<String> notes = new ArrayList<>();
        BigDecimal revenueChange = financials.revenue().subtract(financials.previousRevenue());
        var growth = divide(revenueChange.multiply(PERCENT_MULTIPLIER),
                financials.previousRevenue(), "Previous revenue is zero; revenue growth could not be calculated.", notes);
        var margin = divide(financials.netProfit().multiply(PERCENT_MULTIPLIER), financials.revenue(),
                "Revenue is zero; net profit margin could not be calculated.", notes);
        var current = divide(financials.currentAssets(), financials.currentLiabilities(),
                "Current liabilities are zero; the current ratio could not be calculated.", notes);
        var debt = divide(financials.totalDebt(), financials.equity(),
                "Equity is zero; the debt-to-equity ratio could not be calculated.", notes);
        return new Metrics(financials.currency(), growth, margin, current, debt, List.copyOf(notes));
    }

    private BigDecimal divide(BigDecimal numerator, BigDecimal denominator, String note, List<String> notes) {
        if (denominator.signum() == 0) {
            notes.add(note);
            return null;
        }
        return numerator.divide(denominator, DECIMAL_PLACES, RoundingMode.HALF_UP);
    }
}
