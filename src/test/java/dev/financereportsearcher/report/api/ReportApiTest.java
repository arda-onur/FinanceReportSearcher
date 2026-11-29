package dev.financereportsearcher.report.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.financereportsearcher.report.api.request.CreateReportRequest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

import static dev.financereportsearcher.support.FinancialTestData.financials;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.load-sample-reports=false")
@AutoConfigureMockMvc
class ReportApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean SimpleVectorStore vectors;
    @MockitoBean OllamaChatModel model;

    private CreateReportRequest request;

    @BeforeEach
    void setup() {
        request = new CreateReportRequest("Demo Corp", "2025", financials("1200000", "1000000", "180000", "600000", "300000", "400000", "800000"),
                "Revenue increased through new customer acquisition. Currency risk and collection periods are monitored.");
    }

    @Test
    void analysisWorksWithoutModelCalls() throws Exception {
        mvc.perform(post("/api/analysis").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request.financials())))
                .andExpect(status().isOk()).andExpect(jsonPath("netMarginPercent").value(15.0));
        verifyNoInteractions(vectors);
    }

    @Test
    void rejectsNegativeRevenueAndBlankQuestions() throws Exception {
        var bad = financials("-1", "1000", "10", "10", "10", "10", "10");
        mvc.perform(post("/api/analysis").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(bad)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("errors[0].field").value("revenue"));
        mvc.perform(post("/api/reports/" + UUID.randomUUID() + "/questions")
                .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void savesReportAndUsesReportFilterForRetrieval() throws Exception {
        String body = createReport();
        String id = mapper.readTree(body).get("id").asText();
        mvc.perform(get("/api/reports/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("company").value("Demo Corp"));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(
                new Generation(new AssistantMessage("No supporting report passages were found.")))));
        mvc.perform(post("/api/reports/" + id + "/questions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Why did revenue increase?\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("retrievedSources").isEmpty())
                .andExpect(jsonPath("answer").value("No supporting report passages were found."));
        var search = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectors).similaritySearch(search.capture());
        assertThat(search.getValue().getFilterExpression().toString()).contains(id).contains("reportId");
        verify(model).call(any(Prompt.class));
    }

    @Test
    void embeddingFailureRollsBackSqlInsert() throws Exception {
        doThrow(new IllegalStateException("provider unavailable")).when(vectors).add(anyList());
        mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isBadGateway());
        ArgumentCaptor<List<Document>> documents = ArgumentCaptor.captor();
        verify(vectors).add(documents.capture());
        var doc = documents.getValue().getFirst();
        String id = doc.getMetadata().get("reportId").toString();
        mvc.perform(get("/api/reports/" + id)).andExpect(status().isNotFound());
        verify(vectors).delete(List.of(doc.getId()));
    }

    @Test
    void missingReportReturns404() throws Exception {
        mvc.perform(get("/api/reports/" + UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void returnsModelAnswerAlongsideRetrievedPassagesAndJavaMetrics() throws Exception {
        String id = mapper.readTree(createReport()).get("id").asText();
        var passage = new Document("New customer acquisition {segment: enterprise} increased revenue.",
                java.util.Map.of("reportId", id, "chunk", 1));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(passage));
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(
                new Generation(new AssistantMessage("New customers drove revenue growth [1].")))));
        mvc.perform(post("/api/reports/" + id + "/questions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Why did revenue increase?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("answer").value("New customers drove revenue growth [1]."))
                .andExpect(jsonPath("retrievedSources[0].text").value(passage.getText()))
                .andExpect(jsonPath("retrievedSources[0].number").value(1))
                .andExpect(jsonPath("metrics.revenueGrowthPercent").value(20.0));
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        assertThat(prompt.getValue().getContents())
                .contains("revenueGrowthPercent=20.00", "netMarginPercent=15.00");
    }

    @Test
    void modelFailureReturns502WithoutExposingProviderDetails() throws Exception {
        String id = mapper.readTree(createReport()).get("id").asText();
        var passage = new Document("Revenue increased thanks to new customers.", java.util.Map.of("chunk", 1));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(passage));
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("private provider details"));

        mvc.perform(post("/api/reports/" + id + "/questions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Why did revenue increase?\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("detail").value("The AI service could not respond; please try again"));
    }

    @Test
    void remembersEarlierQuestionAndAnswerWhenFollowUpHasNoNewSources() throws Exception {
        String id = mapper.readTree(createReport()).get("id").asText();
        var passage = new Document("New enterprise customers increased revenue.", java.util.Map.of("chunk", 1));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(passage), List.of());
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("New enterprise customers increased revenue [1].")))),
                new ChatResponse(List.of(new Generation(new AssistantMessage("More customers meant more sales [1].")))));

        ask(id, "Why did revenue increase?")
                .andExpect(status().isOk());
        ask(id, "Explain that more simply.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("answer").value("More customers meant more sales [1]."))
                .andExpect(jsonPath("retrievedSources").isEmpty());

        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(prompts.capture());
        assertThat(prompts.getAllValues().get(1).getContents()).contains(
                "Why did revenue increase?",
                "New enterprise customers increased revenue [1].",
                "Explain that more simply.");
    }

    @Test
    void keepsConversationHistorySeparateForDifferentReports() throws Exception {
        String firstId = mapper.readTree(createReport()).get("id").asText();
        String secondId = mapper.readTree(createReport()).get("id").asText();
        var passage = new Document("Revenue increased through new customers.", java.util.Map.of("chunk", 1));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(passage));
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("The first conversation marker is ALPHA_RECORD.")))),
                new ChatResponse(List.of(new Generation(new AssistantMessage("Revenue increased through new customers [1].")))));

        ask(firstId, "Remember ALPHA_RECORD for this conversation.").andExpect(status().isOk());
        ask(secondId, "Why did revenue increase?").andExpect(status().isOk());

        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(prompts.capture());
        assertThat(prompts.getAllValues().get(1).getContents()).doesNotContain("ALPHA_RECORD");
    }

    private org.springframework.test.web.servlet.ResultActions ask(String reportId, String question) throws Exception {
        return mvc.perform(post("/api/reports/" + reportId + "/questions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(java.util.Map.of("question", question))));
    }

    private String createReport() throws Exception {
        return mvc.perform(post("/api/reports").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }
}
