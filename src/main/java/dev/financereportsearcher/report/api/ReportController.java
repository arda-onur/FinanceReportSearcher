package dev.financereportsearcher.report.api;

import dev.financereportsearcher.report.api.request.CreateReportRequest;
import dev.financereportsearcher.report.api.request.QuestionRequest;
import dev.financereportsearcher.report.api.response.QuestionAnswerResponse;
import dev.financereportsearcher.report.api.response.ReportSummaryResponse;
import dev.financereportsearcher.report.service.ReportService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<ReportSummaryResponse> create(@Valid @RequestBody CreateReportRequest request) {
        ReportSummaryResponse report = reportService.create(request);
        return ResponseEntity.created(URI.create("/api/reports/" + report.id())).body(report);
    }

    @GetMapping
    public List<ReportSummaryResponse> list() {
        return reportService.list();
    }

    @GetMapping("/{id}")
    public ReportSummaryResponse get(@PathVariable UUID id) {
        return reportService.get(id);
    }

    @PostMapping("/{id}/questions")
    public QuestionAnswerResponse ask(@PathVariable UUID id, @Valid @RequestBody QuestionRequest request) {
        return reportService.ask(id, request.question());
    }
}
