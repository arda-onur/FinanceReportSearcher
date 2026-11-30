package dev.financereportsearcher.report.service;

import dev.financereportsearcher.ai.exception.AiServiceException;
import dev.financereportsearcher.ai.model.ReportSource;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

@Service
public class ReportRetrievalService {
    private static final Logger log = LoggerFactory.getLogger(ReportRetrievalService.class);
    private final VectorStore vectorStore;

    public ReportRetrievalService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    public List<ReportSource> search(String question, List<UUID> reportIds) {
        if (reportIds.isEmpty()) {
            return List.of();
        }
        try {
            log.info("RAG search: reportCount={}, question={}", reportIds.size(), question);
            List<Object> ids = new ArrayList<>();
            for (UUID reportId : reportIds) {
                ids.add(reportId.toString());
            }
            var request = SearchRequest.builder()
                    .query(question)
                    .topK(4)
                    .similarityThreshold(0.0)
                    .filterExpression(new FilterExpressionBuilder().in("reportId", ids).build());

            List<Document> documents = vectorStore.similaritySearch(request.build());
            List<ReportSource> sources = new ArrayList<>();
            if (documents == null) {
                return sources;
            }
            for (Document document : documents) {
                var metadata = document.getMetadata();
                sources.add(new ReportSource(
                        sources.size() + 1,
                        document.getId(),
                        UUID.fromString((String) metadata.get("reportId")),
                        (String) metadata.get("company"),
                        (String) metadata.get("period"),
                        ((Number) metadata.get("chunk")).intValue(),
                        document.getText()));
            }
            log.info("RAG result: {} passages", sources.size());
            return sources;
        } catch (RuntimeException failure) {
            throw new AiServiceException("Could not search report passages. Check the Ollama connection.", failure);
        }
    }
}
