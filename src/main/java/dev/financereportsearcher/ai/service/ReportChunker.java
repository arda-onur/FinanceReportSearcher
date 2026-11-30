package dev.financereportsearcher.ai.service;

import dev.financereportsearcher.report.model.Report;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

@Component
public class ReportChunker {
    private final TokenTextSplitter splitter = TokenTextSplitter.builder()
            .withChunkSize(400)
            .withMinChunkLengthToEmbed(0)
            .build();

    public List<Document> split(Report report) {
        Document document = new Document(report.getText(), Map.of(
                "reportId", report.getId().toString(),
                "company", report.getCompany(),
                "period", report.getPeriod()));
        List<Document> chunks = splitter.split(document);
        for (int index = 0; index < chunks.size(); index++) {
            chunks.get(index).getMetadata().put("chunk", index + 1);
        }
        return chunks;
    }
}
