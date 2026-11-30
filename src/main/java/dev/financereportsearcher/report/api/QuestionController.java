package dev.financereportsearcher.report.api;

import dev.financereportsearcher.ai.service.ReportAiService;
import dev.financereportsearcher.report.api.request.QuestionRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {
    private final ReportAiService aiService;

    public QuestionController(ReportAiService aiService) {
        this.aiService = aiService;
    }

    @PostMapping
    public Map<String, String> ask(@Valid @RequestBody QuestionRequest request) {
        return Map.of("answer", aiService.ask(request.question()));
    }
}
