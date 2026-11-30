package dev.financereportsearcher.ai.tool;

import dev.financereportsearcher.report.service.ReportSearchService.ReportDetails;
import dev.financereportsearcher.report.service.ReportSearchService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class ReportMetricsTools {
    private static final Logger log = LoggerFactory.getLogger(ReportMetricsTools.class);

    private final ReportSearchService reportSearchService;

    public ReportMetricsTools(ReportSearchService reportSearchService) {
        this.reportSearchService = reportSearchService;
    }

    @Tool(description = "Gets one report's company, period, Java-calculated metrics, and relevant report passages through RAG by its UUID. "
            + "Use when the user provides a report ID in the question or refers to a known report ID from conversation history. "
            + "Never invent an ID. Percent fields are already percentages; null means undefined. Cite ratios as [metrics].")
    public ReportDetails getReportMetricsById(
            @ToolParam(description = "The exact report UUID supplied by the user or returned by a report search.") UUID reportId, ToolContext context) {
        log.info("Tool called: getReportMetricsById(reportId={})", reportId);
        String question = (String) context.getContext().get("question");
        return reportSearchService.getReportMetrics(reportId, question);
    }
}
