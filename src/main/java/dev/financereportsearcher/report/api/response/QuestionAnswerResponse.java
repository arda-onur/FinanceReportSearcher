package dev.financereportsearcher.report.api.response;

import dev.financereportsearcher.ai.model.ReportSource;
import dev.financereportsearcher.financial.model.Metrics;
import java.util.List;
import java.util.UUID;

public record QuestionAnswerResponse(UUID reportId, String answer, Metrics metrics, List<ReportSource> retrievedSources) {}
