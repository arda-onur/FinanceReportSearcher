package dev.financereportsearcher.report.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.financereportsearcher.report.api.request.CreateReportRequest;
import dev.financereportsearcher.report.service.ReportService;
import jakarta.validation.Validator;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.load-sample-reports", havingValue = "true")
public class SampleReportLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SampleReportLoader.class);

    private final ObjectMapper objectMapper;
    private final ReportService reportService;
    private final Validator validator;

    public SampleReportLoader(ObjectMapper objectMapper, ReportService reportService, Validator validator) {
        this.objectMapper = objectMapper;
        this.reportService = reportService;
        this.validator = validator;
    }

    @Override
    public void run(ApplicationArguments arguments) throws IOException {
        try (InputStream input = new ClassPathResource("reports.json").getInputStream()) {
            List<CreateReportRequest> reports = objectMapper.readValue(input, new TypeReference<>() {});
            log.info("Loading {} sample reports. Ollama and the embedding model must be available.", reports.size());
            int loaded = 0;
            for (CreateReportRequest report : reports) {
                var violations = validator.validate(report);
                if (!violations.isEmpty()) {
                    throw new IllegalStateException("Invalid sample report for " + report.company() + ": " + violations);
                }
                reportService.create(report);
                loaded++;
                if (loaded % 25 == 0 || loaded == reports.size()) {
                    log.info("Loaded {} of {} sample reports.", loaded, reports.size());
                }
            }
            log.info("Sample loading complete. Ask questions through POST /api/questions.");
        }
    }
}
