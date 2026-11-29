package dev.financereportsearcher.support;

import dev.financereportsearcher.financial.model.Financials;
import java.math.BigDecimal;

public final class FinancialTestData {
    private FinancialTestData() {}

    public static Financials financials(String... amounts) {
        return new Financials("TRY", new BigDecimal(amounts[0]), new BigDecimal(amounts[1]),
                new BigDecimal(amounts[2]), new BigDecimal(amounts[3]), new BigDecimal(amounts[4]),
                new BigDecimal(amounts[5]), new BigDecimal(amounts[6]));
    }
}
