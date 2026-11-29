package dev.financereportsearcher.ai.service;

import dev.financereportsearcher.report.model.Report;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import static org.assertj.core.api.Assertions.assertThat;

class ReportChunkerTest {
    private final ReportChunker chunker = new ReportChunker();

    @Test
    void preservesReportContentAndMetadataAcrossTokenChunks() {
        UUID reportId = UUID.randomUUID();
        String text = IntStream.range(0, 150)
                .mapToObj(index -> "Revenue item " + index + " increased through new enterprise customers.")
                .collect(Collectors.joining(" ")) + " End.";
        var documents = chunker.split(new Report(reportId, "Demo", "2025", null, text));

        assertThat(documents.size()).isGreaterThan(1);
        assertThat(documents).allSatisfy(document -> {
            assertThat(document.getText()).isNotBlank();
            assertThat(document.getMetadata()).containsEntry("reportId", reportId.toString());
        });
        for (int index = 0; index < documents.size(); index++) {
            assertThat(documents.get(index).getMetadata()).containsEntry("chunk", index + 1);
        }
        assertThat(documents).extracting(Document::getId).doesNotHaveDuplicates();
        String reconstructed = documents.stream().map(Document::getText).collect(Collectors.joining(" "));
        assertThat(reconstructed.replaceAll("\\s+", " ").trim()).isEqualTo(text);
    }

    @Test
    void keepsLowTokenReportInOneChunkEvenWhenItExceedsOldCharacterLimit() {
        String text = "Subscription revenue increased. ".repeat(45).strip();
        var documents = chunker.split(new Report(UUID.randomUUID(), "Demo", "2025", null, text));

        assertThat(text.length()).isGreaterThan(1200);
        assertThat(documents).hasSize(1);
        assertThat(documents.getFirst().getText()).isEqualTo(text);
        assertThat(documents.getFirst().getMetadata()).containsEntry("chunk", 1);
    }
}
