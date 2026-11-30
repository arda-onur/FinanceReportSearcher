package dev.financereportsearcher.ai.tool;

import dev.financereportsearcher.financial.service.FinancialCalculator;
import dev.financereportsearcher.report.api.response.ReportSummaryResponse;
import dev.financereportsearcher.report.service.ReportSearchService.ReportDetails;
import dev.financereportsearcher.report.service.ReportSearchService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;

import static dev.financereportsearcher.support.FinancialTestData.financials;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportMetricsToolsTest {
    @Test
    void toolCallbackReturnsServerCalculatedMetrics() {
        var metrics = new FinancialCalculator().calculate(
                financials("1200", "1000", "180", "600", "300", "400", "800"));
        UUID reportId = UUID.randomUUID();
        var service = mock(ReportSearchService.class);
        String question = "What are the report metrics?";
        when(service.getReportMetrics(reportId, question)).thenReturn(
                new ReportDetails(new ReportSummaryResponse(reportId, "Demo", "2026", metrics), List.of()));
        var callback = ToolCallbacks.from(new ReportMetricsTools(service))[0];
        assertThat(callback.getToolDefinition().name()).isEqualTo("getReportMetricsById");
        assertThat(callback.call("{\"reportId\":\"" + reportId + "\"}", new ToolContext(Map.of("question", question))))
                .contains("\"revenueGrowthPercent\":20.00")
                .contains("\"netMarginPercent\":15.00");
        verify(service).getReportMetrics(reportId, question);
    }
}
