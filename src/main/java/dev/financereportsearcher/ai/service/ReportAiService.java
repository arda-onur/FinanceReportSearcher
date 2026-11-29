package dev.financereportsearcher.ai.service;

import dev.financereportsearcher.ai.exception.AiServiceException;
import dev.financereportsearcher.ai.model.ReportSource;
import dev.financereportsearcher.ai.tool.FinancialTools;
import dev.financereportsearcher.ai.tool.ReportSearchTools;
import dev.financereportsearcher.financial.model.Metrics;
import dev.financereportsearcher.report.model.Report;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

@Service
public class ReportAiService {
    private static final int MAX_SOURCES = 4;
    private static final double MIN_SIMILARITY = 0.3;

    private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final ReportChunker chunker;
    private final ReportSearchTools reportSearchTools;

    public ReportAiService(ChatClient chatClient, VectorStore vectorStore,
                           ReportChunker chunker, ReportSearchTools reportSearchTools) {
        this.chatClient = chatClient;
        this.vectorStore = vectorStore;
        this.chunker = chunker;
        this.reportSearchTools = reportSearchTools;
    }

    public void index(Report report) {
        List<Document> documents = chunker.split(report);
        try {

            vectorStore.add(documents);
        } catch (RuntimeException failure) {
            removePartialIndex(documents, failure);
            throw new AiServiceException("Could not create report embeddings. Check Ollama and the embedding model.", failure);
        }
    }

    public List<ReportSource> findSources(UUID reportId, String question) {
        try {
            SearchRequest request = SearchRequest.builder()
                    .query(question)
                    .topK(MAX_SOURCES)
                    .similarityThreshold(MIN_SIMILARITY)

                    .filterExpression(new FilterExpressionBuilder().eq("reportId", reportId.toString()).build())
                    .build();
            List<Document> documents = vectorStore.similaritySearch(request);
            List<ReportSource> sources = new ArrayList<>();
            if (documents == null) {
                return sources;
            }
            for (Document document : documents) {
                int chunk = ((Number) document.getMetadata().get("chunk")).intValue();
                sources.add(new ReportSource(sources.size() + 1, document.getId(), chunk, document.getText()));
            }
            return sources;
        } catch (RuntimeException failure) {
            throw new AiServiceException("Could not search the report. Check the Ollama connection.", failure);
        }
    }

    public String answer(Report report, String question, Metrics metrics, List<ReportSource> sources) {
        try {
            String answer = chatClient.prompt()
                    .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, report.getId().toString()))
                    .messages(new UserMessage(buildPrompt(report, question, metrics, sources)))
                    .tools(new FinancialTools(metrics), reportSearchTools)
                    .call()
                    .content();
            if (answer == null || answer.isBlank()) {
                throw new IllegalStateException("The model returned an empty response");
            }
            return answer;
        } catch (RuntimeException failure) {
            throw new AiServiceException("The AI service could not respond; please try again", failure);
        }
    }

    private String buildPrompt(Report report, String question, Metrics metrics, List<ReportSource> sources) {
        StringBuilder context = new StringBuilder();
        for (ReportSource source : sources) {
            context.append("[%d]\n%s\n".formatted(source.number(), source.text()));
        }
        return """
                Company: %s
                Period: %s
                <report-data>
                %s</report-data>
                <calculated-metrics>
                %s
                </calculated-metrics>
                Question: %s
                """.formatted(report.getCompany(), report.getPeriod(), context, metrics, question);
    }

    private void removePartialIndex(List<Document> documents, RuntimeException originalFailure) {
        try {
            vectorStore.delete(documents.stream().map(Document::getId).toList());
        } catch (RuntimeException cleanupFailure) {

            originalFailure.addSuppressed(cleanupFailure);
        }
    }
}
