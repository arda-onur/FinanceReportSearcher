package dev.financereportsearcher.ai.tool;

import dev.financereportsearcher.report.api.response.ReportSummaryResponse;
import dev.financereportsearcher.report.repository.ReportRepository;
import dev.financereportsearcher.report.model.Report;
import dev.financereportsearcher.financial.service.FinancialCalculator;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class ReportSearchTools {
    private static final Logger log = LoggerFactory.getLogger(ReportSearchTools.class);
    private static final int MAX_RESULTS = 40;

    private final ReportRepository repository;
    private final FinancialCalculator calculator;

    public ReportSearchTools(ReportRepository repository, FinancialCalculator calculator) {
        this.repository = repository;
        this.calculator = calculator;
    }

    @Tool(description = "Search financial ratios across stored reports without a report ID. "
            + "For a named company, use its full or partial name and return its available periods. "
            + "With no company, compare only the latest available period of each company. "
            + "Use NET_MARGIN for highest margins, REVENUE_GROWTH for fastest growth, "
            + "and growingOnly=true for companies whose revenue increased. Values are Java-calculated percentages. "
            + "matchedCount is the number of matches before the result limit.")
    public SearchResult searchFinancialReports(
            @ToolParam(required = false, description = "Company name or partial name, such as HarborPay. Omit for all companies.") String company,
            @ToolParam(required = false, description = "NET_MARGIN, REVENUE_GROWTH, or COMPANY. Default COMPANY sorts by company and period.") SortBy sortBy,
            @ToolParam(required = false, description = "True to keep only reports with positive revenue growth. Default false.") Boolean growingOnly,
            @ToolParam(required = false, description = "Maximum rows to return, from 1 to 40. Default 40. Use 5 for a top-five question.") Integer limit) {
        log.info("Tool called: searchFinancialReports(company={}, sortBy={}, growingOnly={}, limit={})",
                company, sortBy, growingOnly, limit);

        List<ReportSummaryResponse> reports = loadReports();
        if (company != null && !company.isBlank()) {
            reports = filterByCompany(reports, company);
        } else {
            reports = selectLatestReports(reports);
        }

        if (Boolean.TRUE.equals(growingOnly)) {
            reports = filterGrowingReports(reports);
        }

        int matchedCount = reports.size();
        List<CompanyMetrics> results = reports.stream()
                .sorted(sortOrder(sortBy))
                .limit(resultLimit(limit))
                .map(this::toCompanyMetrics)
                .toList();

        return new SearchResult(matchedCount, results);
    }

    private List<ReportSummaryResponse> loadReports() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(Report::getCompany).thenComparing(Report::getPeriod))
                .map(report -> new ReportSummaryResponse(report.getId(), report.getCompany(),
                        report.getPeriod(), calculator.calculate(report.getFinancials())))
                .toList();
    }

    private List<ReportSummaryResponse> filterByCompany(List<ReportSummaryResponse> reports, String company) {
        String companyName = company.strip().toLowerCase(Locale.ROOT);
        return reports.stream()
                .filter(report -> report.company().toLowerCase(Locale.ROOT).contains(companyName))
                .toList();
    }

    private List<ReportSummaryResponse> selectLatestReports(List<ReportSummaryResponse> reports) {
        Map<String, ReportSummaryResponse> latestByCompany = new LinkedHashMap<>();
        for (ReportSummaryResponse report : reports) {
            ReportSummaryResponse previous = latestByCompany.get(report.company());
            if (previous == null || report.period().compareTo(previous.period()) > 0) {
                latestByCompany.put(report.company(), report);
            }
        }
        return List.copyOf(latestByCompany.values());
    }

    private List<ReportSummaryResponse> filterGrowingReports(List<ReportSummaryResponse> reports) {
        return reports.stream()
                .filter(this::hasRevenueGrowth)
                .toList();
    }

    private boolean hasRevenueGrowth(ReportSummaryResponse report) {
        BigDecimal growth = report.metrics().revenueGrowthPercent();
        return growth != null && growth.compareTo(BigDecimal.ZERO) > 0;
    }

    private Comparator<ReportSummaryResponse> sortOrder(SortBy sortBy) {
        SortBy selectedSort = sortBy == null ? SortBy.COMPANY : sortBy;
        Comparator<BigDecimal> highestFirst = Comparator.nullsLast(Comparator.reverseOrder());

        return switch (selectedSort) {
            case NET_MARGIN -> Comparator.comparing(report -> report.metrics().netMarginPercent(), highestFirst);
            case REVENUE_GROWTH -> Comparator.comparing(report -> report.metrics().revenueGrowthPercent(), highestFirst);
            case COMPANY -> Comparator.comparing(ReportSummaryResponse::company)
                    .thenComparing(ReportSummaryResponse::period);
        };
    }

    private int resultLimit(Integer limit) {
        if (limit == null) {
            return MAX_RESULTS;
        }
        return Math.max(1, Math.min(limit, MAX_RESULTS));
    }

    private CompanyMetrics toCompanyMetrics(ReportSummaryResponse report) {
        return new CompanyMetrics(report.company(), report.period(),
                report.metrics().netMarginPercent(), report.metrics().revenueGrowthPercent());
    }

    public enum SortBy { NET_MARGIN, REVENUE_GROWTH, COMPANY }

    public record CompanyMetrics(String company, String period, BigDecimal netMarginPercent, BigDecimal revenueGrowthPercent) {}

    public record SearchResult(int matchedCount, List<CompanyMetrics> reports) {}
}
