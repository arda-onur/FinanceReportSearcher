package dev.financereportsearcher.financial.service;

import org.junit.jupiter.api.Test;

import static dev.financereportsearcher.support.FinancialTestData.financials;
import static org.assertj.core.api.Assertions.assertThat;

class FinancialCalculatorTest {
    private final FinancialCalculator calculator = new FinancialCalculator();

    @Test
    void computesRatiosWithDecimalArithmetic() {
        var result = calculator.calculate(financials("1200000", "1000000", "180000", "600000", "300000", "400000", "800000"));
        assertThat(result.revenueGrowthPercent()).isEqualByComparingTo("20.00");
        assertThat(result.netMarginPercent()).isEqualByComparingTo("15.00");
        assertThat(result.currentRatio()).isEqualByComparingTo("2.00");
        assertThat(result.debtToEquity()).isEqualByComparingTo("0.50");
        assertThat(result.notes()).isEmpty();
    }

    @Test
    void returnsNullAndExplanationForZeroDenominators() {
        var result = calculator.calculate(financials("0", "0", "0", "0", "0", "0", "0"));
        assertThat(result.revenueGrowthPercent()).isNull();
        assertThat(result.netMarginPercent()).isNull();
        assertThat(result.currentRatio()).isNull();
        assertThat(result.debtToEquity()).isNull();
        assertThat(result.notes()).hasSize(4);
    }

    @Test
    void preservesLossesAndDecliningRevenue() {
        var result = calculator.calculate(financials("800", "1000", "-100", "100", "300", "500", "600"));
        assertThat(result.revenueGrowthPercent()).isEqualByComparingTo("-20");
        assertThat(result.netMarginPercent()).isEqualByComparingTo("-12.5");
        assertThat(result.currentRatio()).isEqualByComparingTo("0.33");
        assertThat(result.debtToEquity()).isEqualByComparingTo("0.83");
    }

}
