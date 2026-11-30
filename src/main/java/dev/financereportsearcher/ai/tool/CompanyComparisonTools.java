package dev.financereportsearcher.ai.tool;

import dev.financereportsearcher.report.service.ReportSearchService.SearchResult;
import dev.financereportsearcher.report.service.ReportSearchService.SortBy;
import dev.financereportsearcher.report.service.ReportSearchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class CompanyComparisonTools {
    private static final Logger log = LoggerFactory.getLogger(CompanyComparisonTools.class);

    private final ReportSearchService reportSearchService;

    public CompanyComparisonTools(ReportSearchService reportSearchService) {
        this.reportSearchService = reportSearchService;
    }

    @Tool(description = "Search company metrics and relevant report passages through RAG without a report ID. Use for margins, growth, risks, business events, and reasons for changes. "
            + "Use period to select a year before limiting results. With a company name, return its available periods; otherwise compare each company's latest period. "
            + "Use NET_MARGIN for highest margins, REVENUE_GROWTH for fastest growth, and growingOnly for positive growth. "
            + "Values are percentages. matchedCount counts matches before the result limit.")
    public SearchResult searchCompanyMetrics(
            @ToolParam(required = false, description = "Company name or partial name, such as HarborPay. Omit for all companies.") String company,
            @ToolParam(required = false, description = "Reporting period or year, such as 2026. Supply when the question specifies a year.") String period,
            @ToolParam(required = false, description = "NET_MARGIN, REVENUE_GROWTH, or COMPANY. Default COMPANY sorts by company and period.") SortBy sortBy,
            @ToolParam(required = false, description = "True to keep only reports with positive revenue growth. Default false.") Boolean growingOnly,
            @ToolParam(required = false, description = "Maximum rows to return, from 1 to 40. Default 40. Use 5 for a top-five question.") Integer limit, ToolContext context) {
        log.info("Tool called: searchCompanyMetrics(company={}, period={}, sortBy={}, growingOnly={}, limit={})",
                company, period, sortBy, growingOnly, limit);
        String question = (String) context.getContext().get("question");
        return reportSearchService.search(question, company, period, sortBy, growingOnly, limit);
    }
}
