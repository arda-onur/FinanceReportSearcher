package dev.financereportsearcher.report.service;

import dev.financereportsearcher.ai.model.ReportSource;
import dev.financereportsearcher.financial.service.FinancialCalculator;
import dev.financereportsearcher.report.api.response.ReportSummaryResponse;
import dev.financereportsearcher.report.exception.ReportNotFoundException;
import dev.financereportsearcher.report.model.Report;
import dev.financereportsearcher.report.repository.ReportRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ReportSearchService {
    private static final int MAX_RESULTS = 40;

    private final ReportRepository repository;
    private final FinancialCalculator calculator;
    private final ReportRetrievalService retrievalService;

    public ReportSearchService(ReportRepository repository, FinancialCalculator calculator, ReportRetrievalService retrievalService) {
        this.repository = repository;
        this.calculator = calculator;
        this.retrievalService = retrievalService;
    }

    public ReportDetails getReportMetrics(UUID reportId, String question) {
        Report report = repository.findById(reportId).orElseThrow(ReportNotFoundException::new);
        var summary = new ReportSummaryResponse(report.getId(), report.getCompany(), report.getPeriod(),
                calculator.calculate(report.getFinancials()));
        List<ReportSource> sources = retrievalService.search(question, List.of(reportId));
        return new ReportDetails(summary, sources);
    }

    public SearchResult search(String question, String company, String period, SortBy sortBy, Boolean growingOnly, Integer limit) {
        List<CompanyMetrics> reports = loadReports();
        if (period != null && !period.isBlank()) {
            String requestedPeriod = period.strip().toLowerCase(Locale.ROOT);
            reports = reports.stream()
                    .filter(report -> report.period().toLowerCase(Locale.ROOT).contains(requestedPeriod))
                    .toList();
        }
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
                .toList();

        List<UUID> reportIds = results.stream().map(CompanyMetrics::id).toList();
        List<ReportSource> sources = retrievalService.search(question, reportIds);
        return new SearchResult(matchedCount, results, sources);
    }

    private List<CompanyMetrics> loadReports() {
        return repository.findAllByOrderByCompanyAscPeriodAsc().stream()
                .map(this::toCompanyMetrics)
                .toList();
    }

    private List<CompanyMetrics> filterByCompany(List<CompanyMetrics> reports, String company) {
        String companyName = company.strip().toLowerCase(Locale.ROOT);
        return reports.stream()
                .filter(report -> report.company().toLowerCase(Locale.ROOT).contains(companyName))
                .toList();
    }

    private List<CompanyMetrics> selectLatestReports(List<CompanyMetrics> reports) {
        Map<String, CompanyMetrics> latestByCompany = new LinkedHashMap<>();
        for (CompanyMetrics report : reports) {
            CompanyMetrics previous = latestByCompany.get(report.company());
            if (previous == null || report.period().compareTo(previous.period()) > 0) {
                latestByCompany.put(report.company(), report);
            }
        }
        return List.copyOf(latestByCompany.values());
    }

    private List<CompanyMetrics> filterGrowingReports(List<CompanyMetrics> reports) {
        return reports.stream()
                .filter(this::hasRevenueGrowth)
                .toList();
    }

    private boolean hasRevenueGrowth(CompanyMetrics report) {
        BigDecimal growth = report.revenueGrowthPercent();
        return growth != null && growth.compareTo(BigDecimal.ZERO) > 0;
    }

    private Comparator<CompanyMetrics> sortOrder(SortBy sortBy) {
        SortBy selectedSort = sortBy == null ? SortBy.COMPANY : sortBy;
        Comparator<BigDecimal> highestFirst = Comparator.nullsLast(Comparator.reverseOrder());

        return switch (selectedSort) {
            case NET_MARGIN -> Comparator.comparing(CompanyMetrics::netMarginPercent, highestFirst);
            case REVENUE_GROWTH -> Comparator.comparing(CompanyMetrics::revenueGrowthPercent, highestFirst);
            case COMPANY -> Comparator.comparing(CompanyMetrics::company)
                    .thenComparing(CompanyMetrics::period);
        };
    }

    private int resultLimit(Integer limit) {
        if (limit == null) {
            return MAX_RESULTS;
        }
        return Math.max(1, Math.min(limit, MAX_RESULTS));
    }

    private CompanyMetrics toCompanyMetrics(Report report) {
        var metrics = calculator.calculate(report.getFinancials());
        return new CompanyMetrics(report.getId(), report.getCompany(), report.getPeriod(),
                metrics.netMarginPercent(), metrics.revenueGrowthPercent());
    }

    public enum SortBy { NET_MARGIN, REVENUE_GROWTH, COMPANY }

    public record CompanyMetrics(UUID id, String company, String period, BigDecimal netMarginPercent, BigDecimal revenueGrowthPercent) {}

    public record SearchResult(int matchedCount, List<CompanyMetrics> reports, List<ReportSource> sources) {}

    public record ReportDetails(ReportSummaryResponse report, List<ReportSource> sources) {}
}
