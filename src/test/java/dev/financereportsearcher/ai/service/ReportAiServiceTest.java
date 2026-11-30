package dev.financereportsearcher.ai.service;

import dev.financereportsearcher.ai.exception.AiServiceException;
import dev.financereportsearcher.ai.tool.CompanyComparisonTools;
import dev.financereportsearcher.ai.tool.ExchangeRateTools;
import dev.financereportsearcher.ai.tool.ReportMetricsTools;
import dev.financereportsearcher.report.model.Report;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.VectorStore;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class ReportAiServiceTest {
    @Test
    void preservesIndexingFailureWhenCleanupAlsoFails() {
        var vectorStore = mock(VectorStore.class);
        var indexingFailure = new IllegalStateException("indexing failed");
        var cleanupFailure = new IllegalStateException("cleanup failed");
        doThrow(indexingFailure).when(vectorStore).add(anyList());
        doThrow(cleanupFailure).when(vectorStore).delete(anyList());
        var indexer = new ReportAiService(mock(ChatClient.class), vectorStore, new ReportChunker(), mock(CompanyComparisonTools.class), mock(ExchangeRateTools.class), mock(ReportMetricsTools.class));
        var report = new Report(UUID.randomUUID(), "Demo", "2025", null, "A financial report");

        assertThatThrownBy(() -> indexer.index(report))
                .isInstanceOf(AiServiceException.class)
                .hasCause(indexingFailure)
                .satisfies(failure -> org.assertj.core.api.Assertions.assertThat(failure.getCause().getSuppressed())
                        .containsExactly(cleanupFailure));
    }
}
