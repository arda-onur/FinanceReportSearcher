package dev.financereportsearcher.report.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.financereportsearcher.ai.exception.AiServiceException;
import dev.financereportsearcher.exchangerate.service.ExchangeRateService;
import dev.financereportsearcher.report.api.request.CreateReportRequest;
import dev.financereportsearcher.report.exception.ReportNotFoundException;
import dev.financereportsearcher.report.repository.ReportRepository;
import dev.financereportsearcher.report.service.ReportRetrievalService;
import dev.financereportsearcher.report.service.ReportSearchService;
import dev.financereportsearcher.report.service.ReportService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static dev.financereportsearcher.support.FinancialTestData.financials;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.load-sample-reports=false", "spring.ai.mcp.client.enabled=false"})
@AutoConfigureMockMvc
class ReportApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ReportService reportService;
    @Autowired ReportRepository repository;
    @Autowired ReportSearchService searchService;
    @Autowired ReportRetrievalService retrievalService;
    @Autowired ChatMemory chatMemory;
    @MockitoBean SimpleVectorStore vectors;
    @MockitoBean OllamaChatModel model;
    @MockitoBean ExchangeRateService exchangeRateService;

    private CreateReportRequest request;

    @BeforeEach
    void setup() {
        chatMemory.clear("general");
        request = new CreateReportRequest("Demo Corp", "2025",
                financials("1200000", "1000000", "180000", "600000", "300000", "400000", "800000"),
                "Revenue increased through new customer acquisition. Currency risk and collection periods are monitored.");
    }

    @Test
    void rejectsBlankQuestions() throws Exception {
        ask(" ").andExpect(status().isBadRequest());
    }

    @Test
    void retrievesPassagesOnlyFromSelectedReportIds() {
        UUID id = reportService.create(request).id();
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        assertThat(retrievalService.search("Why did revenue increase?", List.of(id))).isEmpty();

        var search = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectors).similaritySearch(search.capture());
        assertThat(search.getValue().getFilterExpression().toString()).contains(id.toString()).contains("reportId");
    }

    @Test
    void embeddingFailureRollsBackSqlInsert() {
        doThrow(new IllegalStateException("provider unavailable")).when(vectors).add(anyList());

        assertThatThrownBy(() -> reportService.create(request)).isInstanceOf(AiServiceException.class);

        ArgumentCaptor<List<Document>> documents = ArgumentCaptor.captor();
        verify(vectors).add(documents.capture());
        var document = documents.getValue().getFirst();
        UUID id = UUID.fromString(document.getMetadata().get("reportId").toString());
        assertThat(repository.findById(id)).isEmpty();
        verify(vectors).delete(List.of(document.getId()));
    }

    @Test
    void unknownReportIdIsNotReplacedWithAnotherReport() {
        assertThatThrownBy(() -> searchService.getReportMetrics(UUID.randomUUID(), "Show the ratios"))
                .isInstanceOf(ReportNotFoundException.class);
    }

    @Test
    void returnsAnswerForAQuestionOnlyRequest() throws Exception {
        when(model.call(any(Prompt.class))).thenReturn(response("New customers drove revenue growth."));

        ask("Why did revenue increase?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("answer").value("New customers drove revenue growth."))
                .andExpect(jsonPath("reportId").doesNotExist())
                .andExpect(jsonPath("metrics").doesNotExist())
                .andExpect(jsonPath("retrievedSources").doesNotExist());

        var prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        assertThat(prompt.getValue().getContents()).contains("Why did revenue increase?");
    }

    @Test
    void modelFailureReturns502WithoutExposingProviderDetails() throws Exception {
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("private provider details"));

        ask("Why did revenue increase?")
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("detail").value("The AI service could not respond; please try again"));
    }

    @Test
    void remembersEarlierQuestionAndAnswerInTheGeneralConversation() throws Exception {
        when(model.call(any(Prompt.class))).thenReturn(
                response("New enterprise customers increased revenue."),
                response("More customers meant more sales."));

        ask("Why did revenue increase?").andExpect(status().isOk());
        ask("Explain that more simply.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("answer").value("More customers meant more sales."));

        var prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(prompts.capture());
        assertThat(prompts.getAllValues().get(1).getContents()).contains(
                "Why did revenue increase?", "New enterprise customers increased revenue.", "Explain that more simply.");
    }

    private ResultActions ask(String question) throws Exception {
        return mvc.perform(post("/api/questions").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("question", question))));
    }

    private ChatResponse response(String answer) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
    }
}
