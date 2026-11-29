package dev.financereportsearcher.ai.tool;

import dev.financereportsearcher.financial.service.FinancialCalculator;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;

import static dev.financereportsearcher.support.FinancialTestData.financials;
import static org.assertj.core.api.Assertions.assertThat;

class FinancialToolsTest {
    @Test
    void toolCallbackReturnsServerCalculatedMetrics() {
        var metrics = new FinancialCalculator().calculate(
                financials("1200", "1000", "180", "600", "300", "400", "800"));
        var callback = ToolCallbacks.from(new FinancialTools(metrics))[0];
        assertThat(callback.getToolDefinition().name()).isEqualTo("getFinancialMetrics");
        assertThat(callback.call("{}"))
                .contains("\"revenueGrowthPercent\":20.00")
                .contains("\"netMarginPercent\":15.00");
    }
}
