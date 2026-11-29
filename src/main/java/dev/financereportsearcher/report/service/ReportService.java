package dev.financereportsearcher.report.service;

import dev.financereportsearcher.ai.model.ReportSource;
import dev.financereportsearcher.ai.service.ReportAiService;
import dev.financereportsearcher.financial.model.Metrics;
import dev.financereportsearcher.financial.service.FinancialCalculator;
import dev.financereportsearcher.report.api.request.CreateReportRequest;
import dev.financereportsearcher.report.api.response.QuestionAnswerResponse;
import dev.financereportsearcher.report.api.response.ReportSummaryResponse;
import dev.financereportsearcher.report.model.Report;
import dev.financereportsearcher.report.exception.ReportNotFoundException;
import dev.financereportsearcher.report.repository.ReportRepository;
import java.util.Comparator;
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
        return repository.findAll().stream()
                .sorted(Comparator.comparing(Report::getCompany).thenComparing(Report::getPeriod))
                .map(this::toSummary)
                .toList();
    }

    public ReportSummaryResponse get(UUID id) {
        return toSummary(findReport(id));
    }

    public QuestionAnswerResponse ask(UUID reportId, String question) {
        Report report = findReport(reportId);
        Metrics metrics = calculator.calculate(report.getFinancials());
        List<ReportSource> sources = aiService.findSources(reportId, question);

        String answer = aiService.answer(report, question, metrics, sources);
        return new QuestionAnswerResponse(reportId, answer, metrics, sources);
    }

    private Report findReport(UUID id) {
        return repository.findById(id).orElseThrow(ReportNotFoundException::new);
    }

    private ReportSummaryResponse toSummary(Report report) {
        return new ReportSummaryResponse(report.getId(), report.getCompany(), report.getPeriod(),
                calculator.calculate(report.getFinancials()));
    }
}
