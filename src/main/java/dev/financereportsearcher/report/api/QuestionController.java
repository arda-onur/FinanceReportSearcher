package dev.financereportsearcher.report.api;

import dev.financereportsearcher.ai.exception.AiServiceException;
import dev.financereportsearcher.ai.tool.ReportSearchTools;
import dev.financereportsearcher.report.api.request.QuestionRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {
    private static final String CONVERSATION_ID = "general";
    private final ChatClient chatClient;
    private final ReportSearchTools tools;

    public QuestionController(ChatClient.Builder builder, ReportSearchTools tools, ChatMemory chatMemory,
            @Value("classpath:prompts/report-search.txt") Resource prompt) throws IOException {
        this.chatClient = builder.defaultSystem(prompt.getContentAsString(StandardCharsets.UTF_8))
                .defaultOptions(OllamaChatOptions.builder().disableThinking().build())
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
        this.tools = tools;
    }

    @PostMapping
    public Map<String, String> ask(@Valid @RequestBody QuestionRequest request) {
        try {
            String answer = chatClient.prompt()
                    .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, CONVERSATION_ID))
                    .user(request.question())
                    .tools(tools)
                    .call()
                    .content();
            if (answer == null || answer.isBlank()) {
                throw new IllegalStateException("The model returned an empty response");
            }
            return Map.of("answer", answer);
        } catch (RuntimeException failure) {
            throw new AiServiceException("Could not answer the report search question", failure);
        }
    }
}
