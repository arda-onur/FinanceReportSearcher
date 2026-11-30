package dev.financereportsearcher.report.service;

import dev.financereportsearcher.ai.service.ReportAiService;
import dev.financereportsearcher.financial.service.FinancialCalculator;
import dev.financereportsearcher.report.api.request.CreateReportRequest;
import dev.financereportsearcher.report.api.response.ReportSummaryResponse;
import dev.financereportsearcher.report.exception.ReportNotFoundException;
import dev.financereportsearcher.report.model.Report;
import dev.financereportsearcher.report.repository.ReportRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {
    private final ReportRepository repository;
    private final FinancialCalculator calculator;
    private final ReportAiService aiService;

    public ReportService(ReportRepository repository, FinancialCalculator calculator, ReportAiService aiService) {
        this.repository = repository;
        this.calculator = calculator;
        this.aiService = aiService;
    }

    @Transactional
    public ReportSummaryResponse create(CreateReportRequest request) {
        Report report = new Report(UUID.randomUUID(), request.company(), request.period(),
                request.financials(), request.text());

        report = repository.save(report);
        aiService.index(report);
        return toSummary(report);
    }

    public List<ReportSummaryResponse> list() {
        return repository.findAllByOrderByCompanyAscPeriodAsc().stream()
                .map(this::toSummary)
                .toList();
    }

    public ReportSummaryResponse get(UUID id) {
        return toSummary(findReport(id));
    }

    private Report findReport(UUID id) {
        return repository.findById(id).orElseThrow(ReportNotFoundException::new);
    }

    private ReportSummaryResponse toSummary(Report report) {
        return new ReportSummaryResponse(report.getId(), report.getCompany(), report.getPeriod(),
                calculator.calculate(report.getFinancials()));
    }
}
