package dev.financereportsearcher.report.api.response;

import dev.financereportsearcher.financial.model.Metrics;
import java.util.UUID;

public record ReportSummaryResponse(UUID id, String company, String period, Metrics metrics) {}
