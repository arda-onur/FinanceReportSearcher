package dev.financereportsearcher.ai.service;

import dev.financereportsearcher.ai.exception.AiServiceException;
import dev.financereportsearcher.ai.tool.CompanyComparisonTools;
import dev.financereportsearcher.ai.tool.ExchangeRateTools;
import dev.financereportsearcher.ai.tool.ReportMetricsTools;
import dev.financereportsearcher.report.model.Report;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

@Service
public class ReportAiService {
    private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final ReportChunker chunker;
    private final CompanyComparisonTools companyComparisonTools;
    private final ExchangeRateTools exchangeRateTools;
    private final ReportMetricsTools reportMetricsTools;

    public ReportAiService(ChatClient chatClient, VectorStore vectorStore,
                           ReportChunker chunker, CompanyComparisonTools companyComparisonTools, ExchangeRateTools exchangeRateTools, ReportMetricsTools reportMetricsTools) {
        this.chatClient = chatClient;
        this.vectorStore = vectorStore;
        this.chunker = chunker;
        this.companyComparisonTools = companyComparisonTools;
        this.exchangeRateTools = exchangeRateTools;
        this.reportMetricsTools = reportMetricsTools;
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

    public String ask(String question) {
        return callModel("general", question);
    }

    private String callModel(String conversationId, String question) {
        try {
            String answer = chatClient.prompt()
                    .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, conversationId))
                    .user(question)
                    .toolContext(Map.of("question", question))
                    .tools(reportMetricsTools, companyComparisonTools, exchangeRateTools)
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

    private void removePartialIndex(List<Document> documents, RuntimeException originalFailure) {
        try {
            vectorStore.delete(documents.stream().map(Document::getId).toList());
        } catch (RuntimeException cleanupFailure) {
            originalFailure.addSuppressed(cleanupFailure);
        }
    }
}
